package com.museotek.box.application.box;

import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.project.Project;
import com.museotek.box.infrastructure.repository.DisplaySessionRepository;
import com.museotek.box.infrastructure.repository.ProjectRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Adds to Boxes what the CMS shows next to them ({@link BoxView}): one query for the paired displays and one for the
 * names of what they play, for the whole list.
 */
@Service
public class BoxViews {

    private final DisplaySessionRepository displaySessionRepository;
    private final ProjectRepository projectRepository;
    private final DisplayPresence displayPresence;
    private final Clock clock;

    public BoxViews(DisplaySessionRepository displaySessionRepository, ProjectRepository projectRepository,
                    DisplayPresence displayPresence, Clock clock) {
        this.displaySessionRepository = displaySessionRepository;
        this.projectRepository = projectRepository;
        this.displayPresence = displayPresence;
        this.clock = clock;
    }

    public BoxView of(Box box) {
        return of(List.of(box)).get(0);
    }

    public List<BoxView> of(List<Box> boxes) {
        if (boxes.isEmpty()) {
            return List.of();
        }
        List<Long> boxIds = boxes.stream().map(Box::getId).toList();
        Set<Long> paired = new HashSet<>(displaySessionRepository.findBoxIdsWithActiveSession(boxIds, clock.instant()));

        // The project is a lazy reference: its id is known without loading it, its name is not.
        Set<UUID> playing = new HashSet<>();
        for (Box box : boxes) {
            if (box.getCurrentProject() != null) {
                playing.add(box.getCurrentProject().getId());
            }
        }
        Map<UUID, String> names = new HashMap<>();
        if (!playing.isEmpty()) {
            for (Project project : projectRepository.findAllById(playing)) {
                names.put(project.getId(), project.getName());
            }
        }

        return boxes.stream().map(box -> {
            BoxView.CurrentProject current = null;
            if (box.getCurrentProject() != null) {
                UUID id = box.getCurrentProject().getId();
                current = new BoxView.CurrentProject(id, names.get(id));
            }
            return new BoxView(box, paired.contains(box.getId()), displayPresence.isDisplayConnected(box.getId()),
                    current);
        }).toList();
    }
}
