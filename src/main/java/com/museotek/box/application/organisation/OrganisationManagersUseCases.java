package com.museotek.box.application.organisation;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueManagerDto;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Adding and removing an organisation's managers, in Catalogue. Managers of the organisation and platform admins only:
 * checked here first for a clear 403, and again by Catalogue. Only an existing platform user can be added (Catalogue
 * answers 404 for an unknown email): to bring in someone new, invite them to a project instead.
 */
@Service
public class OrganisationManagersUseCases {

    private final OrgAccessGuard orgAccessGuard;
    private final CatalogueClient catalogueClient;

    public OrganisationManagersUseCases(OrgAccessGuard orgAccessGuard, CatalogueClient catalogueClient) {
        this.orgAccessGuard = orgAccessGuard;
        this.catalogueClient = catalogueClient;
    }

    public CatalogueManagerDto add(UUID orgId, String email) {
        orgAccessGuard.requireManager(orgId);
        return catalogueClient.addOrgManager(orgId, email.trim());
    }

    /** userId is Catalogue's, as {@code GET /organisations/{id}/members} returns it for a manager. */
    public void remove(UUID orgId, UUID userId) {
        orgAccessGuard.requireManager(orgId);
        catalogueClient.removeOrgManager(orgId, userId);
    }
}
