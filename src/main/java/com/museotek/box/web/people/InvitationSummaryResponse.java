package com.museotek.box.web.people;

import com.museotek.box.infrastructure.catalogue.CatalogueInvitationSummaryDto;

import java.time.Instant;

/** An invitation without its token. {@code projectId} is null for an invitation to the organisation. */
public record InvitationSummaryResponse(String id, String orgId, String projectId, String email, String role,
                                        String status, Instant expiresAt, Instant createdAt) {

    public static InvitationSummaryResponse from(CatalogueInvitationSummaryDto dto) {
        return new InvitationSummaryResponse(dto.id(), dto.orgId(), dto.projectId(), dto.email(), dto.role(),
                dto.status(), dto.expiresAt(), dto.createdAt());
    }
}
