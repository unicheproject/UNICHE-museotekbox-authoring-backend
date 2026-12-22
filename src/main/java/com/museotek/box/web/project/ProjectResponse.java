package com.museotek.box.web.project;

import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;

import java.time.Instant;

/**
 * The project as an item, built from Catalogue's answer: name, status, dates. Carries none of
 * the experience content. That is {@code ExperienceResponse}, for the same project id.
 * <p>
 * {@code permissions}: what the caller may do with the project, as Catalogue works it out (a hint for the UI; every
 * action is still checked). Null if Catalogue didn't send it.
 */
public record ProjectResponse(
        String id,
        String orgId,
        String name,
        String slug,
        String status,
        String toolSlug,
        Instant createdAt,
        Instant updatedAt,
        Permissions permissions
) {
    public record Permissions(boolean edit, boolean delete, boolean inviteCurators) {

        public static Permissions from(CatalogueProjectDto.Permissions permissions) {
            if (permissions == null) {
                return null;
            }
            return new Permissions(permissions.edit(), permissions.delete(), permissions.inviteCurators());
        }
    }


    public static ProjectResponse from(CatalogueProjectDto dto) {
        return new ProjectResponse(
                dto.id(), dto.orgId(), dto.name(), dto.slug(), dto.status(), dto.tool().slug(),
                dto.createdAt(), dto.updatedAt(), Permissions.from(dto.permissions()));
    }
}
