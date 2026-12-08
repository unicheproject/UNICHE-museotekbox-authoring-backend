package com.museotek.box.web.order;

import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.order.CancelOrderUseCase;
import com.museotek.box.application.order.GetOrgOrderQuery;
import com.museotek.box.application.order.ListOrgOrdersQuery;
import com.museotek.box.application.order.OrderSetUseCase;
import com.museotek.box.application.order.PlaceOrderUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** An organisation's card orders. Managers (and platform admins) only. A platform admin fulfils them: {@link AdminOrderController}. */
@RestController
@RequestMapping("/api/v1/organisations/{orgId}/orders")
public class OrgOrderController {

    // Checked in CardDesignRules (400 INVALID_ORDER), so the message says which item is wrong.
    public record PlaceRequest(String note, List<CardDesignInput> items) {
    }

    private final PlaceOrderUseCase placeOrderUseCase;
    private final ListOrgOrdersQuery listOrgOrdersQuery;
    private final GetOrgOrderQuery getOrgOrderQuery;
    private final CancelOrderUseCase cancelOrderUseCase;
    private final OrderSetUseCase orderSetUseCase;

    public OrgOrderController(PlaceOrderUseCase placeOrderUseCase, ListOrgOrdersQuery listOrgOrdersQuery,
                              GetOrgOrderQuery getOrgOrderQuery, CancelOrderUseCase cancelOrderUseCase,
                              OrderSetUseCase orderSetUseCase) {
        this.placeOrderUseCase = placeOrderUseCase;
        this.listOrgOrdersQuery = listOrgOrdersQuery;
        this.getOrgOrderQuery = getOrgOrderQuery;
        this.cancelOrderUseCase = cancelOrderUseCase;
        this.orderSetUseCase = orderSetUseCase;
    }

    @Operation(summary = "Order cards",
            description = "Managers only. {\"note\", \"items\": [{\"kind\", \"name\", \"quantity\", \"colour\" | \"imageUrl\" | "
                    + "\"modelRef\"}]}: the same items as a set. kind: COLOURED_CARD (with colour: RED, GREEN, YELLOW, WHITE), "
                    + "PRINTED_IMAGE (with imageUrl) or THREE_D_PRINTED_OBJECT (with modelRef). 1 to 100 items, at most "
                    + "1000 cards in all, note up to 1000 characters. Starts PENDING. 400 INVALID_ORDER says what's wrong.")
    @PostMapping
    public ResponseEntity<CardOrderResponse> place(@PathVariable UUID orgId, @RequestBody PlaceRequest request) {
        var order = placeOrderUseCase.execute(orgId, request.note(), request.items());
        return ResponseEntity.status(HttpStatus.CREATED).body(CardOrderResponse.from(order));
    }

    @Operation(summary = "Order a set",
            description = "Managers only. No body. Places a PENDING order with the set's items (a copy: editing the set "
                    + "later doesn't change the order); the answer has setId and setName. Fulfilling it names the new "
                    + "collection after the set. 404 SET_NOT_FOUND; 400 INVALID_ORDER if the set has more than 1000 cards.")
    @PostMapping("/from-set/{setId}")
    public ResponseEntity<CardOrderResponse> orderSet(@PathVariable UUID orgId, @PathVariable Long setId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(CardOrderResponse.from(orderSetUseCase.execute(orgId, setId)));
    }

    @Operation(summary = "List the organisation's orders", description = "Managers only. Newest first.")
    @GetMapping
    public List<CardOrderResponse> list(@PathVariable UUID orgId) {
        return listOrgOrdersQuery.execute(orgId).stream().map(CardOrderResponse::from).toList();
    }

    @Operation(summary = "Get one of the organisation's orders", description = "Managers only. 404 ORDER_NOT_FOUND.")
    @GetMapping("/{orderId}")
    public CardOrderResponse get(@PathVariable UUID orgId, @PathVariable Long orderId) {
        return CardOrderResponse.from(getOrgOrderQuery.execute(orgId, orderId));
    }

    @Operation(summary = "Cancel a pending order",
            description = "Managers only. 409 ORDER_NOT_PENDING if it was already fulfilled or cancelled.")
    @PostMapping("/{orderId}/cancel")
    public CardOrderResponse cancel(@PathVariable UUID orgId, @PathVariable Long orderId) {
        return CardOrderResponse.from(cancelOrderUseCase.execute(orgId, orderId));
    }
}
