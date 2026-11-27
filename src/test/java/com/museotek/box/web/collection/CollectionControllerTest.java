package com.museotek.box.web.collection;

import com.museotek.box.application.collection.CreateCollectionUseCase;
import com.museotek.box.application.collection.DeleteCollectionUseCase;
import com.museotek.box.application.collection.GetCollectionQuery;
import com.museotek.box.application.collection.ListCollectionsQuery;
import com.museotek.box.application.collection.RenameCollectionUseCase;
import com.museotek.box.application.collection.SetCollectionCardsUseCase;
import com.museotek.box.domain.collection.CollectionNameTakenException;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.InvalidCollectionException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The HTTP side only: binding, response shape, error codes. The use cases are mocked.
class CollectionControllerTest {

    private final ListCollectionsQuery listQuery = mock(ListCollectionsQuery.class);
    private final GetCollectionQuery getQuery = mock(GetCollectionQuery.class);
    private final CreateCollectionUseCase createUseCase = mock(CreateCollectionUseCase.class);
    private final RenameCollectionUseCase renameUseCase = mock(RenameCollectionUseCase.class);
    private final SetCollectionCardsUseCase setCardsUseCase = mock(SetCollectionCardsUseCase.class);
    private final DeleteCollectionUseCase deleteUseCase = mock(DeleteCollectionUseCase.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CollectionController(listQuery, getQuery, createUseCase, renameUseCase, setCardsUseCase, deleteUseCase))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID orgId = UUID.randomUUID();
    private static final String BASE = "/api/v1/organisations/{orgId}/collections";

    @Test
    void list_answersTheCollectionsWithTheirCardIds() throws Exception {
        when(listQuery.execute(orgId)).thenReturn(List.of(collection(1L, 2L)));

        mockMvc.perform(get(BASE, orgId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].name").value("Colours"))
                .andExpect(jsonPath("$[0].scanObjectIds[0]").value(1))
                .andExpect(jsonPath("$[0].scanObjectIds[1]").value(2))
                .andExpect(jsonPath("$[0].createdAt").exists());
    }

    @Test
    void get_unknown_is404() throws Exception {
        when(getQuery.execute(orgId, 7L)).thenThrow(new CollectionNotFoundException("no"));

        mockMvc.perform(get(BASE + "/{id}", orgId, 7L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
    }

    @Test
    void create_is201_withTheCollection() throws Exception {
        when(createUseCase.execute(orgId, "Colours", List.of(1L, 2L))).thenReturn(collection(1L, 2L));

        mockMvc.perform(post(BASE, orgId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Colours\",\"scanObjectIds\":[1,2]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7));
    }

    @Test
    void create_withoutCards_passesNull() throws Exception {
        when(createUseCase.execute(eq(orgId), eq("Colours"), isNull())).thenReturn(collection());

        mockMvc.perform(post(BASE, orgId).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Colours\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scanObjectIds").isEmpty());
    }

    @Test
    void create_takenName_is409() throws Exception {
        when(createUseCase.execute(any(), any(), any())).thenThrow(new CollectionNameTakenException("taken"));

        mockMvc.perform(post(BASE, orgId).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Colours\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COLLECTION_NAME_TAKEN"));
    }

    @Test
    void create_invalid_is400() throws Exception {
        when(createUseCase.execute(any(), any(), any())).thenThrow(new InvalidCollectionException("blank"));

        mockMvc.perform(post(BASE, orgId).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COLLECTION"));
    }

    @Test
    void rename_passesTheName() throws Exception {
        when(renameUseCase.execute(orgId, 7L, "Summer")).thenReturn(collection());

        mockMvc.perform(patch(BASE + "/{id}", orgId, 7L).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Summer\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void setCards_passesTheList() throws Exception {
        when(setCardsUseCase.execute(orgId, 7L, List.of(3L))).thenReturn(collection(3L));

        mockMvc.perform(put(BASE + "/{id}/scan-objects", orgId, 7L).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scanObjectIds\":[3]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scanObjectIds[0]").value(3));
    }

    @Test
    void delete_is204() throws Exception {
        mockMvc.perform(delete(BASE + "/{id}", orgId, 7L)).andExpect(status().isNoContent());

        verify(deleteUseCase).execute(orgId, 7L);
    }

    @Test
    void delete_unknown_is404() throws Exception {
        doThrow(new CollectionNotFoundException("no")).when(deleteUseCase).execute(orgId, 7L);

        mockMvc.perform(delete(BASE + "/{id}", orgId, 7L)).andExpect(status().isNotFound());
    }

    private ScanObjectCollection collection(Long... cardIds) {
        ScanObjectCollection collection = new ScanObjectCollection();
        collection.setId(7L);
        collection.setOrgId(orgId);
        collection.setName("Colours");
        collection.setScanObjectIds(new LinkedHashSet<>(List.of(cardIds)));
        collection.setCreatedAt(Instant.parse("2026-11-27T10:00:00Z"));
        collection.setUpdatedAt(Instant.parse("2026-11-27T10:00:00Z"));
        return collection;
    }
}
