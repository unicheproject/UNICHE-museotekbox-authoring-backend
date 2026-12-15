package com.museotek.box.application.organisation;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.catalogue.CatalogueUnavailableException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListOrganisationsQueryTest {

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final ListOrganisationsQuery query = new ListOrganisationsQuery(catalogueClient);

    @Test
    void execute_returnsWhatCatalogueClientReturns() {
        List<CatalogueOrganisationDto> organisations = List.of(
                new CatalogueOrganisationDto(UUID.randomUUID().toString(), "Benaki Museum", "benaki", "ACTIVE", false, null),
                new CatalogueOrganisationDto(UUID.randomUUID().toString(), "Museum of Antiquities", "moa", "ACTIVE", false, null));
        when(catalogueClient.listOrganisations()).thenReturn(organisations);

        assertThat(query.execute()).isSameAs(organisations);
    }

    @Test
    void catalogueUnavailable_propagates() {
        when(catalogueClient.listOrganisations()).thenThrow(new CatalogueUnavailableException("down"));

        assertThatThrownBy(query::execute).isInstanceOf(CatalogueUnavailableException.class);
    }
}
