package com.museotek.box.application.user;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.organisation.OrgMemberView;
import com.museotek.box.application.organisation.OrgMembersCollector;
import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Every person Museotek Box knows of, with their organisations (see {@link UserView} for each field). Platform admins
 * only: it shows people from every organisation. No table of its own: our {@code users} table (everyone who logged
 * in) joined by email with the members of every organisation ({@link OrgMembersCollector}). Sorted by name, then
 * email.
 */
@Service
public class ListUsersQuery {

    private final PlatformAdminGuard platformAdminGuard;
    private final CatalogueClient catalogueClient;
    private final OrgMembersCollector collector;
    private final UserRepository userRepository;

    public ListUsersQuery(PlatformAdminGuard platformAdminGuard, CatalogueClient catalogueClient,
                          OrgMembersCollector collector, UserRepository userRepository) {
        this.platformAdminGuard = platformAdminGuard;
        this.catalogueClient = catalogueClient;
        this.collector = collector;
        this.userRepository = userRepository;
    }

    public List<UserView> execute() {
        platformAdminGuard.requirePlatformAdmin("Only a platform admin can list every user");

        // A platform admin gets every live organisation.
        List<CatalogueOrganisationDto> organisations = catalogueClient.listOrganisations();
        List<UUID> orgIds = organisations.stream().map(org -> UUID.fromString(org.id())).toList();
        Map<UUID, List<OrgMemberView>> membersPerOrg = collector.forOrgs(orgIds);

        Map<String, Person> people = new LinkedHashMap<>();
        for (User user : userRepository.findAll()) {
            // A login without an email can't be matched to any membership: it gets a key of its own.
            String key = user.getEmail() == null || user.getEmail().isBlank()
                    ? "subject:" + user.getSubject()
                    : OrgMembersCollector.key(user.getEmail());
            Person person = people.computeIfAbsent(key, k -> new Person());
            if (person.user == null || OrgMembersCollector.seenLater(user, person.user)) {
                person.user = user;
            }
        }
        for (CatalogueOrganisationDto org : organisations) {
            UUID orgId = UUID.fromString(org.id());
            for (OrgMemberView member : membersPerOrg.getOrDefault(orgId, List.of())) {
                Person person = people.computeIfAbsent(OrgMembersCollector.key(member.email()), k -> new Person());
                person.memberships.add(new UserView.Membership(orgId, org.name(), member.role(), member.status(),
                        member.invitationId()));
                if (person.userId == null) {
                    person.userId = member.userId();
                }
                if (person.email == null) {
                    person.email = member.email();
                }
                if (person.memberName == null && member.displayName() != null && !member.displayName().isBlank()) {
                    person.memberName = member.displayName();
                }
            }
        }

        List<UserView> users = new ArrayList<>();
        for (Person person : people.values()) {
            users.add(person.toView());
        }
        users.sort(Comparator.comparing(ListUsersQuery::sortKey));
        return users;
    }

    private static String sortKey(UserView user) {
        String name = user.name() == null ? "" : user.name();
        String email = user.email() == null ? "" : user.email();
        return (name.isBlank() ? email : name).toLowerCase(Locale.ROOT) + "\u0000" + email.toLowerCase(Locale.ROOT);
    }

    // Everything known about one email, gathered before it becomes a UserView.
    private static final class Person {
        private User user;
        private String userId;
        private String email;
        private String memberName;
        private final List<UserView.Membership> memberships = new ArrayList<>();

        UserView toView() {
            String name = memberName;
            String shownEmail = email;
            Instant lastSignInAt = null;
            if (user != null) {
                if (name == null && user.getDisplayName() != null && !user.getDisplayName().isBlank()) {
                    name = user.getDisplayName();
                }
                if (shownEmail == null) {
                    shownEmail = user.getEmail();
                }
                lastSignInAt = user.getLastSeenAt();
            }
            boolean active = user != null
                    || memberships.stream().anyMatch(m -> OrgMemberView.ACTIVE.equals(m.status()));
            return new UserView(userId, name, shownEmail, null, List.copyOf(memberships),
                    active ? OrgMemberView.ACTIVE : OrgMemberView.INVITED, lastSignInAt);
        }
    }
}
