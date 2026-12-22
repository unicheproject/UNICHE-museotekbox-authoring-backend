package com.museotek.box.infrastructure.catalogue;

import java.time.Instant;

/**
 * Mirrors the fields we use of Catalogue's OrganisationResponse. {@code permissions} is what the calling user may do
 * in the organisation, as Catalogue works it out; null from an older Catalogue that doesn't send it.
 */
public record CatalogueOrganisationDto(String id, String name, String slug, String status, boolean hasImage,
                                       Instant createdAt, Permissions permissions) {

    public record Permissions(boolean createProject, boolean manageMembers) {}

    /** Without permissions. */
    public CatalogueOrganisationDto(String id, String name, String slug, String status, boolean hasImage,
                                    Instant createdAt) {
        this(id, name, slug, status, hasImage, createdAt, null);
    }
}
