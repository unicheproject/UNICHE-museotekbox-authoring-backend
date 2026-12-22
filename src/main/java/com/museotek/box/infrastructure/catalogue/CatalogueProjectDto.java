package com.museotek.box.infrastructure.catalogue;

import java.time.Instant;

/**
 * A project as Catalogue returns it: the platform's view of the project as an item (name, slug,
 * status, dates). Same id as our local {@code Project} companion row, but a different set of
 * fields. See README, "Project vs Experience".
 * <p>
 * {@code permissions} is what the calling user may do with the project, as Catalogue works it out; null from an older
 * Catalogue that doesn't send it.
 */
public record CatalogueProjectDto(
        String id,
        String orgId,
        String name,
        String slug,
        String status,
        CatalogueToolDto tool,
        Instant createdAt,
        Instant updatedAt,
        Permissions permissions
) {
    public record CatalogueToolDto(String slug) {}

    public record Permissions(boolean edit, boolean delete, boolean inviteCurators) {}

    /** Without permissions. */
    public CatalogueProjectDto(String id, String orgId, String name, String slug, String status, CatalogueToolDto tool,
                               Instant createdAt, Instant updatedAt) {
        this(id, orgId, name, slug, status, tool, createdAt, updatedAt, null);
    }
}
