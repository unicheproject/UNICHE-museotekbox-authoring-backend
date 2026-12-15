package com.museotek.box.application.player;

import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.publish.PublishedExperience;

import java.util.UUID;

/** The latest published copy of an experience, without its content: what a Box can start and with which card. */
public record PlayerExperience(UUID projectId, String name, int version, ExperienceOutput output, StartCard startCard) {

    /** The kind of card that starts the experience: any card with this kind and type. */
    public record StartCard(String kind, String type) {
    }

    static PlayerExperience of(PublishedExperience copy) {
        return new PlayerExperience(copy.getProject().getId(), copy.currentName(), copy.getVersion(), copy.getOutput(),
                new StartCard(copy.getStartCard().getKind().name(), copy.getStartCard().getType()));
    }
}
