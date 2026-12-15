package com.museotek.box.application.project;

import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;

/** Catalogue lists every tool's projects (iGuide's too); Museotek Box shows only its own, by the tool's slug. */
public final class ToolProjects {

    private ToolProjects() {
    }

    public static boolean isOurs(CatalogueProjectDto project, String toolSlug) {
        return project.tool() != null && toolSlug.equals(project.tool().slug());
    }
}
