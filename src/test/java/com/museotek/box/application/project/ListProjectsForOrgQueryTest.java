package com.museotek.box.application.project;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.PublishedExperienceRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListProjectsForOrgQueryTest {

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final PublishedExperienceRepository publishedExperienceRepository = mock(PublishedExperienceRepository.class);
    private final BoxRepository boxRepository = mock(BoxRepository.class);
    private final ListProjectsForOrgQuery query =
            new ListProjectsForOrgQuery(catalogueClient, publishedExperienceRepository, boxRepository, "museotekbox");

    private final UUID orgId = UUID.randomUUID();

    @Test
    void museotekBoxProjectsOnly_eachWithPublishedAndItsBoxes() {
        CatalogueProjectDto quiz = project("Quiz", "museotekbox");
        CatalogueProjectDto hunt = project("Hunt", "museotekbox");
        CatalogueProjectDto guide = project("Guide", "iguide");
        UUID quizId = UUID.fromString(quiz.id());
        UUID huntId = UUID.fromString(hunt.id());
        when(catalogueClient.listProjectsForOrg(orgId)).thenReturn(List.of(quiz, guide, hunt));
        when(publishedExperienceRepository.findPublishedProjectIds(List.of(quizId, huntId))).thenReturn(List.of(quizId));
        when(boxRepository.findAssignedBoxes(List.of(quizId, huntId))).thenReturn(List.of(
                assigned(quizId, 4L, "Hall A"), assigned(quizId, 9L, "Hall B")));

        assertThat(query.execute(orgId)).containsExactly(
                new OrgProjectView(quiz, true, List.of(new OrgProjectView.BoxRef(4L, "Hall A"),
                        new OrgProjectView.BoxRef(9L, "Hall B"))),
                new OrgProjectView(hunt, false, List.of()));
    }

    @Test
    void noMuseotekBoxProjects_skipsTheDatabase() {
        when(catalogueClient.listProjectsForOrg(orgId)).thenReturn(List.of(project("Guide", "iguide")));

        assertThat(query.execute(orgId)).isEmpty();
        verifyNoInteractions(publishedExperienceRepository, boxRepository);
    }

    private CatalogueProjectDto project(String name, String tool) {
        return new CatalogueProjectDto(UUID.randomUUID().toString(), orgId.toString(), name, name.toLowerCase(),
                "ACTIVE", new CatalogueProjectDto.CatalogueToolDto(tool), Instant.now(), Instant.now());
    }

    private static BoxRepository.AssignedBox assigned(UUID projectId, Long boxId, String boxName) {
        return new BoxRepository.AssignedBox() {
            public UUID getProjectId() {
                return projectId;
            }

            public Long getBoxId() {
                return boxId;
            }

            public String getBoxName() {
                return boxName;
            }
        };
    }
}
