package com.museotek.box.application.organisation;

import com.museotek.box.application.project.ToolProjects;
import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueCalls;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueInvitationSummaryDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrgMemberDto;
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
 * together from:
 * <ul>
 *   <li>each org's managers and members (GET /organisations/{id}/members);</li>
 *   <li>each org's pending invitations as manager or member (GET /organisations/{id}/invitations);</li>
 *   <li>the invitations on each org's Museotek Box projects, which is where curators come from
 *       (GET /projects/{id}/invitations, one call per project; other tools' projects, such as iGuide's, are left
 *       out). Catalogue has no list of a project's curators, so an accepted invitation stands for one.</li>
 * </ul>
 * The Catalogue calls run in three rounds, each at the same time ({@link CatalogueCalls}): every org's projects,
 * every org's members, then every invitation list. Names and last seen come from our {@code users} table, matched by
 * email in any letter case.
 * <p>
 * Per org, one row per email, the strongest one: manager, then member, then curator (an accepted project
 * invitation), then a pending invitation to the org, then a pending invitation to a project. Revoked and expired
 * invitations, and pending ones past their expiry date, are left out.
 */
@Service
public class OrgMembersCollector {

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
        List<Supplier<List<CatalogueOrgMemberDto>>> memberCalls = new ArrayList<>();
        for (UUID orgId : orgIds) {
            projectCalls.add(() -> catalogueClient.listProjectsForOrg(orgId));
            memberCalls.add(() -> catalogueClient.listOrgMembers(orgId));
        }
        List<List<CatalogueProjectDto>> projectsPerOrg = catalogueCalls.all(projectCalls);
        List<List<CatalogueOrgMemberDto>> directoryPerOrg = catalogueCalls.all(memberCalls);

        // One invitations call per org, and one per Museotek Box project of any of the orgs, all in one round: this
        // is where the time went. invitationOrg[i] says whose call i is for.
        List<Supplier<List<CatalogueInvitationSummaryDto>>> invitationCalls = new ArrayList<>();
        List<UUID> invitationOrg = new ArrayList<>();
        for (UUID orgId : orgIds) {
            invitationCalls.add(() -> catalogueClient.listInvitationsForOrganisation(orgId));
            invitationOrg.add(orgId);
        }
        for (int i = 0; i < orgIds.size(); i++) {
            for (CatalogueProjectDto project : projectsPerOrg.get(i)) {
                if (ToolProjects.isOurs(project, toolSlug)) {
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
            for (CatalogueOrgMemberDto member : directoryPerOrg.get(i)) {
                int rank = OrgMemberView.MANAGER.equals(member.role()) ? 5 : 4;
                keepStrongest(byEmail, new Row(member.userId(), member.email(), member.displayName(), member.role(),
                        OrgMemberView.ACTIVE, member.since(), null, rank));
            }
        }
        Instant now = clock.instant();
        for (int i = 0; i < invitationsPerProject.size(); i++) {
            Map<String, Row> byEmail = rowsPerOrg.get(invitationOrg.get(i));
            for (CatalogueInvitationSummaryDto invitation : invitationsPerProject.get(i)) {
                boolean toProject = invitation.projectId() != null;
                if (ACCEPTED.equals(invitation.status())) {
                    // An accepted org invitation is already in the members list; a project one is how we see a curator.
                    if (toProject) {
                        keepStrongest(byEmail, new Row(null, invitation.email(), null, invitation.role(),
                                OrgMemberView.ACTIVE, invitation.createdAt(), null, 3));
                    }
                } else if (PENDING.equals(invitation.status()) && !isPast(invitation.expiresAt(), now)) {
                    keepStrongest(byEmail, new Row(null, invitation.email(), null, invitation.role(),
                            OrgMemberView.INVITED, invitation.createdAt(), invitation.id(), toProject ? 1 : 2));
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
        return new OrgMemberView(row.userId(), row.email(), name, row.role(), row.status(), row.since(), lastSeenAt,
                row.invitationId());
    }

    // rank: 5 manager, 4 member, 3 curator, 2 pending org invitation, 1 pending project invitation. On a tie the
    // earlier one stays.
    private record Row(String userId, String email, String displayName, String role, String status, Instant since,
                       String invitationId,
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
