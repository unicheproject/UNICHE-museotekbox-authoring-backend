package com.museotek.box.application.organisation;

import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;

import java.util.List;

/**
 * An organisation as the CMS lists it: Catalogue's fields, plus {@code details} for an organisation the caller can
 * manage (a platform admin can manage all of them). Null otherwise: Catalogue lets only managers and platform admins
 * list an organisation's managers.
 */
public record OrganisationView(CatalogueOrganisationDto organisation, Details details) {

    /**
     * <ul>
     *   <li>{@code managers}: Catalogue's user id, name and email; the name is Catalogue's, else the one from the manager's last Museotek
     *       Box login.</li>
     *   <li>{@code experiences}: its Museotek Box projects (other tools' are left out).</li>
     *   <li>{@code boxes}: its Boxes.</li>
     *   <li>{@code pieces}: its physical cards and objects, meaning every scan object except drafts.</li>
     * </ul>
     */
    public record Details(List<Manager> managers, int experiences, long boxes, long pieces) {
    }

    public record Manager(String userId, String name, String email) {
    }
}
