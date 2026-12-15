package com.museotek.box.application.project;

import com.museotek.box.application.box.BoxesNeedSyncEvent;
import com.museotek.box.domain.project.Project;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.catalogue.CatalogueUpdateProjectRequest;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.ProjectRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class UpdateProjectUseCase {

    private final CatalogueClient catalogueClient;
    private final ProjectCompanionSyncService companionSync;
    private final ProjectRepository projectRepository;
    private final BoxRepository boxRepository;
    private final ApplicationEventPublisher events;

    public UpdateProjectUseCase(CatalogueClient catalogueClient, ProjectCompanionSyncService companionSync,
                                ProjectRepository projectRepository, BoxRepository boxRepository,
                                ApplicationEventPublisher events) {
        this.catalogueClient = catalogueClient;
        this.companionSync = companionSync;
        this.projectRepository = projectRepository;
        this.boxRepository = boxRepository;
        this.events = events;
    }

    public CatalogueProjectDto execute(UUID id, CatalogueUpdateProjectRequest request) {
        String oldName = projectRepository.findById(id).map(Project::getName).orElse(null);
        CatalogueProjectDto project = catalogueClient.updateProject(id, request);
        companionSync.upsert(id, UUID.fromString(project.orgId()), project.name());
        // Boxes and displays show the experience's current name, so a rename tells the Boxes it is on to sync.
        if (!Objects.equals(oldName, project.name())) {
            List<Long> boxIds = boxRepository.findIdsByAssignedProject(id);
            if (!boxIds.isEmpty()) {
                events.publishEvent(new BoxesNeedSyncEvent(boxIds));
            }
        }
        return project;
    }
}
