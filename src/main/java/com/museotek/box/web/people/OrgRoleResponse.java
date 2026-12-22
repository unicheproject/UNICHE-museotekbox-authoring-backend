package com.museotek.box.web.people;

import com.museotek.box.infrastructure.catalogue.CatalogueOrgMemberDto;

import java.time.Instant;

/** A manager or member of an organisation, after a role change. */
public record OrgRoleResponse(String userId, String email, String displayName, String role, Instant since) {

    public static OrgRoleResponse from(CatalogueOrgMemberDto dto) {
        return new OrgRoleResponse(dto.userId(), dto.email(), dto.displayName(), dto.role(), dto.since());
    }
}
