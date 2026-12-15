package com.museotek.box.application.organisation;

import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueCalls;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationSummaryDto;
import com.museotek.box.infrastructure.catalogue.CatalogueManagerDto;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Everyone associated with an org. Catalogue has no single endpoint for this, so it is put together from:
 * the org's managers (GET .../managers), plus the invitations on the org's Museotek Box projects (GET
 * /projects/{id}/invitations, one call per project; other tools' projects, such as iGuide's, are left out). The
 * Catalogue calls run at the same time ({@link CatalogueCalls}). Names and last seen come from our {@code users}
 * table, matched by email in any letter case.
 * <p>
 * One row per email, the strongest one: a manager over an accepted invitation over a pending one. Revoked and
 * expired invitations, and pending ones past their expiry date, are left out.
 */
@Service
public class ListOrgMembersQuery {

    private static final String MANAGER = "MANAGER";
    private static final String ACCEPTED = "ACCEPTED";
    private static final String PENDING = "PENDING";

    private final CatalogueClient catalogueClient;
    private final CatalogueCalls catalogueCalls;
    private final UserRepository userRepository;
    private final Clock clock;
    private final String toolSlug;

    public ListOrgMembersQuery(CatalogueClient catalogueClient, CatalogueCalls catalogueCalls,
                               UserRepository userRepository, Clock clock,
                               @Value("${uniche.tool.slug}") String toolSlug) {
        this.catalogueClient = catalogueClient;
        this.catalogueCalls = catalogueCalls;
        this.userRepository = userRepository;
        this.clock = clock;
        this.toolSlug = toolSlug;
    }

    public List<OrgMemberView> execute(UUID orgId) {
        List<CatalogueProjectDto> projects = catalogueClient.listProjectsForOrg(orgId).stream()
                .filter(this::isOurs)
                .toList();

        // One invitations call per project, at the same time: this is where the time went.
        List<Supplier<List<CatalogueInvitationSummaryDto>>> calls = new ArrayList<>();
        for (CatalogueProjectDto project : projects) {
            UUID projectId = UUID.fromString(project.id());
            calls.add(() -> catalogueClient.listInvitationsForProject(projectId));
        }
        List<List<CatalogueInvitationSummaryDto>> invitationsPerProject = catalogueCalls.all(calls);

        Map<String, Row> byEmail = new LinkedHashMap<>();
        for (CatalogueManagerDto manager : catalogueClient.listOrgManagers(orgId)) {
            keepStrongest(byEmail, new Row(manager.userId(), manager.email(), manager.displayName(), MANAGER,
                    OrgMemberView.ACTIVE, manager.grantedAt(), 3));
        }
        Instant now = clock.instant();
        for (List<CatalogueInvitationSummaryDto> invitations : invitationsPerProject) {
            for (CatalogueInvitationSummaryDto invitation : invitations) {
                if (ACCEPTED.equals(invitation.status())) {
                    keepStrongest(byEmail, new Row(null, invitation.email(), null, invitation.role(),
                            OrgMemberView.ACTIVE, invitation.createdAt(), 2));
                } else if (PENDING.equals(invitation.status()) && !isPast(invitation.expiresAt(), now)) {
                    keepStrongest(byEmail, new Row(null, invitation.email(), null, invitation.role(),
                            OrgMemberView.INVITED, invitation.createdAt(), 1));
                }
            }
        }

        Map<String, User> users = usersByEmail(byEmail.keySet());
        List<OrgMemberView> members = new ArrayList<>();
        for (Row row : byEmail.values()) {
            User user = users.get(key(row.email()));
            String name = row.displayName();
            Instant lastSeenAt = null;
            if (user != null) {
                if (name == null || name.isBlank()) {
                    name = user.getDisplayName();
                }
                lastSeenAt = user.getLastSeenAt();
            }
            members.add(new OrgMemberView(row.userId(), row.email(), name, row.role(), row.status(), row.since(),
                    lastSeenAt));
        }
        return members;
    }

    private boolean isOurs(CatalogueProjectDto project) {
        return project.tool() != null && toolSlug.equals(project.tool().slug());
    }

    private static boolean isPast(Instant expiresAt, Instant now) {
        return expiresAt != null && expiresAt.isBefore(now);
    }

    // rank: 3 manager, 2 accepted invitation, 1 pending invitation. On a tie the earlier one stays.
    private record Row(String userId, String email, String displayName, String role, String status, Instant since,
                       int rank) {
    }

    private static void keepStrongest(Map<String, Row> byEmail, Row row) {
        if (row.email() == null) {
            return;
        }
        String key = key(row.email());
        Row existing = byEmail.get(key);
        if (existing == null || row.rank() > existing.rank()) {
            byEmail.put(key, row);
        }
    }

    // If two logins share an email, the one seen last.
    private Map<String, User> usersByEmail(Set<String> emails) {
        Map<String, User> byEmail = new HashMap<>();
        if (emails.isEmpty()) {
            return byEmail;
        }
        for (User user : userRepository.findByLowerCaseEmailIn(emails)) {
            String key = key(user.getEmail());
            User existing = byEmail.get(key);
            if (existing == null || seenLater(user, existing)) {
                byEmail.put(key, user);
            }
        }
        return byEmail;
    }

    private static boolean seenLater(User user, User other) {
        if (user.getLastSeenAt() == null) {
            return false;
        }
        return other.getLastSeenAt() == null || user.getLastSeenAt().isAfter(other.getLastSeenAt());
    }

    private static String key(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
