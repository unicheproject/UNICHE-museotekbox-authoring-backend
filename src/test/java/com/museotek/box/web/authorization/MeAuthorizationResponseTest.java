package com.museotek.box.web.authorization;

import com.museotek.box.infrastructure.catalogue.CatalogueMeAuthorizationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.application.organisation.OrganisationView;
import com.museotek.box.web.organisation.OrganisationResponse;
import com.museotek.box.web.project.ProjectResponse;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Catalogue's member-role fields and permissions reach our responses unchanged. */
class MeAuthorizationResponseTest {

    @Test
    void meAuthorization_passesOnMemberOrganisationsAndCreatedProjects() {
        CatalogueMeAuthorizationDto dto = new CatalogueMeAuthorizationDto("sub", false, List.of("org-a"),
                List.of(new CatalogueMeAuthorizationDto.ProjectMembershipView("p1", "org-a", "CURATOR")),
                List.of("org-b"), List.of(new CatalogueMeAuthorizationDto.CreatedProjectView("p2", "org-b")),
                "etag", 60);

        MeAuthorizationResponse response = MeAuthorizationResponse.from(dto);

        assertThat(response.memberOrganisations()).containsExactly("org-b");
        assertThat(response.createdProjects())
                .containsExactly(new MeAuthorizationResponse.CreatedProjectResponse("p2", "org-b"));
        assertThat(response.managedOrganisations()).containsExactly("org-a");
    }

    @Test
    void projectAndOrganisation_passOnPermissions_orNullWhenCatalogueSentNone() {
        CatalogueProjectDto.CatalogueToolDto tool = new CatalogueProjectDto.CatalogueToolDto("museotek-box");
        Instant now = Instant.parse("2026-12-22T10:00:00Z");
        CatalogueProjectDto withPermissions = new CatalogueProjectDto("p1", "org-a", "Wing", "wing", "ACTIVE", tool,
                now, now, new CatalogueProjectDto.Permissions(true, false, true));
        CatalogueProjectDto without = new CatalogueProjectDto("p2", "org-a", "Hall", "hall", "ACTIVE", tool, now, now);

        assertThat(ProjectResponse.from(withPermissions).permissions())
                .isEqualTo(new ProjectResponse.Permissions(true, false, true));
        assertThat(ProjectResponse.from(without).permissions()).isNull();

        CatalogueOrganisationDto organisation = new CatalogueOrganisationDto("org-a", "Benaki", "benaki", "ACTIVE",
                false, now, new CatalogueOrganisationDto.Permissions(true, false));
        assertThat(OrganisationResponse.from(new OrganisationView(organisation, null)).permissions())
                .isEqualTo(new OrganisationResponse.Permissions(true, false));
    }
}
