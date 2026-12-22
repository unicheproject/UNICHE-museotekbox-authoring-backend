package com.museotek.box.infrastructure.catalogue;

import java.time.Instant;

/**
 * Mirrors Catalogue's InvitationResponse, the answer to issuing an invitation. {@code token} is the secret for the
 * accept link and is returned only this once. {@code projectId} is null for an invitation to the organisation itself.
 */
public record CatalogueInvitationDto(
        String id,
        String projectId,
        String email,
        String role,
        String status,
        Instant expiresAt,
        String token,
        String orgId
) {
}
