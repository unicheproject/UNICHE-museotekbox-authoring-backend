package com.museotek.box.web.organisation;

import com.museotek.box.application.organisation.OrganisationView;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;

import java.time.Instant;
import java.util.List;

/**
 * An organisation. managers, experiences, boxes and pieces are filled in only for an organisation the caller can
 * manage (every one, for a platform admin), and null otherwise.
 */
public record OrganisationResponse(String id, String name, String slug, String status, Instant createdAt,
                                   List<Manager> managers, Integer experiences, Long boxes, Long pieces) {

    public record Manager(String name, String email) {
    }

    public static OrganisationResponse from(OrganisationView view) {
        CatalogueOrganisationDto dto = view.organisation();
        OrganisationView.Details details = view.details();
        if (details == null) {
            return new OrganisationResponse(dto.id(), dto.name(), dto.slug(), dto.status(), dto.createdAt(),
                    null, null, null, null);
        }
        List<Manager> managers = details.managers().stream().map(m -> new Manager(m.name(), m.email())).toList();
        return new OrganisationResponse(dto.id(), dto.name(), dto.slug(), dto.status(), dto.createdAt(),
                managers, details.experiences(), details.boxes(), details.pieces());
    }
}
