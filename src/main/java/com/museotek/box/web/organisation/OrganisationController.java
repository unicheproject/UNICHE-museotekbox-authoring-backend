package com.museotek.box.web.organisation;

import com.museotek.box.application.organisation.GetOrganisationQuery;
import com.museotek.box.application.organisation.ListOrgMembersQuery;
import com.museotek.box.application.organisation.ListOrganisationsQuery;
import com.museotek.box.application.organisation.OrganisationAdminUseCases;
import com.museotek.box.application.organisation.OrganisationView;
import com.museotek.box.application.organisation.OrganisationViews;
import com.museotek.box.application.project.CreateProjectUseCase;
import com.museotek.box.application.project.ListDeletedProjectsForOrgQuery;
import com.museotek.box.application.project.ListProjectsForOrgQuery;
import com.museotek.box.infrastructure.catalogue.CatalogueCreateProjectRequest;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import com.museotek.box.web.project.CreateProjectRequest;
import com.museotek.box.web.project.ProjectResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organisations")
public class OrganisationController {

    private final ListOrganisationsQuery listOrganisationsQuery;
    private final GetOrganisationQuery getOrganisationQuery;
    private final ListProjectsForOrgQuery listProjectsForOrgQuery;
    private final ListDeletedProjectsForOrgQuery listDeletedProjectsForOrgQuery;
    private final CreateProjectUseCase createProjectUseCase;
    private final ListOrgMembersQuery listOrgMembersQuery;
    private final OrganisationViews organisationViews;
    private final OrganisationAdminUseCases organisationAdminUseCases;
    private final String toolSlug;

    public OrganisationController(
            ListOrganisationsQuery listOrganisationsQuery,
            GetOrganisationQuery getOrganisationQuery,
            ListProjectsForOrgQuery listProjectsForOrgQuery,
            ListDeletedProjectsForOrgQuery listDeletedProjectsForOrgQuery,
            CreateProjectUseCase createProjectUseCase,
            ListOrgMembersQuery listOrgMembersQuery,
            OrganisationViews organisationViews,
            OrganisationAdminUseCases organisationAdminUseCases,
            @Value("${uniche.tool.slug}") String toolSlug
    ) {
        this.listOrganisationsQuery = listOrganisationsQuery;
        this.getOrganisationQuery = getOrganisationQuery;
        this.listProjectsForOrgQuery = listProjectsForOrgQuery;
        this.listDeletedProjectsForOrgQuery = listDeletedProjectsForOrgQuery;
        this.createProjectUseCase = createProjectUseCase;
        this.listOrgMembersQuery = listOrgMembersQuery;
        this.organisationViews = organisationViews;
        this.organisationAdminUseCases = organisationAdminUseCases;
        this.toolSlug = toolSlug;
    }

    /**
     * Platform admins get every organisation; anyone else only the organisations they can reach. Managers and counts
     * only for the ones the caller can manage.
     */
    @GetMapping
    public List<OrganisationResponse> listOrganisations() {
        return organisationViews.of(listOrganisationsQuery.execute()).stream().map(OrganisationResponse::from).toList();
    }

    /** Platform admins only. The creator does not become its manager. 201. */
    @PostMapping
    public ResponseEntity<OrganisationResponse> createOrganisation(@Valid @RequestBody CreateOrganisationRequest request) {
        CatalogueOrganisationDto created = organisationAdminUseCases.create(request.name(), request.slug());
        return ResponseEntity.status(HttpStatus.CREATED).body(OrganisationResponse.from(organisationViews.of(created)));
    }

    /** Platform admins only. Deleted organisations, for restoring; no managers or counts. */
    @GetMapping("/deleted")
    public List<OrganisationResponse> listDeletedOrganisations() {
        return organisationAdminUseCases.listDeleted().stream()
                .map(org -> OrganisationResponse.from(new OrganisationView(org, null)))
                .toList();
    }

    /** Platform admins only. Only the name changes: the slug is fixed. */
    @PatchMapping("/{orgId}")
    public OrganisationResponse renameOrganisation(@PathVariable UUID orgId,
                                                   @Valid @RequestBody RenameOrganisationRequest request) {
        CatalogueOrganisationDto renamed = organisationAdminUseCases.rename(orgId, request.name());
        return OrganisationResponse.from(organisationViews.of(renamed));
    }

    /**
     * Platform admins only. A soft delete. 409 ORGANISATION_HAS_BOXES while it has Boxes, 409 CONFLICT while it has
     * live projects. 204.
     */
    @DeleteMapping("/{orgId}")
    public ResponseEntity<Void> deleteOrganisation(@PathVariable UUID orgId) {
        organisationAdminUseCases.delete(orgId);
        return ResponseEntity.noContent().build();
    }

    /** Platform admins only. 409 CONFLICT if it isn't deleted, or a live organisation took its slug. */
    @PostMapping("/{orgId}/restore")
    public OrganisationResponse restoreOrganisation(@PathVariable UUID orgId) {
        CatalogueOrganisationDto restored = organisationAdminUseCases.restore(orgId);
        return OrganisationResponse.from(organisationViews.of(restored));
    }

    @GetMapping("/{orgId}")
    public OrganisationResponse getOrganisation(@PathVariable UUID orgId) {
        CatalogueOrganisationDto organisation = getOrganisationQuery.execute(orgId);
        return OrganisationResponse.from(organisationViews.of(organisation));
    }

    /** Museotek Box projects only, each with whether it was ever published and the Boxes it is assigned to. */
    @GetMapping("/{orgId}/projects")
    public List<OrgProjectResponse> listProjects(@PathVariable UUID orgId) {
        return listProjectsForOrgQuery.execute(orgId).stream()
                .map(OrgProjectResponse::from)
                .toList();
    }

    @GetMapping("/{orgId}/projects/deleted")
    public List<ProjectResponse> listDeletedProjects(@PathVariable UUID orgId) {
        List<CatalogueProjectDto> deletedProjects = listDeletedProjectsForOrgQuery.execute(orgId);
        return deletedProjects.stream()
                .map(ProjectResponse::from)
                .toList();
    }

    @GetMapping("/{orgId}/members")
    public List<OrgMemberResponse> listMembers(@PathVariable UUID orgId) {
        return listOrgMembersQuery.execute(orgId).stream()
                .map(OrgMemberResponse::from)
                .toList();
    }

    @PostMapping("/{orgId}/projects")
    public ResponseEntity<ProjectResponse> createProject(@PathVariable UUID orgId, @Valid @RequestBody CreateProjectRequest request) {
        var created = createProjectUseCase.execute(
                orgId,
                new CatalogueCreateProjectRequest(request.name(), request.slug(), toolSlug)
        );
        ProjectResponse response = ProjectResponse.from(created);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
