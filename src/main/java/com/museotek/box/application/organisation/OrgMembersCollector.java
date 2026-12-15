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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Everyone associated with each of some organisations. Catalogue has no single endpoint for this, so it is put
 * together from: each org's managers (GET .../managers), plus the invitations on each org's Museotek Box projects
 * (GET /projects/{id}/invitations, one call per project; other tools' projects, such as iGuide's, are left out).
 * The Catalogue calls run in three rounds, each at the same time ({@link CatalogueCalls}): every org's projects,
 * every org's managers, then every project's invitations. Names and last seen come from our {@code users} table,
 * matched by email in any letter case.
 * <p>
 * Per org, one row per email, the strongest one: a manager over an accepted invitation over a pending one. Revoked
 * and expired invitations, and pending ones past their expiry date, are left out.
 */
@Service
public class OrgMembersCollector {

    private static final String MANAGER = "MANAGER";
    private static final String ACCEPTED = "ACCEPTED";
    private static final String PENDING = "PENDING";

    private final CatalogueClient catalogueClient;
    private final CatalogueCalls catalogueCalls;
    private final UserRepository userRepository;
    private final Clock clock;
    private final String toolSlug;

    public OrgMembersCollector(CatalogueClient catalogueClient, CatalogueCalls catalogueCalls,
                               UserRepository userRepository, Clock clock,
                               @Value("${uniche.tool.slug}") String toolSlug) {
        this.catalogueClient = catalogueClient;
        this.catalogueCalls = catalogueCalls;
        this.userRepository = userRepository;
        this.clock = clock;
        this.toolSlug = toolSlug;
    }

    /** The members of each org, in the order of {@code orgIds}. */
    public Map<UUID, List<OrgMemberView>> forOrgs(List<UUID> orgIds) {
        List<Supplier<List<CatalogueProjectDto>>> projectCalls = new ArrayList<>();
        List<Supplier<List<CatalogueManagerDto>>> managerCalls = new ArrayList<>();
        for (UUID orgId : orgIds) {
            projectCalls.add(() -> catalogueClient.listProjectsForOrg(orgId));
            managerCalls.add(() -> catalogueClient.listOrgManagers(orgId));
        }
        List<List<CatalogueProjectDto>> projectsPerOrg = catalogueCalls.all(projectCalls);
        List<List<CatalogueManagerDto>> managersPerOrg = catalogueCalls.all(managerCalls);

        // One invitations call per Museotek Box project of any of the orgs, all in one round: this is where the time
        // went. invitationOrg[i] says whose project call i is for.
        List<Supplier<List<CatalogueInvitationSummaryDto>>> invitationCalls = new ArrayList<>();
        List<UUID> invitationOrg = new ArrayList<>();
        for (int i = 0; i < orgIds.size(); i++) {
            for (CatalogueProjectDto project : projectsPerOrg.get(i)) {
                if (isOurs(project)) {
                    UUID projectId = UUID.fromString(project.id());
                    invitationCalls.add(() -> catalogueClient.listInvitationsForProject(projectId));
                    invitationOrg.add(orgIds.get(i));
                }
            }
        }
        List<List<CatalogueInvitationSummaryDto>> invitationsPerProject = catalogueCalls.all(invitationCalls);

        Map<UUID, Map<String, Row>> rowsPerOrg = new LinkedHashMap<>();
        for (int i = 0; i < orgIds.size(); i++) {
            Map<String, Row> byEmail = rowsPerOrg.computeIfAbsent(orgIds.get(i), id -> new LinkedHashMap<>());
            for (CatalogueManagerDto manager : managersPerOrg.get(i)) {
                keepStrongest(byEmail, new Row(manager.userId(), manager.email(), manager.displayName(), MANAGER,
                        OrgMemberView.ACTIVE, manager.grantedAt(), 3));
            }
        }
        Instant now = clock.instant();
        for (int i = 0; i < invitationsPerProject.size(); i++) {
            Map<String, Row> byEmail = rowsPerOrg.get(invitationOrg.get(i));
            for (CatalogueInvitationSummaryDto invitation : invitationsPerProject.get(i)) {
                if (ACCEPTED.equals(invitation.status())) {
                    keepStrongest(byEmail, new Row(null, invitation.email(), null, invitation.role(),
                            OrgMemberView.ACTIVE, invitation.createdAt(), 2));
                } else if (PENDING.equals(invitation.status()) && !isPast(invitation.expiresAt(), now)) {
                    keepStrongest(byEmail, new Row(null, invitation.email(), null, invitation.role(),
                            OrgMemberView.INVITED, invitation.createdAt(), 1));
                }
            }
        }

        Set<String> emails = new HashSet<>();
        rowsPerOrg.values().forEach(byEmail -> emails.addAll(byEmail.keySet()));
        Map<String, User> users = usersByEmail(emails);

        Map<UUID, List<OrgMemberView>> membersPerOrg = new LinkedHashMap<>();
        rowsPerOrg.forEach((orgId, byEmail) -> {
            List<OrgMemberView> members = new ArrayList<>();
            for (Row row : byEmail.values()) {
                members.add(toView(row, users.get(key(row.email()))));
            }
            membersPerOrg.put(orgId, members);
        });
        return membersPerOrg;
    }

    /** The same email key the members are matched by: trimmed, lower case. */
    public static String key(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isOurs(CatalogueProjectDto project) {
        return project.tool() != null && toolSlug.equals(project.tool().slug());
    }

    private static boolean isPast(Instant expiresAt, Instant now) {
        return expiresAt != null && expiresAt.isBefore(now);
    }

    private static OrgMemberView toView(Row row, User user) {
        String name = row.displayName();
        Instant lastSeenAt = null;
        if (user != null) {
            if (name == null || name.isBlank()) {
                name = user.getDisplayName();
            }
            lastSeenAt = user.getLastSeenAt();
        }
        return new OrgMemberView(row.userId(), row.email(), name, row.role(), row.status(), row.since(), lastSeenAt);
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

    /** True if {@code user} was seen after {@code other}; a login never seen is never later. */
    public static boolean seenLater(User user, User other) {
        if (user.getLastSeenAt() == null) {
            return false;
        }
        return other.getLastSeenAt() == null || user.getLastSeenAt().isAfter(other.getLastSeenAt());
    }
}
