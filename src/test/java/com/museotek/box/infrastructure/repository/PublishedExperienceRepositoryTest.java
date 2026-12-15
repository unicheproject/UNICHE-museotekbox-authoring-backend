package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.project.Project;
import com.museotek.box.domain.publish.PublishedExperience;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// The published_experiences mapping (changeset 0029, jsonb columns) and its queries, against real Postgres + Liquibase.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class PublishedExperienceRepositoryTest {

    @Autowired
    private TestEntityManager em;
    @Autowired
    private PublishedExperienceRepository publishedExperienceRepository;
    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private BoxRepository boxRepository;

    @Test
    void latestCopy_isTheHighestVersion_withItsListsReadBack() {
        Project project = project();
        String media = UUID.randomUUID().toString();
        em.persist(copy(project, 1, List.of()));
        em.persist(copy(project, 2, List.of(media)));
        em.persist(copy(project(), 5, List.of()));
        em.flush();
        em.clear();

        PublishedExperience latest = publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(project.getId()).orElseThrow();

        assertThat(latest.getVersion()).isEqualTo(2);
        assertThat(latest.getMediaIds()).containsExactly(media);
        assertThat(latest.getStartCard()).isEqualTo(RED);
        assertThat(latest.getContent()).contains("\"contentSchemaVersion\"");
    }

    @Test
    void startCardQueries_lookAtTheLatestCopyOfOtherLiveExperiencesOnTheSameBox() {
        Project quiz = project("Quiz");
        Project hunt = project("Hunt");
        Project story = project("Story");
        Project deleted = project("Old");
        deleted.setDeletedAt(Instant.now());
        Project draftOnly = project("Draft only");
        Project elsewhere = project("Elsewhere");
        em.persist(copy(quiz, 1, RED, List.of()));
        em.persist(copy(hunt, 1, BLUE, List.of()));
        em.persist(copy(hunt, 2, RED, List.of()));    // latest: now starts with red
        em.persist(copy(story, 1, RED, List.of()));
        em.persist(copy(story, 2, BLUE, List.of()));  // latest: moved away from red
        em.persist(copy(deleted, 1, RED, List.of()));
        em.persist(copy(elsewhere, 1, RED, List.of()));
        Box hallA = box("Hall A", quiz, hunt, story, deleted, draftOnly);
        box("Hall B", elsewhere);
        em.flush();

        assertThat(publishedExperienceRepository.findProjectNamesOnBoxWithStartCard(hallA.getId(), quiz.getId(), RED))
                .containsExactly("Hunt");
        assertThat(publishedExperienceRepository.findProjectNamesOnBoxWithStartCard(hallA.getId(), quiz.getId(), new CardRef(CardKind.ACTION_ROLE, "RIGHT")))
                .isEmpty();
        assertThat(publishedExperienceRepository.findBoxNamesWhereStartCardIsTaken(story.getId(), RED))
                .containsExactly("Hall A");
        assertThat(publishedExperienceRepository.findBoxNamesWhereStartCardIsTaken(elsewhere.getId(), RED))
                .isEmpty();
    }

    @Test
    void latestCopiesOnBox_areTheLatestOfEachLiveExperienceOnThatBox_byName() {
        Project quiz = project("Quiz");
        Project hunt = project("Hunt");
        Project deleted = project("Old");
        deleted.setDeletedAt(Instant.now());
        Project draftOnly = project("Draft only");
        Project elsewhere = project("Elsewhere");
        em.persist(copy(quiz, 1, RED, List.of()));
        em.persist(copy(quiz, 2, BLUE, List.of()));
        em.persist(copy(hunt, 1, RED, List.of()));
        em.persist(copy(deleted, 1, RED, List.of()));
        em.persist(copy(elsewhere, 1, RED, List.of()));
        Box hallA = box("Hall A", quiz, hunt, deleted, draftOnly);
        box("Hall B", elsewhere);
        em.flush();
        em.clear();

        List<PublishedExperience> copies = publishedExperienceRepository.findLatestCopiesOnBox(hallA.getId());

        assertThat(copies).extracting(PublishedExperience::getName).containsExactly("Hunt", "Quiz");
        assertThat(copies).extracting(PublishedExperience::getVersion).containsExactly(1, 2);
        assertThat(copies.get(0).getProject().getId()).isEqualTo(hunt.getId());
    }

    @Test
    void projectListQueries_sayWhichWerePublished_andWhichBoxesEachIsOn_byBoxName() {
        Project quiz = project("Quiz");
        Project hunt = project("Hunt");
        Project draftOnly = project("Draft only");
        Project notAsked = project("Not asked");
        em.persist(copy(quiz, 1, List.of()));
        em.persist(copy(quiz, 2, List.of()));
        em.persist(copy(notAsked, 1, List.of()));
        Box hallB = box("Hall B", quiz);
        Box hallA = box("Hall A", quiz, draftOnly);
        box("Hall C", notAsked);
        em.flush();
        em.clear();
        List<UUID> asked = List.of(quiz.getId(), hunt.getId(), draftOnly.getId());

        assertThat(publishedExperienceRepository.findPublishedProjectIds(asked)).containsExactly(quiz.getId());
        assertThat(boxRepository.findAssignedBoxes(asked))
                .extracting(BoxRepository.AssignedBox::getProjectId, BoxRepository.AssignedBox::getBoxId,
                        BoxRepository.AssignedBox::getBoxName)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(quiz.getId(), hallA.getId(), "Hall A"),
                        org.assertj.core.groups.Tuple.tuple(draftOnly.getId(), hallA.getId(), "Hall A"),
                        org.assertj.core.groups.Tuple.tuple(quiz.getId(), hallB.getId(), "Hall B"));
        assertThat(boxRepository.findAssignedBoxes(List.of(quiz.getId())))
                .extracting(BoxRepository.AssignedBox::getBoxName).containsExactly("Hall A", "Hall B");
    }

    @Test
    void inUseQueries_lookOnlyAtTheLatestCopy() {
        Project project = project("Quiz");
        String oldMedia = UUID.randomUUID().toString();
        String newMedia = UUID.randomUUID().toString();
        em.persist(copy(project, 1, RED, List.of(oldMedia)));
        em.persist(copy(project, 2, BLUE, List.of(newMedia)));
        em.flush();

        assertThat(publishedExperienceRepository.latestCopyUsesMedia(newMedia)).isTrue();
        assertThat(publishedExperienceRepository.latestCopyUsesMedia(oldMedia)).isFalse();
    }

    @Test
    void latestCopyOnBoxUsesMedia_onlyThatBoxsLiveExperiences_latestCopy() {
        String oldMedia = UUID.randomUUID().toString();
        String newMedia = UUID.randomUUID().toString();
        String otherBoxMedia = UUID.randomUUID().toString();
        String deletedMedia = UUID.randomUUID().toString();
        Project quiz = project("Quiz");
        Project elsewhere = project("Elsewhere");
        Project deleted = project("Deleted");
        deleted.setDeletedAt(Instant.parse("2026-11-10T10:00:00Z"));
        em.persist(copy(quiz, 1, List.of(oldMedia)));
        em.persist(copy(quiz, 2, List.of(newMedia)));
        em.persist(copy(elsewhere, 1, List.of(otherBoxMedia)));
        em.persist(copy(deleted, 1, List.of(deletedMedia)));
        Box hallA = box("Hall A", quiz, deleted);
        box("Hall B", elsewhere);
        em.flush();

        assertThat(publishedExperienceRepository.latestCopyOnBoxUsesMedia(hallA.getId(), newMedia)).isTrue();
        assertThat(publishedExperienceRepository.latestCopyOnBoxUsesMedia(hallA.getId(), oldMedia)).isFalse();
        assertThat(publishedExperienceRepository.latestCopyOnBoxUsesMedia(hallA.getId(), otherBoxMedia)).isFalse();
        assertThat(publishedExperienceRepository.latestCopyOnBoxUsesMedia(hallA.getId(), deletedMedia)).isFalse();
    }

    @Test
    void neverPublished_hasNoLatestCopy() {
        assertThat(publishedExperienceRepository.findTopByProjectIdOrderByVersionDesc(project().getId())).isEmpty();
    }

    @Test
    void findByIdForUpdate_findsTheProject() {
        Project project = project();
        em.flush();

        assertThat(projectRepository.findByIdForUpdate(project.getId())).contains(project);
    }

    private static final CardRef RED = new CardRef(CardKind.COLOURED_CARD, "RED");
    // A start card that differs from RED in its type only, and is a different kind: an image.
    private static final CardRef BLUE = new CardRef(CardKind.PRINTED_IMAGE, "https://example.org/blue.png");
    private final UUID orgId = UUID.randomUUID();

    private Project project() {
        return project("Quiz");
    }

    private Project project(String name) {
        Project project = new Project();
        project.setId(UUID.randomUUID());
        project.setOrgId(orgId);
        project.setName(name);
        return em.persist(project);
    }

    private Box box(String name, Project... projects) {
        Box box = new Box();
        box.setOrgId(orgId);
        box.setName(name);
        box.setSerialNumber(UUID.randomUUID().toString());
        box.getAssignedProjects().addAll(List.of(projects));
        return em.persist(box);
    }

    private static PublishedExperience copy(Project project, int version, List<String> mediaIds) {
        return copy(project, version, RED, mediaIds);
    }

    private static PublishedExperience copy(Project project, int version, CardRef startCard, List<String> mediaIds) {
        return new PublishedExperience(project, version, project.getName(), ExperienceOutput.DISPLAY, startCard,
                "{\"contentSchemaVersion\":2,\"scenes\":[]}", mediaIds,
                Instant.parse("2026-11-03T10:00:00Z"), "someone");
    }
}
