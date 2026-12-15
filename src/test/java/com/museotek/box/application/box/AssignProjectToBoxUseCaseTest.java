package com.museotek.box.application.box;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.application.orgaccess.OrgManagerRequiredException;
import com.museotek.box.application.projectaccess.ProjectAccessGuard;
import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.box.BoxNotFoundException;
import com.museotek.box.domain.box.ProjectNotInBoxOrgException;
import com.museotek.box.domain.box.StartCardInUseException;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.project.Project;
import com.museotek.box.domain.publish.PublishedExperience;
import com.museotek.box.domain.publish.UnpublishedExperienceNotAssignableException;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.ProjectRepository;
import com.museotek.box.infrastructure.repository.PublishedExperienceRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AssignProjectToBoxUseCaseTest {

    private static final CardRef RED = new CardRef(CardKind.COLOURED_CARD, "RED");

    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ProjectAccessGuard projectAccessGuard = mock(ProjectAccessGuard.class);
    private final BoxRepository boxRepository = mock(BoxRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final PublishedExperienceRepository publishedExperienceRepository = mock(PublishedExperienceRepository.class);
    private final BoxStartCards boxStartCards = mock(BoxStartCards.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AssignProjectToBoxUseCase useCase = new AssignProjectToBoxUseCase(
            orgAccessGuard, projectAccessGuard, boxRepository, projectRepository, publishedExperienceRepository, boxStartCards,
            events);

    private final UUID orgId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();

    @Test
    void success_addsProjectToBox() {
        Box box = new Box();
        Project project = projectWithId(projectId);
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(projectAccessGuard.requireAccess(projectId)).thenReturn(catalogueProject(orgId));
        when(projectRepository.getReferenceById(projectId)).thenReturn(project);
        when(publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(projectId))
                .thenReturn(Optional.of(copyStartingWith(project, RED)));

        useCase.execute(orgId, 1L, projectId);

        assertThat(box.getAssignedProjects()).containsExactly(project);
        verify(boxStartCards).requireFreeOnBox(1L, projectId, RED);
        verify(events).publishEvent(new BoxesNeedSyncEvent(List.of(1L)));
    }

    @Test
    void locksTheProjectThenTheBox_beforeTheStartCardCheck() {
        Box box = new Box();
        Project project = projectWithId(projectId);
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(projectAccessGuard.requireAccess(projectId)).thenReturn(catalogueProject(orgId));
        when(projectRepository.getReferenceById(projectId)).thenReturn(project);
        when(publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(projectId))
                .thenReturn(Optional.of(copyStartingWith(project, RED)));

        useCase.execute(orgId, 1L, projectId);

        InOrder order = inOrder(projectAccessGuard, projectRepository, boxRepository, boxStartCards);
        order.verify(projectAccessGuard).requireAccess(projectId);
        order.verify(projectRepository).findByIdForUpdate(projectId);
        order.verify(boxRepository).lockById(1L);
        order.verify(boxStartCards).requireFreeOnBox(1L, projectId, RED);
    }

    @Test
    void alreadyAssigned_isANoOp_withoutCheckingAgain() {
        Box box = new Box();
        Project project = projectWithId(projectId);
        box.getAssignedProjects().add(project);
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(boxRepository.findAssignedProjectIds(1L)).thenReturn(List.of(projectId));
        when(projectAccessGuard.requireAccess(projectId)).thenReturn(catalogueProject(orgId));

        useCase.execute(orgId, 1L, projectId);

        assertThat(box.getAssignedProjects()).containsExactly(project);
        verifyNoInteractions(publishedExperienceRepository, boxStartCards);
    }

    @Test
    void neverPublished_isRefused() {
        Box box = new Box();
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(projectAccessGuard.requireAccess(projectId)).thenReturn(catalogueProject(orgId));
        when(publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, projectId))
                .isInstanceOf(UnpublishedExperienceNotAssignableException.class);

        assertThat(box.getAssignedProjects()).isEmpty();
        verifyNoInteractions(boxStartCards);
    }

    @Test
    void startCardAlreadyUsedOnTheBox_isRefused() {
        Box box = new Box();
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(projectAccessGuard.requireAccess(projectId)).thenReturn(catalogueProject(orgId));
        when(publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(projectId))
                .thenReturn(Optional.of(copyStartingWith(projectWithId(projectId), RED)));
        doThrow(new StartCardInUseException("taken")).when(boxStartCards).requireFreeOnBox(1L, projectId, RED);

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, projectId)).isInstanceOf(StartCardInUseException.class);

        assertThat(box.getAssignedProjects()).isEmpty();
    }

    @Test
    void projectFromAnotherOrg_throwsAndAssignsNothing() {
        Box box = new Box();
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(projectAccessGuard.requireAccess(projectId)).thenReturn(catalogueProject(UUID.randomUUID()));

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, projectId)).isInstanceOf(ProjectNotInBoxOrgException.class);

        assertThat(box.getAssignedProjects()).isEmpty();
    }

    @Test
    void projectAccessDenied_assignsNothing() {
        Box box = new Box();
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(box));
        when(projectAccessGuard.requireAccess(projectId)).thenThrow(new CatalogueForbiddenException("not a member"));

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, projectId)).isInstanceOf(CatalogueForbiddenException.class);

        assertThat(box.getAssignedProjects()).isEmpty();
        verifyNoInteractions(projectRepository);
    }

    @Test
    void boxNotFoundForOrg_neverChecksProject() {
        when(boxRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, projectId)).isInstanceOf(BoxNotFoundException.class);

        verifyNoInteractions(projectAccessGuard);
    }

    @Test
    void notOrgManager_neverTouchesRepository() {
        when(orgAccessGuard.requireManager(orgId)).thenThrow(new OrgManagerRequiredException("not a manager"));

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, projectId)).isInstanceOf(OrgManagerRequiredException.class);

        verifyNoInteractions(boxRepository);
    }

    private static PublishedExperience copyStartingWith(Project project, CardRef card) {
        return new PublishedExperience(project, 1, "Wing", ExperienceOutput.DISPLAY, card, "{}",
                List.of(), Instant.now(), "someone");
    }

    private static Project projectWithId(UUID id) {
        Project project = new Project();
        project.setId(id);
        return project;
    }

    private CatalogueProjectDto catalogueProject(UUID projectOrgId) {
        return new CatalogueProjectDto(
                projectId.toString(), projectOrgId.toString(), "Wing", "wing", "ACTIVE",
                new CatalogueProjectDto.CatalogueToolDto("museotek-box"), Instant.now(), Instant.now());
    }
}
