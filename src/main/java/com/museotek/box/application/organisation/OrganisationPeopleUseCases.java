package com.museotek.box.application.organisation;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.application.projectaccess.ProjectAccessGuard;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationSummaryDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrgMemberDto;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Inviting people, changing their role in an organisation, removing them, and cancelling invitations. All of it lives
 * in Catalogue, which checks every call. The organisation calls are checked here first too (managers and platform
 * admins), for a clear 403. Inviting a curator is open to whoever Catalogue allows (managers, admins, and a member who
 * created the project), so only the project is checked here: it must be a Museotek Box project the caller can reach.
 * Cancelling needs no check here: Catalogue knows whose invitation it is.
 */
@Service
public class OrganisationPeopleUseCases {

    private final OrgAccessGuard orgAccessGuard;
    private final ProjectAccessGuard projectAccessGuard;
    private final CatalogueClient catalogueClient;

    public OrganisationPeopleUseCases(OrgAccessGuard orgAccessGuard, ProjectAccessGuard projectAccessGuard,
                                      CatalogueClient catalogueClient) {
        this.orgAccessGuard = orgAccessGuard;
        this.projectAccessGuard = projectAccessGuard;
        this.catalogueClient = catalogueClient;
    }

    /** role is MANAGER or MEMBER. Works for someone who has never signed in. */
    public CatalogueInvitationDto inviteToOrganisation(UUID orgId, String email, String role) {
        orgAccessGuard.requireManager(orgId);
        return catalogueClient.inviteToOrganisation(orgId, email.trim(), role);
    }

    public CatalogueInvitationDto inviteCurator(UUID projectId, String email) {
        projectAccessGuard.requireAccess(projectId);
        return catalogueClient.inviteCurator(projectId, email.trim());
    }

    /** role is MANAGER or MEMBER. userId is Catalogue's, as the members list gives it. */
    public CatalogueOrgMemberDto changeRole(UUID orgId, UUID userId, String role) {
        orgAccessGuard.requireManager(orgId);
        return catalogueClient.changeOrgMemberRole(orgId, userId, role);
    }

    public void remove(UUID orgId, UUID userId) {
        orgAccessGuard.requireManager(orgId);
        catalogueClient.removeOrgMember(orgId, userId);
    }

    public CatalogueInvitationSummaryDto cancelInvitation(UUID invitationId) {
        return catalogueClient.revokeInvitation(invitationId);
    }
}
