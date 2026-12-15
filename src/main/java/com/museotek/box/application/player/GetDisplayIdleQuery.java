package com.museotek.box.application.player;

import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.box.BoxNotFoundException;
import com.museotek.box.domain.box.BoxStatus;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.PublishedExperienceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * What a display shows while idle: the organisation, its Box and the experiences a visitor can start there, each
 * with its start card. Local tables only, never Catalogue: the display has no user login to ask it with.
 */
@Service
public class GetDisplayIdleQuery {

    public record StartCard(String kind, String type) {
    }

    public record IdleExperience(UUID projectId, String name, ExperienceOutput output, StartCard startCard) {
    }

    /** {@code orgName} is null for a display opened before the name was stored; open it again to fill it. */
    public record DisplayIdleView(String orgName, Long boxId, String boxName, BoxStatus boxStatus,
                                  List<IdleExperience> experiences) {

        public DisplayIdleView {
            experiences = List.copyOf(experiences);
        }
    }

    private final BoxRepository boxRepository;
    private final PublishedExperienceRepository publishedExperienceRepository;

    public GetDisplayIdleQuery(BoxRepository boxRepository, PublishedExperienceRepository publishedExperienceRepository) {
        this.boxRepository = boxRepository;
        this.publishedExperienceRepository = publishedExperienceRepository;
    }

    @Transactional(readOnly = true)
    public DisplayIdleView execute(PlayerDisplayView display) {
        // The token was just checked against this Box, so it only fails in a race with deleting the Box.
        Box box = boxRepository.findById(display.boxId())
                .orElseThrow(() -> new BoxNotFoundException("No box " + display.boxId()));
        List<IdleExperience> experiences = publishedExperienceRepository.findLatestCopiesOnBox(box.getId()).stream()
                .map(copy -> new IdleExperience(copy.getProject().getId(), copy.currentName(), copy.getOutput(),
                        new StartCard(copy.getStartCard().getKind().name(), copy.getStartCard().getType())))
                .toList();
        return new DisplayIdleView(display.orgName(), box.getId(), box.getName(), box.getStatus(), experiences);
    }
}
