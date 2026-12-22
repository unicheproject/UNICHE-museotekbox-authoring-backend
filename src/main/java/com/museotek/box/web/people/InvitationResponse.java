package com.museotek.box.web.people;

import com.museotek.box.infrastructure.catalogue.CatalogueInvitationDto;

import java.time.Instant;

/**
 * A new invitation. {@code token} is shown only this once: the accept link is the Portal's
 * {@code /invitations/accept?token=...}. {@code projectId} is null for an invitation to the organisation.
 */
public record InvitationResponse(String id, String orgId, String projectId, String email, String role, String status,
                                 Instant expiresAt, String token) {

    public static InvitationResponse from(CatalogueInvitationDto dto) {
        return new InvitationResponse(dto.id(), dto.orgId(), dto.projectId(), dto.email(), dto.role(), dto.status(),
                dto.expiresAt(), dto.token());
    }
}
