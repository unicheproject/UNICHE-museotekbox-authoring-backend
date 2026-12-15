package com.museotek.box.application.organisation;

import com.museotek.box.application.project.ToolProjects;
import com.museotek.box.domain.user.User;
import com.museotek.box.infrastructure.catalogue.CatalogueCalls;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueManagerDto;
import com.museotek.box.infrastructure.catalogue.CatalogueMeAuthorizationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import com.museotek.box.infrastructure.repository.OrgCount;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Adds {@link OrganisationView.Details} to the organisations the caller can manage. Per organisation two Catalogue
 * calls (managers, projects), all at the same time ({@link CatalogueCalls}); the Box and piece counts are one grouped
 * query each, and the managers' names one more.
 */
@Service
public class OrganisationViews {

    private final CatalogueClient catalogueClient;
    private final CatalogueCalls catalogueCalls;
    private final BoxRepository boxRepository;
    private final ScanObjectRepository scanObjectRepository;
    private final UserRepository userRepository;
    private final String toolSlug;

    public OrganisationViews(CatalogueClient catalogueClient, CatalogueCalls catalogueCalls,
                             BoxRepository boxRepository, ScanObjectRepository scanObjectRepository,
                             UserRepository userRepository, @Value("${uniche.tool.slug}") String toolSlug) {
        this.catalogueClient = catalogueClient;
        this.catalogueCalls = catalogueCalls;
        this.boxRepository = boxRepository;
        this.scanObjectRepository = scanObjectRepository;
        this.userRepository = userRepository;
        this.toolSlug = toolSlug;
    }

    public OrganisationView of(CatalogueOrganisationDto organisation) {
        return of(List.of(organisation)).get(0);
    }

    public List<OrganisationView> of(List<CatalogueOrganisationDto> organisations) {
        CatalogueMeAuthorizationDto me = catalogueClient.getMeAuthorization();
        Set<String> managed = new HashSet<>(me.managedOrganisations());
        List<UUID> detailed = organisations.stream()
                .filter(org -> me.platformAdmin() || managed.contains(org.id()))
                .map(org -> UUID.fromString(org.id()))
                .toList();

        Map<UUID, OrganisationView.Details> details = details(detailed);
        return organisations.stream()
                .map(org -> new OrganisationView(org, details.get(UUID.fromString(org.id()))))
                .toList();
    }

    private Map<UUID, OrganisationView.Details> details(List<UUID> orgIds) {
        Map<UUID, OrganisationView.Details> details = new HashMap<>();
        if (orgIds.isEmpty()) {
            return details;
        }
        List<Supplier<List<CatalogueManagerDto>>> managerCalls = new ArrayList<>();
        List<Supplier<List<CatalogueProjectDto>>> projectCalls = new ArrayList<>();
        for (UUID orgId : orgIds) {
            managerCalls.add(() -> catalogueClient.listOrgManagers(orgId));
            projectCalls.add(() -> catalogueClient.listProjectsForOrg(orgId));
        }
        List<List<CatalogueManagerDto>> managersPerOrg = catalogueCalls.all(managerCalls);
        List<List<CatalogueProjectDto>> projectsPerOrg = catalogueCalls.all(projectCalls);

        Map<UUID, Long> boxes = toMap(boxRepository.countByOrg(orgIds));
        Map<UUID, Long> pieces = toMap(scanObjectRepository.countPiecesByOrg(orgIds));
        Map<String, String> loginNames = loginNames(managersPerOrg);

        for (int i = 0; i < orgIds.size(); i++) {
            List<OrganisationView.Manager> managers = new ArrayList<>();
            for (CatalogueManagerDto manager : managersPerOrg.get(i)) {
                String name = manager.displayName();
                if ((name == null || name.isBlank()) && manager.email() != null) {
                    name = loginNames.get(OrgMembersCollector.key(manager.email()));
                }
                managers.add(new OrganisationView.Manager(manager.userId(), name, manager.email()));
            }
            int experiences = (int) projectsPerOrg.get(i).stream()
                    .filter(project -> ToolProjects.isOurs(project, toolSlug))
                    .count();
            UUID orgId = orgIds.get(i);
            details.put(orgId, new OrganisationView.Details(List.copyOf(managers), experiences,
                    boxes.getOrDefault(orgId, 0L), pieces.getOrDefault(orgId, 0L)));
        }
        return details;
    }

    // The name from the last Museotek Box login of each manager Catalogue has no name for, by email key.
    private Map<String, String> loginNames(List<List<CatalogueManagerDto>> managersPerOrg) {
        Set<String> emails = new HashSet<>();
        for (List<CatalogueManagerDto> managers : managersPerOrg) {
            for (CatalogueManagerDto manager : managers) {
                if ((manager.displayName() == null || manager.displayName().isBlank()) && manager.email() != null) {
                    emails.add(OrgMembersCollector.key(manager.email()));
                }
            }
        }
        Map<String, String> names = new HashMap<>();
        if (emails.isEmpty()) {
            return names;
        }
        Map<String, User> latest = new HashMap<>();
        for (User user : userRepository.findByLowerCaseEmailIn(emails)) {
            String key = OrgMembersCollector.key(user.getEmail());
            User existing = latest.get(key);
            if (existing == null || OrgMembersCollector.seenLater(user, existing)) {
                latest.put(key, user);
            }
        }
        latest.forEach((key, user) -> names.put(key, user.getDisplayName()));
        return names;
    }

    private static Map<UUID, Long> toMap(List<OrgCount> counts) {
        Map<UUID, Long> map = new HashMap<>();
        for (OrgCount count : counts) {
            map.put(count.getOrgId(), count.getTotal());
        }
        return map;
    }
}
