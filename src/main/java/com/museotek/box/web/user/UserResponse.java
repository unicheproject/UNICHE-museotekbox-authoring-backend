package com.museotek.box.web.user;

import com.museotek.box.application.user.UserView;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserResponse(
        String name,
        String email,
        Boolean platformAdmin,
        List<OrganisationRole> organisations,
        String status,
        Instant lastSignInAt
) {
    public record OrganisationRole(UUID orgId, String orgName, String role, String status) {
    }

    public static UserResponse from(UserView view) {
        List<OrganisationRole> organisations = view.organisations().stream()
                .map(m -> new OrganisationRole(m.orgId(), m.orgName(), m.role(), m.status()))
                .toList();
        return new UserResponse(view.name(), view.email(), view.platformAdmin(), organisations, view.status(),
                view.lastSignInAt());
    }
}
