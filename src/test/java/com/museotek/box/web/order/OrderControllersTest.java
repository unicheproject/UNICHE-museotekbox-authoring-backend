package com.museotek.box.web.order;

import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.order.CancelOrderUseCase;
import com.museotek.box.application.order.FulfilOrderUseCase;
import com.museotek.box.application.order.GetOrderQuery;
import com.museotek.box.application.order.GetOrgOrderQuery;
import com.museotek.box.application.order.ListAllOrdersQuery;
import com.museotek.box.application.order.ListOrgOrdersQuery;
import com.museotek.box.application.order.OrderSetUseCase;
import com.museotek.box.application.order.PlaceOrderUseCase;
import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.order.InvalidOrderException;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.domain.order.OrderNotPendingException;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The HTTP side of the order controllers: binding, response shape, error codes. The use cases are mocked.
class OrderControllersTest {

    private final PlaceOrderUseCase placeUseCase = mock(PlaceOrderUseCase.class);
    private final ListOrgOrdersQuery listOrgQuery = mock(ListOrgOrdersQuery.class);
    private final GetOrgOrderQuery getOrgQuery = mock(GetOrgOrderQuery.class);
    private final CancelOrderUseCase cancelUseCase = mock(CancelOrderUseCase.class);
    private final ListAllOrdersQuery listAllQuery = mock(ListAllOrdersQuery.class);
    private final GetOrderQuery getQuery = mock(GetOrderQuery.class);
    private final FulfilOrderUseCase fulfilUseCase = mock(FulfilOrderUseCase.class);
    private final OrderSetUseCase orderSetUseCase = mock(OrderSetUseCase.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new OrgOrderController(placeUseCase, listOrgQuery, getOrgQuery, cancelUseCase, orderSetUseCase),
                    new AdminOrderController(listAllQuery, getQuery, fulfilUseCase))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID orgId = UUID.randomUUID();
    private static final String ORG_ORDERS = "/api/v1/organisations/{orgId}/orders";

    @Test
    void place_bindsTheItems_andIs201() throws Exception {
        List<CardDesignInput> items = List.of(new CardDesignInput("COLOURED_CARD", "Red card", 3, "RED", null, null));
        when(placeUseCase.execute(orgId, "Soon please", items)).thenReturn(order(CardOrderStatus.PENDING));

        mockMvc.perform(post(ORG_ORDERS, orgId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Soon please\",\"items\":[{\"kind\":\"COLOURED_CARD\",\"name\":\"Red card\","
                                + "\"quantity\":3,\"colour\":\"RED\"}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].colour").value("RED"))
                .andExpect(jsonPath("$.items[0].modelRef").doesNotExist())
                .andExpect(jsonPath("$.totalCards").value(3));
    }

    @Test
    void place_invalid_is400() throws Exception {
        when(placeUseCase.execute(any(), any(), any())).thenThrow(new InvalidOrderException("At least one item is needed"));

        mockMvc.perform(post(ORG_ORDERS, orgId).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER"));
    }

    @Test
    void orderSet_needsNoBody_andIs201WithTheSet() throws Exception {
        CardOrder order = order(CardOrderStatus.PENDING);
        order.setSetId(5L);
        order.setSetName("Coloured cards");
        when(orderSetUseCase.execute(orgId, 5L)).thenReturn(order);

        mockMvc.perform(post(ORG_ORDERS + "/from-set/{setId}", orgId, 5L))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.setId").value(5))
                .andExpect(jsonPath("$.setName").value("Coloured cards"))
                .andExpect(jsonPath("$.items[0].name").value("Red card"));
    }

    @Test
    void orderSet_unknownSet_is404() throws Exception {
        when(orderSetUseCase.execute(orgId, 9L)).thenThrow(new CardSetNotFoundException("No set 9"));

        mockMvc.perform(post(ORG_ORDERS + "/from-set/{setId}", orgId, 9L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SET_NOT_FOUND"));
    }

    @Test
    void listAndGet_theOrgsOrders() throws Exception {
        when(listOrgQuery.execute(orgId)).thenReturn(List.of(order(CardOrderStatus.PENDING)));
        when(getOrgQuery.execute(orgId, 99L)).thenThrow(new OrderNotFoundException("no"));

        mockMvc.perform(get(ORG_ORDERS, orgId)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(12));
        mockMvc.perform(get(ORG_ORDERS + "/{id}", orgId, 99L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void cancel_notPending_is409() throws Exception {
        when(cancelUseCase.execute(orgId, 12L)).thenThrow(new OrderNotPendingException("fulfilled"));

        mockMvc.perform(post(ORG_ORDERS + "/{id}/cancel", orgId, 12L))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PENDING"));
    }

    @Test
    void admin_listsByStatus_andAnUnknownStatusIs400() throws Exception {
        when(listAllQuery.execute(CardOrderStatus.PENDING)).thenReturn(List.of(order(CardOrderStatus.PENDING)));

        mockMvc.perform(get("/api/v1/orders").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orgId").value(orgId.toString()));
        mockMvc.perform(get("/api/v1/orders").param("status", "SHIPPED")).andExpect(status().isBadRequest());
        verifyNoInteractions(placeUseCase);
    }

    @Test
    void admin_fulfil_answersTheOrderWithItsCollection() throws Exception {
        CardOrder fulfilled = order(CardOrderStatus.FULFILLED);
        fulfilled.setCollectionId(55L);
        when(fulfilUseCase.execute(12L, List.of(List.of("R1", "R2"), List.of("O1")))).thenReturn(fulfilled);

        mockMvc.perform(post("/api/v1/orders/{id}/fulfil", 12L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": [{\"rfidTags\": [\"R1\", \"R2\"]}, {\"rfidTags\": [\"O1\"]}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULFILLED"))
                .andExpect(jsonPath("$.collectionId").value(55));
    }

    @Test
    void admin_fulfil_withoutABody_is400_andFulfilsNothing() throws Exception {
        mockMvc.perform(post("/api/v1/orders/{id}/fulfil", 12L))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/orders/{id}/fulfil", 12L).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        verifyNoInteractions(fulfilUseCase);
    }

    @Test
    void admin_fulfil_notAnAdmin_is403() throws Exception {
        when(fulfilUseCase.execute(eq(12L), any())).thenThrow(new PlatformAdminRequiredException("no"));

        mockMvc.perform(post("/api/v1/orders/{id}/fulfil", 12L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": []}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_fulfil_aTagAlreadyOnACard_is409WithItsCode() throws Exception {
        when(fulfilUseCase.execute(eq(12L), any())).thenThrow(new DuplicateRfidTagException("R2"));

        mockMvc.perform(post("/api/v1/orders/{id}/fulfil", 12L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": [{\"rfidTags\": [\"R2\"]}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_RFID_TAG"));
    }

    private CardOrder order(CardOrderStatus status) {
        CardDesign design = new CardDesign();
        design.setKind(CardKind.COLOURED_CARD);
        design.setName("Red card");
        design.setColour(CardColour.RED);
        CardOrder order = new CardOrder();
        order.setId(12L);
        order.setOrgId(orgId);
        order.setStatus(status);
        order.setCreatedAt(Instant.parse("2026-11-27T10:00:00Z"));
        order.addItem(CardOrderItem.of(design, 3));
        return order;
    }
}
