package com.museotek.box.infrastructure.catalogue;

import java.time.Instant;

/**
 * Mirrors Catalogue's InvitationSummaryResponse (GET /projects/{projectId}/invitations,
 * GET /organisations/{orgId}/invitations). {@code projectId} and {@code projectName} are null for an invitation to the
 * organisation itself, whose {@code role} is MANAGER or MEMBER; a project invitation's role is CURATOR.
 */
public record CatalogueInvitationSummaryDto(
        String id,
        String projectId,
        String projectName,
        String orgId,
        String orgName,
        String email,
        String role,
        String status,
        Instant expiresAt,
        Instant createdAt
) {
}
