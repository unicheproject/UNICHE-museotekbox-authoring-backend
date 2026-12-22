package com.museotek.box.infrastructure.catalogue;

import java.time.Instant;

/**
 * Mirrors Catalogue's MemberResponse (GET /organisations/{orgId}/members): a manager ({@code role} MANAGER) or a
 * member (MEMBER) of the organisation. Curators are not in it; they belong to projects.
 */
public record CatalogueOrgMemberDto(
        String userId,
        String email,
        String displayName,
        String role,
        Instant since
) {
}
