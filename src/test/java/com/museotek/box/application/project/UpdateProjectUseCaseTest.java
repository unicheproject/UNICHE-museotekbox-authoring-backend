package com.museotek.box.application.project;

import com.museotek.box.application.box.BoxesNeedSyncEvent;
import com.museotek.box.domain.project.Project;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueNotFoundException;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.catalogue.CatalogueUpdateProjectRequest;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UpdateProjectUseCaseTest {

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final ProjectCompanionSyncService companionSync = mock(ProjectCompanionSyncService.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final BoxRepository boxRepository = mock(BoxRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final UpdateProjectUseCase useCase =
            new UpdateProjectUseCase(catalogueClient, companionSync, projectRepository, boxRepository, events);

    @Test
    void success_updatesInCatalogueThenUpsertsCompanionRow() {
        UUID id = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        CatalogueUpdateProjectRequest request = new CatalogueUpdateProjectRequest("Renamed Wing");
        CatalogueProjectDto updated = new CatalogueProjectDto(
                id.toString(), orgId.toString(), "Renamed Wing", "wing", "ACTIVE",
                new CatalogueProjectDto.CatalogueToolDto("museotek-box"), Instant.now(), Instant.now());
        when(catalogueClient.updateProject(id, request)).thenReturn(updated);

        CatalogueProjectDto result = useCase.execute(id, request);

        assertThat(result).isSameAs(updated);
        verify(companionSync).upsert(id, orgId, "Renamed Wing");
    }

    @Test
    void rename_tellsTheBoxesItIsOnToSync() {
        UUID id = UUID.randomUUID();
        CatalogueUpdateProjectRequest request = new CatalogueUpdateProjectRequest("Renamed Wing");
        when(projectRepository.findById(id)).thenReturn(Optional.of(localProject("Old Wing")));
        when(catalogueClient.updateProject(id, request)).thenReturn(catalogueProject(id, "Renamed Wing"));
        when(boxRepository.findIdsByAssignedProject(id)).thenReturn(List.of(4L, 9L));

        useCase.execute(id, request);

        verify(events).publishEvent(new BoxesNeedSyncEvent(List.of(4L, 9L)));
    }

    @Test
    void sameName_orOnNoBox_tellsNobody() {
        UUID id = UUID.randomUUID();
        CatalogueUpdateProjectRequest request = new CatalogueUpdateProjectRequest("Wing");
        when(projectRepository.findById(id)).thenReturn(Optional.of(localProject("Wing")));
        when(catalogueClient.updateProject(id, request)).thenReturn(catalogueProject(id, "Wing"));
        when(boxRepository.findIdsByAssignedProject(id)).thenReturn(List.of(4L));

        useCase.execute(id, request);

        when(projectRepository.findById(id)).thenReturn(Optional.of(localProject("Old Wing")));
        when(boxRepository.findIdsByAssignedProject(id)).thenReturn(List.of());

        useCase.execute(id, request);

        verify(events, never()).publishEvent(any());
    }

    private static Project localProject(String name) {
        Project project = new Project();
        project.setName(name);
        return project;
    }

    private static CatalogueProjectDto catalogueProject(UUID id, String name) {
        return new CatalogueProjectDto(id.toString(), UUID.randomUUID().toString(), name, "wing", "ACTIVE",
                new CatalogueProjectDto.CatalogueToolDto("museotek-box"), Instant.now(), Instant.now());
    }

    @Test
    void catalogueNotFound_neverTouchesLocalCompanionRow() {
        UUID id = UUID.randomUUID();
        CatalogueUpdateProjectRequest request = new CatalogueUpdateProjectRequest("Renamed Wing");
        when(catalogueClient.updateProject(id, request)).thenThrow(new CatalogueNotFoundException("gone"));

        assertThatThrownBy(() -> useCase.execute(id, request)).isInstanceOf(CatalogueNotFoundException.class);

        verifyNoInteractions(companionSync);
    }
}
