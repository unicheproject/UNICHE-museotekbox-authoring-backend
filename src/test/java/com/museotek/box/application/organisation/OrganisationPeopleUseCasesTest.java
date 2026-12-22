package com.museotek.box.application.organisation;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.application.orgaccess.OrgManagerRequiredException;
import com.museotek.box.application.projectaccess.ProjectAccessGuard;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrganisationPeopleUseCasesTest {

    private final OrgAccessGuard orgGuard = mock(OrgAccessGuard.class);
    private final ProjectAccessGuard projectGuard = mock(ProjectAccessGuard.class);
    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final OrganisationPeopleUseCases people =
            new OrganisationPeopleUseCases(orgGuard, projectGuard, catalogueClient);

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void organisationCalls_checkTheManagerFirst_thenGoToCatalogue() {
        people.inviteToOrganisation(orgId, " maria@museum.gr ", "MEMBER");
        people.changeRole(orgId, userId, "MANAGER");
        people.remove(orgId, userId);

        var order = inOrder(orgGuard, catalogueClient);
        order.verify(orgGuard).requireManager(orgId);
        order.verify(catalogueClient).inviteToOrganisation(orgId, "maria@museum.gr", "MEMBER");
        order.verify(orgGuard).requireManager(orgId);
        order.verify(catalogueClient).changeOrgMemberRole(orgId, userId, "MANAGER");
        order.verify(orgGuard).requireManager(orgId);
        order.verify(catalogueClient).removeOrgMember(orgId, userId);
    }

    @Test
    void notAManager_changesNothing() {
        when(orgGuard.requireManager(orgId)).thenThrow(new OrgManagerRequiredException("no"));

        assertThatThrownBy(() -> people.inviteToOrganisation(orgId, "maria@museum.gr", "MANAGER"))
                .isInstanceOf(OrgManagerRequiredException.class);
        assertThatThrownBy(() -> people.remove(orgId, userId)).isInstanceOf(OrgManagerRequiredException.class);
        verifyNoInteractions(catalogueClient);
    }

    @Test
    void curatorInvitation_checksTheProject_andCancellingGoesStraightToCatalogue() {
        UUID projectId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();

        people.inviteCurator(projectId, "eleni@museum.gr ");
        people.cancelInvitation(invitationId);

        var order = inOrder(projectGuard, catalogueClient);
        order.verify(projectGuard).requireAccess(projectId);
        order.verify(catalogueClient).inviteCurator(projectId, "eleni@museum.gr");
        verify(catalogueClient).revokeInvitation(invitationId);
        verifyNoInteractions(orgGuard);
    }
}
