package com.museotek.box.application.project;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.catalogue.CatalogueProjectDto;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListDeletedProjectsForOrgQueryTest {

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final ListDeletedProjectsForOrgQuery query = new ListDeletedProjectsForOrgQuery(catalogueClient, "museotekbox");

    @Test
    void execute_listsOnlyMuseotekBoxProjects() {
        UUID orgId = UUID.randomUUID();
        CatalogueProjectDto ours = deleted(orgId, "museotekbox");
        CatalogueProjectDto iguide = deleted(orgId, "iguide");
        when(catalogueClient.listDeletedProjectsForOrg(orgId)).thenReturn(List.of(ours, iguide));

        assertThat(query.execute(orgId)).containsExactly(ours);
    }

    private static CatalogueProjectDto deleted(UUID orgId, String tool) {
        return new CatalogueProjectDto(UUID.randomUUID().toString(), orgId.toString(), "Wing", "wing", "DELETED",
                new CatalogueProjectDto.CatalogueToolDto(tool), Instant.now(), Instant.now());
    }

    @Test
    void catalogueForbidden_propagates() {
        UUID orgId = UUID.randomUUID();
        when(catalogueClient.listDeletedProjectsForOrg(orgId)).thenThrow(new CatalogueForbiddenException("not authorised"));

        assertThatThrownBy(() -> query.execute(orgId)).isInstanceOf(CatalogueForbiddenException.class);
    }
}
