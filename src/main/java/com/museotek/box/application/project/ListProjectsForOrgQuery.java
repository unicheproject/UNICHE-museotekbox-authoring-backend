package com.museotek.box.application.project;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.PublishedExperienceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * An organisation's Museotek Box projects (other tools' projects, such as iGuide's, are left out), as Catalogue lists
 * them, each with whether it was ever published and the Boxes it is assigned to. Catalogue decides who may list them;
 * the two additions are one database query each for the whole list.
 */
@Service
public class ListProjectsForOrgQuery {

    private final CatalogueClient catalogueClient;
    private final PublishedExperienceRepository publishedExperienceRepository;
    private final BoxRepository boxRepository;
    private final String toolSlug;

    public ListProjectsForOrgQuery(CatalogueClient catalogueClient,
                                   PublishedExperienceRepository publishedExperienceRepository,
                                   BoxRepository boxRepository, @Value("${uniche.tool.slug}") String toolSlug) {
        this.catalogueClient = catalogueClient;
        this.publishedExperienceRepository = publishedExperienceRepository;
        this.boxRepository = boxRepository;
        this.toolSlug = toolSlug;
    }

    public List<OrgProjectView> execute(UUID orgId) {
        List<CatalogueProjectDto> projects = catalogueClient.listProjectsForOrg(orgId).stream()
                .filter(project -> ToolProjects.isOurs(project, toolSlug))
                .toList();
        if (projects.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = projects.stream().map(project -> UUID.fromString(project.id())).toList();

        Set<UUID> published = new HashSet<>(publishedExperienceRepository.findPublishedProjectIds(ids));
        Map<UUID, List<OrgProjectView.BoxRef>> boxesByProject = new HashMap<>();
        for (BoxRepository.AssignedBox row : boxRepository.findAssignedBoxes(ids)) {
            boxesByProject.computeIfAbsent(row.getProjectId(), id -> new ArrayList<>())
                    .add(new OrgProjectView.BoxRef(row.getBoxId(), row.getBoxName()));
        }

        List<OrgProjectView> views = new ArrayList<>();
        for (int i = 0; i < projects.size(); i++) {
            UUID id = ids.get(i);
            views.add(new OrgProjectView(projects.get(i), published.contains(id),
                    List.copyOf(boxesByProject.getOrDefault(id, List.of()))));
        }
        return views;
    }
}
