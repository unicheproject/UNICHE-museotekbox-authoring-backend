package com.museotek.box.domain.publish;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.project.Project;
import com.museotek.box.domain.scanobject.CardRef;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PublishedExperienceTest {

    @Test
    void currentName_isTheProjectsNameNow_notTheNameAtPublish() {
        Project project = new Project();
        project.setName("Old Wing");
        PublishedExperience copy = copyOf(project);

        project.setName("Renamed Wing");

        assertThat(copy.getName()).isEqualTo("Old Wing");
        assertThat(copy.currentName()).isEqualTo("Renamed Wing");
    }

    @Test
    void currentName_fallsBackToTheNameAtPublish_whenTheProjectHasNone() {
        Project project = new Project();
        project.setName("Old Wing");
        PublishedExperience copy = copyOf(project);

        project.setName(null);

        assertThat(copy.currentName()).isEqualTo("Old Wing");
    }

    private static PublishedExperience copyOf(Project project) {
        return new PublishedExperience(project, 1, project.getName(), ExperienceOutput.DISPLAY,
                new CardRef(CardKind.COLOURED_CARD, "RED"), "{}", List.of(), Instant.now(), null);
    }
}
