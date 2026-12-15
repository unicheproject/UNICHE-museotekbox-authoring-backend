package com.museotek.box.application.project;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ListDeletedProjectsForOrgQuery {

    private final CatalogueClient catalogueClient;
    private final String toolSlug;

    public ListDeletedProjectsForOrgQuery(CatalogueClient catalogueClient,
                                                     @Value("${uniche.tool.slug}") String toolSlug) {
        this.catalogueClient = catalogueClient;
        this.toolSlug = toolSlug;
    }

    /** Only Museotek Box projects: Catalogue lists other tools' deleted projects too. */
    public List<CatalogueProjectDto> execute(UUID orgId) {
        return catalogueClient.listDeletedProjectsForOrg(orgId).stream()
                .filter(project -> ToolProjects.isOurs(project, toolSlug))
                .toList();
    }
}
