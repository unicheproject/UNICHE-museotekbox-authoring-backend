package com.museotek.box.application.project;

import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;

import java.util.List;

/**
 * A project in its organisation's list: Catalogue's view of it, plus from our own tables whether it was ever published
 * and which Boxes it is assigned to (sorted by name).
 */
public record OrgProjectView(CatalogueProjectDto project, boolean published, List<BoxRef> boxes) {

    public record BoxRef(Long id, String name) {
    }
}
