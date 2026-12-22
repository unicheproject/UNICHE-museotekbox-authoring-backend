package com.museotek.box.web.organisation;

import com.museotek.box.application.project.OrgProjectView;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.web.project.ProjectResponse;

import java.time.Instant;
import java.util.List;

/**
 * A project in its organisation's list: the same fields as {@code ProjectResponse}, plus whether it was ever published
 * and the Boxes it is assigned to.
 */
public record OrgProjectResponse(
        String id,
        String orgId,
        String name,
        String slug,
        String status,
        String toolSlug,
        Instant createdAt,
        Instant updatedAt,
        ProjectResponse.Permissions permissions,
        boolean published,
        List<BoxRef> boxes
) {
    public record BoxRef(Long id, String name) {
    }

    public static OrgProjectResponse from(OrgProjectView view) {
        CatalogueProjectDto dto = view.project();
        List<BoxRef> boxes = view.boxes().stream().map(box -> new BoxRef(box.id(), box.name())).toList();
        return new OrgProjectResponse(dto.id(), dto.orgId(), dto.name(), dto.slug(), dto.status(), dto.tool().slug(),
                dto.createdAt(), dto.updatedAt(), ProjectResponse.Permissions.from(dto.permissions()), view.published(),
                boxes);
    }
}
