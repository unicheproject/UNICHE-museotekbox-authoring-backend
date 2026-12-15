package com.museotek.box.application.organisation;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.domain.organisation.OrganisationHasBoxesException;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Creating, renaming, deleting and restoring organisations, all in Catalogue, which owns them. Platform admins only:
 * checked here first for a clear 403, and again by Catalogue. The slug is fixed once created; status changes only
 * through delete (a soft delete) and restore.
 */
@Service
public class OrganisationAdminUseCases {

    private final PlatformAdminGuard platformAdminGuard;
    private final CatalogueClient catalogueClient;
    private final BoxRepository boxRepository;

    public OrganisationAdminUseCases(PlatformAdminGuard platformAdminGuard, CatalogueClient catalogueClient,
                                     BoxRepository boxRepository) {
        this.platformAdminGuard = platformAdminGuard;
        this.catalogueClient = catalogueClient;
        this.boxRepository = boxRepository;
    }

    /** The creator does not become its manager: add one with the managers endpoint. */
    public CatalogueOrganisationDto create(String name, String slug) {
        platformAdminGuard.requirePlatformAdmin("Only a platform admin can create an organisation");
        return catalogueClient.createOrganisation(name.trim(), slug.trim());
    }

    public CatalogueOrganisationDto rename(UUID orgId, String name) {
        platformAdminGuard.requirePlatformAdmin("Only a platform admin can rename an organisation");
        return catalogueClient.renameOrganisation(orgId, name.trim());
    }

    /**
     * Refused while it has Boxes (ours, 409 ORGANISATION_HAS_BOXES: delete them first) or live projects
     * (Catalogue's, 409 CONFLICT). Its cards, media and orders stay, for a restore.
     */
    public void delete(UUID orgId) {
        platformAdminGuard.requirePlatformAdmin("Only a platform admin can delete an organisation");
        if (!boxRepository.findByOrgId(orgId).isEmpty()) {
            throw new OrganisationHasBoxesException("Organisation " + orgId + " still has Boxes; delete them first");
        }
        catalogueClient.deleteOrganisation(orgId);
    }

    public CatalogueOrganisationDto restore(UUID orgId) {
        platformAdminGuard.requirePlatformAdmin("Only a platform admin can restore an organisation");
        return catalogueClient.restoreOrganisation(orgId);
    }

    public List<CatalogueOrganisationDto> listDeleted() {
        platformAdminGuard.requirePlatformAdmin("Only a platform admin can list deleted organisations");
        return catalogueClient.listDeletedOrganisations();
    }
}
