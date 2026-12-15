package com.museotek.box.infrastructure.catalogue;

import java.time.Instant;

/** Mirrors the fields we use of Catalogue's OrganisationResponse. */
public record CatalogueOrganisationDto(String id, String name, String slug, String status, boolean hasImage,
                                       Instant createdAt) {}
