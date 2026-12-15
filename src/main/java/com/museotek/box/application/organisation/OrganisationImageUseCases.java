package com.museotek.box.application.organisation;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.media.InvalidMediaUploadException;
import com.museotek.box.domain.media.MediaTooLargeException;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueImage;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * The organisation's logo, kept by Catalogue. Reading it: anyone who can reach the organisation (Catalogue checks).
 * Setting or removing it: managers of the organisation and platform admins. The upload is checked here against
 * Catalogue's default limits first, so a wrong file gets a clear 400 or 413 instead of Catalogue's.
 */
@Service
public class OrganisationImageUseCases {

    // Catalogue's defaults (IMAGE_MAX_BYTES, IMAGE_ALLOWED_TYPES). If Catalogue's are changed, change these too.
    static final long MAX_BYTES = 2 * 1024 * 1024;
    static final Set<String> TYPES = Set.of("image/png", "image/jpeg", "image/webp");

    private final OrgAccessGuard orgAccessGuard;
    private final CatalogueClient catalogueClient;

    public OrganisationImageUseCases(OrgAccessGuard orgAccessGuard, CatalogueClient catalogueClient) {
        this.orgAccessGuard = orgAccessGuard;
        this.catalogueClient = catalogueClient;
    }

    /** 404 if the organisation has no logo. */
    public CatalogueImage get(UUID orgId) {
        return catalogueClient.getOrganisationImage(orgId);
    }

    public CatalogueOrganisationDto set(UUID orgId, byte[] bytes, String filename, String contentType) {
        if (bytes == null || bytes.length == 0) {
            throw new InvalidMediaUploadException("The logo file is empty");
        }
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT).trim();
        if (!TYPES.contains(type)) {
            throw new InvalidMediaUploadException("The logo must be a PNG, JPEG or WebP image, not '" + contentType + "'");
        }
        if (bytes.length > MAX_BYTES) {
            throw new MediaTooLargeException("The logo can be at most 2 MB");
        }
        orgAccessGuard.requireManager(orgId);
        return catalogueClient.setOrganisationImage(orgId, bytes, filename, type);
    }

    public void remove(UUID orgId) {
        orgAccessGuard.requireManager(orgId);
        catalogueClient.removeOrganisationImage(orgId);
    }
}
