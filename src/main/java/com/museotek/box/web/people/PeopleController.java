package com.museotek.box.web.people;

import com.museotek.box.application.organisation.OrganisationPeopleUseCases;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Inviting people, changing roles, removing people and cancelling invitations, all forwarded to Catalogue. */
@RestController
@RequestMapping("/api/v1")
public class PeopleController {

    private final OrganisationPeopleUseCases people;

    public PeopleController(OrganisationPeopleUseCases people) {
        this.people = people;
    }

    /** Managers and platform admins. role MANAGER or MEMBER; the person needn't have signed in yet. 201. */
    @PostMapping("/organisations/{orgId}/invitations")
    public ResponseEntity<InvitationResponse> inviteToOrganisation(@PathVariable UUID orgId,
                                                                   @Valid @RequestBody InviteToOrganisationRequest request) {
        InvitationResponse invitation = InvitationResponse.from(
                people.inviteToOrganisation(orgId, request.email(), request.role()));
        return ResponseEntity.status(HttpStatus.CREATED).body(invitation);
    }

    /** Managers, platform admins, and a member who created the project. 201. */
    @PostMapping("/projects/{projectId}/invitations")
    public ResponseEntity<InvitationResponse> inviteCurator(@PathVariable UUID projectId,
                                                            @Valid @RequestBody InviteCuratorRequest request) {
        InvitationResponse invitation = InvitationResponse.from(people.inviteCurator(projectId, request.email()));
        return ResponseEntity.status(HttpStatus.CREATED).body(invitation);
    }

    /** Managers and platform admins. role MANAGER or MEMBER. 409 for the last manager. */
    @PutMapping("/organisations/{orgId}/members/{userId}")
    public OrgRoleResponse changeRole(@PathVariable UUID orgId, @PathVariable UUID userId,
                                      @Valid @RequestBody ChangeRoleRequest request) {
        return OrgRoleResponse.from(people.changeRole(orgId, userId, request.role()));
    }

    /** Managers and platform admins. A manager or member; 409 for the last manager. 204. */
    @DeleteMapping("/organisations/{orgId}/members/{userId}")
    public ResponseEntity<Void> remove(@PathVariable UUID orgId, @PathVariable UUID userId) {
        people.remove(orgId, userId);
        return ResponseEntity.noContent().build();
    }

    /** Whoever may invite to that organisation or project. 409 if it isn't pending any more. */
    @PostMapping("/invitations/{invitationId}/revoke")
    public InvitationSummaryResponse cancelInvitation(@PathVariable UUID invitationId) {
        return InvitationSummaryResponse.from(people.cancelInvitation(invitationId));
    }
}
