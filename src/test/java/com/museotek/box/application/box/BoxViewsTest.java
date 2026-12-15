package com.museotek.box.application.box;

import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.project.Project;
import com.museotek.box.infrastructure.repository.DisplaySessionRepository;
import com.museotek.box.infrastructure.repository.ProjectRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BoxViewsTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    private final DisplaySessionRepository displaySessionRepository = mock(DisplaySessionRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final DisplayPresence displayPresence = mock(DisplayPresence.class);
    private final BoxViews boxViews = new BoxViews(displaySessionRepository, projectRepository, displayPresence,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void eachBox_getsPairedConnectedAndWhatItPlaysByName() {
        Project quiz = project("Quiz");
        Box playing = box(1L, quiz);
        Box idle = box(2L, null);
        when(displaySessionRepository.findBoxIdsWithActiveSession(List.of(1L, 2L), NOW)).thenReturn(List.of(1L, 2L));
        when(displayPresence.isDisplayConnected(1L)).thenReturn(true);
        when(projectRepository.findAllById(Set.of(quiz.getId()))).thenReturn(List.of(quiz));

        assertThat(boxViews.of(List.of(playing, idle))).containsExactly(
                new BoxView(playing, true, true, new BoxView.CurrentProject(quiz.getId(), "Quiz")),
                new BoxView(idle, true, false, null));
    }

    @Test
    void aBoxWithNoDisplay_andNothingPlaying_skipsTheProjectLookup() {
        Box box = box(3L, null);

        assertThat(boxViews.of(box)).isEqualTo(new BoxView(box, false, false, null));
        verifyNoInteractions(projectRepository);
    }

    private static Project project(String name) {
        Project project = new Project();
        project.setId(UUID.randomUUID());
        project.setName(name);
        return project;
    }

    private static Box box(Long id, Project playing) {
        Box box = new Box();
        box.setId(id);
        box.setCurrentProject(playing);
        return box;
    }
}
