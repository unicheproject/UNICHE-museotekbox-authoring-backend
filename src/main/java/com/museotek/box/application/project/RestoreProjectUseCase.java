package com.museotek.box.application.project;

import com.museotek.box.application.box.BoxStartCards;
import com.museotek.box.application.box.BoxesNeedSyncEvent;
import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.ProjectRepository;
import com.museotek.box.infrastructure.repository.PublishedExperienceRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Restores a deleted experience in Catalogue and locally. While it was deleted, its start card didn't count on its
 * Boxes, so another experience with the same start card may have been assigned to one of them since. That is checked
 * first: two experiences on one Box never share a start card (409 START_CARD_IN_USE, nothing restored).
 */
@Service
public class RestoreProjectUseCase {

    private final CatalogueClient catalogueClient;
    private final ProjectCompanionSyncService companionSync;
    private final BoxRepository boxRepository;
    private final ProjectRepository projectRepository;
    private final PublishedExperienceRepository publishedExperienceRepository;
    private final OrgAccessGuard orgAccessGuard;
    private final BoxStartCards boxStartCards;
    private final ApplicationEventPublisher events;

    public RestoreProjectUseCase(CatalogueClient catalogueClient, ProjectCompanionSyncService companionSync,
                                 BoxRepository boxRepository, ProjectRepository projectRepository,
                                 PublishedExperienceRepository publishedExperienceRepository, OrgAccessGuard orgAccessGuard,
                                 BoxStartCards boxStartCards, ApplicationEventPublisher events) {
        this.catalogueClient = catalogueClient;
        this.companionSync = companionSync;
        this.boxRepository = boxRepository;
        this.projectRepository = projectRepository;
        this.publishedExperienceRepository = publishedExperienceRepository;
        this.orgAccessGuard = orgAccessGuard;
        this.boxStartCards = boxStartCards;
        this.events = events;
    }

    public CatalogueProjectDto execute(UUID id) {
        requireStartCardFreeOnItsBoxes(id);
        CatalogueProjectDto project = catalogueClient.restoreProject(id);
        companionSync.upsert(id, UUID.fromString(project.orgId()), project.name());
        // Boxes that have it assigned stop or start playing it.
        List<Long> boxIds = boxRepository.findIdsByAssignedProject(id);
        if (!boxIds.isEmpty()) {
            events.publishEvent(new BoxesNeedSyncEvent(boxIds));
        }
        return project;
    }

    // Before Catalogue restores anything. Only an experience that was published can be on a Box; the org check comes
    // first so the clash message (box names) only reaches members of the experience's organisation.
    private void requireStartCardFreeOnItsBoxes(UUID id) {
        projectRepository.findById(id).ifPresent(local -> {
            orgAccessGuard.requireAccess(local.getOrgId());
            publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(id)
                    .ifPresent(latest -> boxStartCards.requireFreeOnAssignedBoxes(id, latest.getStartCard()));
        });
    }
}
