package com.museotek.box.application.organisation;

import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueCalls;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationSummaryDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrgMemberDto;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ListOrgMembersQueryTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-11-02T10:00:00Z");

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final OrgMembersCollector collector = new OrgMembersCollector(catalogueClient, new CatalogueCalls(),
            userRepository, Clock.fixed(NOW, ZoneOffset.UTC), "museotekbox");
    private final ListOrgMembersQuery query = new ListOrgMembersQuery(collector);

    private final UUID orgId = UUID.randomUUID();
    private final UUID boxProject = UUID.randomUUID();
    private final UUID otherBoxProject = UUID.randomUUID();
    private final UUID iguideProject = UUID.randomUUID();

    @Test
    void managersAndInvitees_onlyFromMuseotekBoxProjects_withStatusNameAndLastSeen() {
        when(catalogueClient.listProjectsForOrg(orgId)).thenReturn(List.of(
                project(boxProject, "museotekbox"), project(iguideProject, "iguide"), project(otherBoxProject, "museotekbox")));
        when(catalogueClient.listOrgMembers(orgId)).thenReturn(List.of(
                new CatalogueOrgMemberDto("u-1", "maria@museum.gr", "Maria", "MANAGER", T1)));
        when(catalogueClient.listInvitationsForProject(boxProject)).thenReturn(List.of(
                invitation("Nikos@Museum.gr", "ACCEPTED", null),
                invitation("maria@museum.gr", "ACCEPTED", null),
                invitation("eleni@museum.gr", "PENDING", NOW.plusSeconds(3600)),
                invitation("late@museum.gr", "PENDING", NOW.minusSeconds(60)),
                invitation("gone@museum.gr", "REVOKED", null)));
        when(catalogueClient.listInvitationsForProject(otherBoxProject)).thenReturn(List.of(
                invitation("eleni@museum.gr", "ACCEPTED", null)));
        when(userRepository.findByLowerCaseEmailIn(any())).thenReturn(List.of(
                user("nikos@museum.gr", "Nikos P.", T1), user("NIKOS@museum.gr", "Nikos", T2),
                user("maria@museum.gr", "Maria from Keycloak", T2)));

        List<OrgMemberView> members = query.execute(orgId);

        assertThat(members).containsExactly(
                new OrgMemberView("u-1", "maria@museum.gr", "Maria", "MANAGER", "ACTIVE", T1, T2),
                new OrgMemberView(null, "Nikos@Museum.gr", "Nikos", "CURATOR", "ACTIVE", T1, T2),
                new OrgMemberView(null, "eleni@museum.gr", null, "CURATOR", "ACTIVE", T1, null));
        verify(catalogueClient, never()).listInvitationsForProject(iguideProject);
        verify(userRepository).findByLowerCaseEmailIn(
                Set.of("maria@museum.gr", "nikos@museum.gr", "eleni@museum.gr"));
    }

    @Test
    void aPendingInvitation_isListedAsInvited() {
        when(catalogueClient.listProjectsForOrg(orgId)).thenReturn(List.of(project(boxProject, "museotekbox")));
        when(catalogueClient.listInvitationsForProject(boxProject)).thenReturn(List.of(
                invitation("eleni@museum.gr", "PENDING", NOW.plusSeconds(3600))));

        assertThat(query.execute(orgId)).containsExactly(
                new OrgMemberView(null, "eleni@museum.gr", null, "CURATOR", "INVITED", T1, null, "inv-eleni@museum.gr"));
    }

    @Test
    void severalOrgs_eachGetTheirOwnMembers_fromOneRoundOfInvitationCalls() {
        UUID otherOrg = UUID.randomUUID();
        when(catalogueClient.listProjectsForOrg(orgId)).thenReturn(List.of(project(boxProject, "museotekbox")));
        when(catalogueClient.listProjectsForOrg(otherOrg)).thenReturn(List.of(project(otherBoxProject, "museotekbox")));
        when(catalogueClient.listOrgMembers(otherOrg)).thenReturn(List.of(
                new CatalogueOrgMemberDto("u-2", "nikos@museum.gr", "Nikos", "MANAGER", T2)));
        when(catalogueClient.listInvitationsForProject(boxProject)).thenReturn(List.of(
                invitation("nikos@museum.gr", "ACCEPTED", null)));
        when(catalogueClient.listInvitationsForProject(otherBoxProject)).thenReturn(List.of(
                invitation("eleni@museum.gr", "PENDING", NOW.plusSeconds(60))));

        var members = collector.forOrgs(List.of(orgId, otherOrg));

        assertThat(members.keySet()).containsExactly(orgId, otherOrg);
        assertThat(members.get(orgId)).containsExactly(
                new OrgMemberView(null, "nikos@museum.gr", null, "CURATOR", "ACTIVE", T1, null));
        assertThat(members.get(otherOrg)).containsExactly(
                new OrgMemberView("u-2", "nikos@museum.gr", "Nikos", "MANAGER", "ACTIVE", T2, null),
                new OrgMemberView(null, "eleni@museum.gr", null, "CURATOR", "INVITED", T1, null, "inv-eleni@museum.gr"));
    }

    @Test
    void members_andPendingOrgInvitations_rankBelowManagersAndAboveCurators() {
        when(catalogueClient.listProjectsForOrg(orgId)).thenReturn(List.of(project(boxProject, "museotekbox")));
        when(catalogueClient.listOrgMembers(orgId)).thenReturn(List.of(
                new CatalogueOrgMemberDto("u-1", "maria@museum.gr", "Maria", "MANAGER", T1),
                new CatalogueOrgMemberDto("u-2", "nikos@museum.gr", "Nikos", "MEMBER", T2)));
        when(catalogueClient.listInvitationsForOrganisation(orgId)).thenReturn(List.of(
                orgInvitation("eleni@museum.gr", "MANAGER", "PENDING", NOW.plusSeconds(3600)),
                orgInvitation("nikos@museum.gr", "MANAGER", "PENDING", NOW.plusSeconds(3600)),
                orgInvitation("old@museum.gr", "MEMBER", "ACCEPTED", null),
                orgInvitation("late@museum.gr", "MEMBER", "PENDING", NOW.minusSeconds(60))));
        when(catalogueClient.listInvitationsForProject(boxProject)).thenReturn(List.of(
                invitation("nikos@museum.gr", "ACCEPTED", null),
                invitation("eleni@museum.gr", "PENDING", NOW.plusSeconds(3600))));

        assertThat(query.execute(orgId)).containsExactly(
                new OrgMemberView("u-1", "maria@museum.gr", "Maria", "MANAGER", "ACTIVE", T1, null),
                new OrgMemberView("u-2", "nikos@museum.gr", "Nikos", "MEMBER", "ACTIVE", T2, null),
                new OrgMemberView(null, "eleni@museum.gr", null, "MANAGER", "INVITED", T1, null, "org-inv-eleni@museum.gr"));
    }

    @Test
    void anOrgWithNoOne_doesNotLookUpUsers() {
        assertThat(query.execute(orgId)).isEmpty();
        verify(userRepository, never()).findByLowerCaseEmailIn(any());
    }

    private CatalogueProjectDto project(UUID id, String tool) {
        return new CatalogueProjectDto(id.toString(), orgId.toString(), "Project", "project", "ACTIVE",
                new CatalogueProjectDto.CatalogueToolDto(tool), T1, T1);
    }

    private CatalogueInvitationSummaryDto invitation(String email, String status, Instant expiresAt) {
        return new CatalogueInvitationSummaryDto("inv-" + email, boxProject.toString(), "Project",
                orgId.toString(), "Museum", email, "CURATOR", status, expiresAt, T1);
    }

    private CatalogueInvitationSummaryDto orgInvitation(String email, String role, String status, Instant expiresAt) {
        return new CatalogueInvitationSummaryDto("org-inv-" + email, null, null,
                orgId.toString(), "Museum", email, role, status, expiresAt, T1);
    }

    private static User user(String email, String name, Instant lastSeenAt) {
        User user = new User();
        user.setEmail(email);
        user.setDisplayName(name);
        user.setLastSeenAt(lastSeenAt);
        return user;
    }
}
