package com.museotek.box.application.organisation;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Lists organisations through Catalogue, which applies the visibility rule: a platform admin sees every live
 * organisation, anyone else only the ones they can reach.
 */
@Service
public class ListOrganisationsQuery {

    private final CatalogueClient catalogueClient;

    public ListOrganisationsQuery(CatalogueClient catalogueClient) {
        this.catalogueClient = catalogueClient;
    }

    public List<CatalogueOrganisationDto> execute() {
        return catalogueClient.listOrganisations();
    }
}
