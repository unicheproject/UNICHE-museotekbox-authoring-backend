package com.museotek.box.web.organisation;

import com.museotek.box.infrastructure.catalogue.CatalogueManagerDto;

import java.time.Instant;

public record ManagerResponse(String userId, String email, String displayName, Instant since) {

    public static ManagerResponse from(CatalogueManagerDto dto) {
        return new ManagerResponse(dto.userId(), dto.email(), dto.displayName(), dto.grantedAt());
    }
}
