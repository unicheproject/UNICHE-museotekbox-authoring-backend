package com.museotek.box.application.organisation;

import java.time.Instant;

/**
 * A user associated with an organisation, put together from Catalogue (the org's managers, plus the invitations on
 * the org's Museotek Box projects) and our own {@code users} table (name and last seen).
 * <ul>
 *   <li>{@code userId}: Catalogue's id, only for a manager or member; an invitation carries only an email.</li>
 *   <li>{@code displayName}: Catalogue's for a manager or member, else the name from the person's last Museotek Box
 *       login; null for someone who never logged in.</li>
 *   <li>{@code role}: MANAGER or MEMBER of the organisation, or CURATOR of one of its projects; for an invitation, the
 *       role it would give.</li>
 *   <li>{@code status}: ACTIVE (a manager, member, or curator) or INVITED (a pending invitation, not expired).</li>
 *   <li>{@code since}: when the manager or member role was granted, or when the invitation was sent.</li>
 *   <li>{@code invitationId}: for INVITED, the pending invitation's id, which cancelling it takes; null otherwise.</li>
 *   <li>{@code lastSeenAt}: the last request the person made to Museotek Box, not to the platform as a whole; null if
 *       never.</li>
 * </ul>
 */
public record OrgMemberView(
        String userId,
        String email,
        String displayName,
        String role,
        String status,
        Instant since,
        Instant lastSeenAt,
        String invitationId
) {
    /** Not an invitation. */
    public OrgMemberView(String userId, String email, String displayName, String role, String status, Instant since,
                         Instant lastSeenAt) {
        this(userId, email, displayName, role, status, since, lastSeenAt, null);
    }

    public static final String ACTIVE = "ACTIVE";
    public static final String INVITED = "INVITED";
    public static final String MANAGER = "MANAGER";
}
