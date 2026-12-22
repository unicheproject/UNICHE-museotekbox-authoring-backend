package com.museotek.box.web.people;

import com.museotek.box.application.organisation.OrganisationPeopleUseCases;
import com.museotek.box.infrastructure.catalogue.CatalogueConflictException;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationSummaryDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrgMemberDto;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PeopleControllerTest {

    private static final Instant T = Instant.parse("2026-12-22T10:00:00Z");

    private final OrganisationPeopleUseCases people = mock(OrganisationPeopleUseCases.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PeopleController(people))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void inviteToOrganisation_is201_withTheToken_andAnUnknownRoleIs400() throws Exception {
        when(people.inviteToOrganisation(orgId, "maria@museum.gr", "MEMBER")).thenReturn(new CatalogueInvitationDto(
                "i-1", null, "maria@museum.gr", "MEMBER", "PENDING", T, "secret", orgId.toString()));

        mockMvc.perform(post("/api/v1/organisations/{orgId}/invitations", orgId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"maria@museum.gr\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("secret"))
                .andExpect(jsonPath("$.orgId").value(orgId.toString()))
                .andExpect(jsonPath("$.projectId").doesNotExist());
        mockMvc.perform(post("/api/v1/organisations/{orgId}/invitations", orgId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"maria@museum.gr\",\"role\":\"CURATOR\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changeRole_returnsThePerson_andTheLastManagerIs409() throws Exception {
        when(people.changeRole(orgId, userId, "MANAGER")).thenReturn(
                new CatalogueOrgMemberDto(userId.toString(), "maria@museum.gr", "Maria", "MANAGER", T));
        when(people.changeRole(orgId, userId, "MEMBER")).thenThrow(
                new CatalogueConflictException("An organisation must keep at least one manager"));

        mockMvc.perform(put("/api/v1/organisations/{orgId}/members/{userId}", orgId, userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));
        mockMvc.perform(put("/api/v1/organisations/{orgId}/members/{userId}", orgId, userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void removeIs204_andCancelForwardsTheInvitationId() throws Exception {
        UUID invitationId = UUID.randomUUID();
        when(people.cancelInvitation(invitationId)).thenReturn(new CatalogueInvitationSummaryDto(
                invitationId.toString(), null, null, orgId.toString(), "Museum", "maria@museum.gr", "MEMBER", "REVOKED",
                T, T));

        mockMvc.perform(delete("/api/v1/organisations/{orgId}/members/{userId}", orgId, userId))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/invitations/{id}/revoke", invitationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));

        verify(people).remove(orgId, userId);
        verify(people).cancelInvitation(invitationId);
    }
}
