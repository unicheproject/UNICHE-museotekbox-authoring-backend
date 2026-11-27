package com.museotek.box.application.authorization;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import org.springframework.stereotype.Service;

/**
 * For actions on platform-wide data that no organisation owns (the set catalogue). Admin status lives in Catalogue
 * ({@code users.is_platform_admin}), read through {@code /me/authorization}, which {@link CatalogueClient} caches per
 * caller.
 */
@Service
public class PlatformAdminGuard {

    private final CatalogueClient catalogueClient;

    public PlatformAdminGuard(CatalogueClient catalogueClient) {
        this.catalogueClient = catalogueClient;
    }

    public void requirePlatformAdmin() {
        if (!catalogueClient.getMeAuthorization().platformAdmin()) {
            throw new PlatformAdminRequiredException("Only a platform admin can do this");
        }
    }
}
