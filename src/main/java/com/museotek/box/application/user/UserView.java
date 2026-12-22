package com.museotek.box.application.user;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One person on the platform, as far as Museotek Box can see: everyone who logged in to Museotek Box, plus everyone
 * who is a manager or was invited to a Museotek Box project of any organisation.
 * <ul>
 *   <li>{@code name}: from Catalogue for a manager or member, else from the person's last Museotek Box login; null if
 *       neither.</li>
 *   <li>{@code platformAdmin}: always null. Catalogue only tells a caller about themselves, and has no list of
 *       admins.</li>
 *   <li>{@code organisations}: each org the person belongs to or is invited to, with the role and status from
 *       {@code GET /organisations/{id}/members}.</li>
 *   <li>{@code status}: ACTIVE if the person logged in to Museotek Box or is an active member somewhere, else INVITED
 *       (only pending invitations). Not an account status: Catalogue has none.</li>
 *   <li>{@code lastSignInAt}: the last request the person made to Museotek Box, not to the platform; null if
 *       never.</li>
 * </ul>
 */
public record UserView(
        String name,
        String email,
        Boolean platformAdmin,
        List<Membership> organisations,
        String status,
        Instant lastSignInAt
) {
    public record Membership(UUID orgId, String orgName, String role, String status) {
    }
}
