package com.museotek.box.web.organisation;

import com.museotek.box.application.organisation.OrganisationImageUseCases;
import com.museotek.box.application.organisation.OrganisationManagersUseCases;
import com.museotek.box.application.organisation.OrganisationView;
import com.museotek.box.application.organisation.OrganisationViews;
import com.museotek.box.infrastructure.catalogue.CatalogueImage;
import com.museotek.box.infrastructure.catalogue.CatalogueManagerDto;
import com.museotek.box.infrastructure.catalogue.CatalogueNotFoundException;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrganisationBrandingControllerTest {

    private final OrganisationManagersUseCases managers = mock(OrganisationManagersUseCases.class);
    private final OrganisationImageUseCases images = mock(OrganisationImageUseCases.class);
    private final OrganisationViews views = mock(OrganisationViews.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new OrganisationBrandingController(managers, images, views))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID orgId = UUID.randomUUID();

    @Test
    void addManager_is201_withTheManager_andABadEmailIs400() throws Exception {
        when(managers.add(orgId, "maria@museum.gr")).thenReturn(
                new CatalogueManagerDto("u-1", "maria@museum.gr", "Maria", Instant.parse("2026-01-01T10:00:00Z")));

        mockMvc.perform(post("/api/v1/organisations/{orgId}/managers", orgId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"maria@museum.gr\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value("u-1"))
                .andExpect(jsonPath("$.displayName").value("Maria"));
        mockMvc.perform(post("/api/v1/organisations/{orgId}/managers", orgId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void removeManager_is204() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/organisations/{orgId}/managers/{userId}", orgId, userId))
                .andExpect(status().isNoContent());

        verify(managers).remove(orgId, userId);
    }

    @Test
    void getImage_returnsTheBytesWithTheirType_and404WhenThereIsNone() throws Exception {
        when(images.get(orgId)).thenReturn(new CatalogueImage(new byte[]{1, 2}, "image/png"));

        mockMvc.perform(get("/api/v1/organisations/{orgId}/image", orgId))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(new byte[]{1, 2}));

        UUID bare = UUID.randomUUID();
        when(images.get(bare)).thenThrow(new CatalogueNotFoundException("No image"));
        mockMvc.perform(get("/api/v1/organisations/{orgId}/image", bare)).andExpect(status().isNotFound());
    }

    @Test
    void setImage_passesTheFile_andReturnsTheOrganisation() throws Exception {
        CatalogueOrganisationDto org = new CatalogueOrganisationDto(orgId.toString(), "Benaki", "benaki", "ACTIVE",
                true, null);
        byte[] bytes = {9, 8, 7};
        when(images.set(orgId, bytes, "logo.png", "image/png")).thenReturn(org);
        when(views.of(org)).thenReturn(new OrganisationView(org, null));

        mockMvc.perform(multipart("/api/v1/organisations/{orgId}/image", orgId)
                        .file(new MockMultipartFile("file", "logo.png", "image/png", bytes)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasImage").value(true));
    }

    @Test
    void removeImage_is204() throws Exception {
        mockMvc.perform(delete("/api/v1/organisations/{orgId}/image", orgId)).andExpect(status().isNoContent());

        verify(images).remove(orgId);
    }
}
