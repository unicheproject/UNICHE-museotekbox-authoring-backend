package com.museotek.box.application.user;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.organisation.OrgMemberView;
import com.museotek.box.application.organisation.OrgMembersCollector;
import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListUsersQueryTest {

    private static final Instant T1 = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-11-02T10:00:00Z");

    private final PlatformAdminGuard guard = mock(PlatformAdminGuard.class);
    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final OrgMembersCollector collector = mock(OrgMembersCollector.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ListUsersQuery query = new ListUsersQuery(guard, catalogueClient, collector, userRepository);

    private final UUID museumA = UUID.randomUUID();
    private final UUID museumB = UUID.randomUUID();

    @Test
    void everyLoginAndEveryMember_onceEach_withTheirOrganisations_sortedByName() {
        when(catalogueClient.listOrganisations()).thenReturn(List.of(
                new CatalogueOrganisationDto(museumA.toString(), "Museum A", "a", "ACTIVE", false, null),
                new CatalogueOrganisationDto(museumB.toString(), "Museum B", "b", "ACTIVE", false, null)));
        when(collector.forOrgs(List.of(museumA, museumB))).thenReturn(Map.of(
                museumA, List.of(
                        new OrgMemberView("u-1", "maria@museum.gr", "Maria", "MANAGER", "ACTIVE", T1, T2),
                        new OrgMemberView(null, "eleni@museum.gr", null, "CURATOR", "INVITED", T1, null, "inv-1")),
                museumB, List.of(
                        new OrgMemberView(null, "Maria@Museum.gr", "Maria K.", "CURATOR", "ACTIVE", T1, T2))));
        when(userRepository.findAll()).thenReturn(List.of(
                user("s-1", "maria@museum.gr", "Maria K.", T2),
                user("s-2", "kostas@mobics.gr", "Kostas", T1),
                user("s-3", null, null, T1)));

        List<UserView> users = query.execute();

        assertThat(users).containsExactly(
                new UserView(null, null, null, null, List.of(), "ACTIVE", T1),
                new UserView(null, null, "eleni@museum.gr", null,
                        List.of(new UserView.Membership(museumA, "Museum A", "CURATOR", "INVITED", "inv-1")), "INVITED",
                        null),
                new UserView(null, "Kostas", "kostas@mobics.gr", null, List.of(), "ACTIVE", T1),
                new UserView("u-1", "Maria", "maria@museum.gr", null, List.of(
                        new UserView.Membership(museumA, "Museum A", "MANAGER", "ACTIVE", null),
                        new UserView.Membership(museumB, "Museum B", "CURATOR", "ACTIVE", null)), "ACTIVE", T2));
    }

    @Test
    void notAPlatformAdmin_isRefused_beforeAskingCatalogue() {
        doThrow(new PlatformAdminRequiredException("no")).when(guard).requirePlatformAdmin(
                "Only a platform admin can list every user");

        assertThatThrownBy(query::execute).isInstanceOf(PlatformAdminRequiredException.class);

        verifyNoInteractions(catalogueClient, collector, userRepository);
    }

    private static User user(String subject, String email, String name, Instant lastSeenAt) {
        User user = new User();
        user.setSubject(subject);
        user.setEmail(email);
        user.setDisplayName(name);
        user.setLastSeenAt(lastSeenAt);
        return user;
    }
}
