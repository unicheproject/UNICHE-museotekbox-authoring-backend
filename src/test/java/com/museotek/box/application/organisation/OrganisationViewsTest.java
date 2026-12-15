package com.museotek.box.application.organisation;

import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueCalls;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueManagerDto;
import com.museotek.box.infrastructure.catalogue.CatalogueMeAuthorizationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.OrgCount;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrganisationViewsTest {

    private static final Instant CREATED = Instant.parse("2026-01-10T10:00:00Z");

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final BoxRepository boxRepository = mock(BoxRepository.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final OrganisationViews views = new OrganisationViews(catalogueClient, new CatalogueCalls(), boxRepository,
            scanObjectRepository, userRepository, "museotekbox");

    private final UUID managedId = UUID.randomUUID();
    private final UUID otherId = UUID.randomUUID();
    private final CatalogueOrganisationDto managed = org(managedId, "Museum A");
    private final CatalogueOrganisationDto other = org(otherId, "Museum B");

    @Test
    void aManager_getsDetailsOnlyForTheOrganisationsTheyManage() {
        when(catalogueClient.getMeAuthorization()).thenReturn(me(false, List.of(managedId.toString())));
        when(catalogueClient.listOrgManagers(managedId)).thenReturn(List.of(
                new CatalogueManagerDto("u-1", "maria@museum.gr", "Maria", CREATED),
                new CatalogueManagerDto("u-2", "Nikos@Museum.gr", null, CREATED)));
        when(catalogueClient.listProjectsForOrg(managedId)).thenReturn(List.of(
                project("museotekbox"), project("museotekbox"), project("iguide")));
        when(boxRepository.countByOrg(List.of(managedId))).thenReturn(List.of(count(managedId, 3)));
        when(scanObjectRepository.countPiecesByOrg(List.of(managedId))).thenReturn(List.of(count(managedId, 40)));
        when(userRepository.findByLowerCaseEmailIn(Set.of("nikos@museum.gr"))).thenReturn(List.of(
                user("nikos@museum.gr", "Nikos")));

        List<OrganisationView> result = views.of(List.of(managed, other));

        assertThat(result).containsExactly(
                new OrganisationView(managed, new OrganisationView.Details(List.of(
                        new OrganisationView.Manager("u-1", "Maria", "maria@museum.gr"),
                        new OrganisationView.Manager("u-2", "Nikos", "Nikos@Museum.gr")), 2, 3, 40)),
                new OrganisationView(other, null));
        verify(catalogueClient, never()).listOrgManagers(otherId);
    }

    @Test
    void aPlatformAdmin_getsDetailsForEveryOrganisation_zeroWhenNothingIsCounted() {
        when(catalogueClient.getMeAuthorization()).thenReturn(me(true, List.of()));

        List<OrganisationView> result = views.of(List.of(managed, other));

        assertThat(result).containsExactly(
                new OrganisationView(managed, new OrganisationView.Details(List.of(), 0, 0, 0)),
                new OrganisationView(other, new OrganisationView.Details(List.of(), 0, 0, 0)));
    }

    @Test
    void someoneWhoManagesNothing_causesNoCatalogueOrDatabaseCalls() {
        when(catalogueClient.getMeAuthorization()).thenReturn(me(false, List.of()));

        assertThat(views.of(managed)).isEqualTo(new OrganisationView(managed, null));
        verify(catalogueClient, never()).listOrgManagers(any());
        verifyNoInteractions(boxRepository, scanObjectRepository, userRepository);
    }

    private static CatalogueOrganisationDto org(UUID id, String name) {
        return new CatalogueOrganisationDto(id.toString(), name, name.toLowerCase(), "ACTIVE", false, CREATED);
    }

    private static CatalogueMeAuthorizationDto me(boolean admin, List<String> managed) {
        return new CatalogueMeAuthorizationDto("sub", admin, managed, List.of(), "etag", 60);
    }

    private static CatalogueProjectDto project(String tool) {
        return new CatalogueProjectDto(UUID.randomUUID().toString(), null, "P", "p", "ACTIVE",
                new CatalogueProjectDto.CatalogueToolDto(tool), CREATED, CREATED);
    }

    private static OrgCount count(UUID orgId, long total) {
        return new OrgCount() {
            public UUID getOrgId() {
                return orgId;
            }

            public long getTotal() {
                return total;
            }
        };
    }

    private static User user(String email, String name) {
        User user = new User();
        user.setEmail(email);
        user.setDisplayName(name);
        return user;
    }
}
