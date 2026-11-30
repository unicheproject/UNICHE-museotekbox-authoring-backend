package com.museotek.box.web.cardset;

import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.cardset.CreateCardSetUseCase;
import com.museotek.box.application.cardset.DeleteCardSetUseCase;
import com.museotek.box.application.cardset.GetCardSetQuery;
import com.museotek.box.application.cardset.ListCardSetsQuery;
import com.museotek.box.application.cardset.UpdateCardSetUseCase;
import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.cardset.CardSetNameTakenException;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.domain.cardset.InvalidCardSetException;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The HTTP side only: binding, response shape, error codes. The use cases are mocked.
class CardSetControllerTest {

    private final ListCardSetsQuery listQuery = mock(ListCardSetsQuery.class);
    private final GetCardSetQuery getQuery = mock(GetCardSetQuery.class);
    private final CreateCardSetUseCase createUseCase = mock(CreateCardSetUseCase.class);
    private final UpdateCardSetUseCase updateUseCase = mock(UpdateCardSetUseCase.class);
    private final DeleteCardSetUseCase deleteUseCase = mock(DeleteCardSetUseCase.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CardSetController(listQuery, getQuery, createUseCase, updateUseCase, deleteUseCase))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private static final String BODY = "{\"name\":\"Colours\",\"description\":\"Ten red cards\",\"items\":"
            + "[{\"kind\":\"COLOURED_CARD\",\"name\":\"Red card\",\"quantity\":10,\"colour\":\"RED\"}]}";
    private static final List<CardDesignInput> ITEMS =
            List.of(new CardDesignInput("COLOURED_CARD", "Red card", 10, "RED", null, null));

    @Test
    void list_answersTheSets_withOnlyEachItemsOwnDetail() throws Exception {
        when(listQuery.execute()).thenReturn(List.of(set()));

        mockMvc.perform(get("/api/v1/sets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].name").value("Colours"))
                .andExpect(jsonPath("$[0].items[0].kind").value("COLOURED_CARD"))
                .andExpect(jsonPath("$[0].items[0].quantity").value(10))
                .andExpect(jsonPath("$[0].items[0].colour").value("RED"))
                .andExpect(jsonPath("$[0].items[0].imageUrl").doesNotExist())
                .andExpect(jsonPath("$[0].items[0].modelRef").doesNotExist());
    }

    @Test
    void get_unknown_is404() throws Exception {
        when(getQuery.execute(5L)).thenThrow(new CardSetNotFoundException("no"));

        mockMvc.perform(get("/api/v1/sets/{id}", 5L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SET_NOT_FOUND"));
    }

    @Test
    void create_bindsTheItems_andIs201() throws Exception {
        when(createUseCase.execute("Colours", "Ten red cards", ITEMS)).thenReturn(set());

        mockMvc.perform(post("/api/v1/sets").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5));
    }

    @Test
    void create_notAPlatformAdmin_is403() throws Exception {
        when(createUseCase.execute(any(), any(), any())).thenThrow(new PlatformAdminRequiredException("no"));

        mockMvc.perform(post("/api/v1/sets").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void create_invalid_is400_andTakenName_is409() throws Exception {
        when(createUseCase.execute(eq("Bad"), any(), any())).thenThrow(new InvalidCardSetException("Item 1 needs a colour"));
        when(createUseCase.execute(eq("Taken"), any(), any())).thenThrow(new CardSetNameTakenException("taken"));

        mockMvc.perform(post("/api/v1/sets").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SET"));
        mockMvc.perform(post("/api/v1/sets").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Taken\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SET_NAME_TAKEN"));
    }

    @Test
    void update_passesTheWholeSet() throws Exception {
        when(updateUseCase.execute(5L, "Colours", "Ten red cards", ITEMS)).thenReturn(set());

        mockMvc.perform(put("/api/v1/sets/{id}", 5L).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Colours"));
    }

    @Test
    void delete_is204() throws Exception {
        mockMvc.perform(delete("/api/v1/sets/{id}", 5L)).andExpect(status().isNoContent());

        verify(deleteUseCase).execute(5L);
    }

    @Test
    void delete_notAPlatformAdmin_is403() throws Exception {
        doThrow(new PlatformAdminRequiredException("no")).when(deleteUseCase).execute(5L);

        mockMvc.perform(delete("/api/v1/sets/{id}", 5L)).andExpect(status().isForbidden());
    }

    private static CardSet set() {
        CardDesign design = new CardDesign();
        design.setKind(CardKind.COLOURED_CARD);
        design.setName("Red card");
        design.setColour(CardColour.RED);
        CardSetItem item = CardSetItem.of(design, 10);
        CardSet set = new CardSet();
        set.setId(5L);
        set.setName("Colours");
        set.setDescription("Ten red cards");
        set.replaceItems(List.of(item));
        set.setCreatedAt(Instant.parse("2026-11-27T10:00:00Z"));
        set.setUpdatedAt(Instant.parse("2026-11-27T10:00:00Z"));
        return set;
    }
}
