package com.museotek.box.web.organisation;

import com.museotek.box.application.organisation.OrganisationView;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;

import java.time.Instant;
import java.util.List;

/**
 * An organisation. hasImage: it has a logo, at {@code GET /organisations/{id}/image}. managers, experiences, boxes and
 * pieces are filled in only for an organisation the caller can manage (every one, for a platform admin), and null
 * otherwise. A manager's userId is what removing them takes. permissions: what the caller may do in the organisation,
 * as Catalogue works it out (a hint for the UI; every action is still checked); null if Catalogue didn't send it.
 */
public record OrganisationResponse(String id, String name, String slug, String status, boolean hasImage,
                                   Instant createdAt, Permissions permissions,
                                   List<Manager> managers, Integer experiences, Long boxes, Long pieces) {

    public record Permissions(boolean createProject, boolean manageMembers) {

        static Permissions from(CatalogueOrganisationDto.Permissions permissions) {
            if (permissions == null) {
                return null;
            }
            return new Permissions(permissions.createProject(), permissions.manageMembers());
        }
    }


    public record Manager(String userId, String name, String email) {
    }

    public static OrganisationResponse from(OrganisationView view) {
        CatalogueOrganisationDto dto = view.organisation();
        OrganisationView.Details details = view.details();
        if (details == null) {
            return new OrganisationResponse(dto.id(), dto.name(), dto.slug(), dto.status(), dto.hasImage(),
                    dto.createdAt(), Permissions.from(dto.permissions()), null, null, null, null);
        }
        List<Manager> managers = details.managers().stream().map(m -> new Manager(m.userId(), m.name(), m.email())).toList();
        return new OrganisationResponse(dto.id(), dto.name(), dto.slug(), dto.status(), dto.hasImage(),
                dto.createdAt(), Permissions.from(dto.permissions()), managers, details.experiences(), details.boxes(),
                details.pieces());
    }
}
