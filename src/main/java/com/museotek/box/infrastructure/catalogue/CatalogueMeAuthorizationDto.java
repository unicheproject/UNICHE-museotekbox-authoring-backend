package com.museotek.box.infrastructure.catalogue;

import java.util.List;

/**
 * Catalogue's {@code GET /me/authorization}.
 * <ul>
 *   <li>{@code managedOrganisations}: organisations the caller manages (sees every project of).</li>
 *   <li>{@code projectMemberships}: projects the caller is a curator of.</li>
 *   <li>{@code memberOrganisations}: organisations the caller is a member of (may create projects there).</li>
 *   <li>{@code createdProjects}: projects the caller created and still has creator rights on.</li>
 * </ul>
 * The last two came with Catalogue's member role; an older Catalogue leaves them out, read as empty.
 */
public record CatalogueMeAuthorizationDto(
        String subject,
        boolean platformAdmin,
        List<String> managedOrganisations,
        List<ProjectMembershipView> projectMemberships,
        List<String> memberOrganisations,
        List<CreatedProjectView> createdProjects,
        String etag,
        long ttlSeconds
) {
    public record ProjectMembershipView(String projectId, String orgId, String role) {}

    public record CreatedProjectView(String projectId, String orgId) {}

    public CatalogueMeAuthorizationDto {
        if (memberOrganisations == null) {
            memberOrganisations = List.of();
        }
        if (createdProjects == null) {
            createdProjects = List.of();
        }
    }

    /** Without the member-role fields, which are then empty. */
    public CatalogueMeAuthorizationDto(String subject, boolean platformAdmin, List<String> managedOrganisations,
                                       List<ProjectMembershipView> projectMemberships, String etag, long ttlSeconds) {
        this(subject, platformAdmin, managedOrganisations, projectMemberships, List.of(), List.of(), etag, ttlSeconds);
    }
}
