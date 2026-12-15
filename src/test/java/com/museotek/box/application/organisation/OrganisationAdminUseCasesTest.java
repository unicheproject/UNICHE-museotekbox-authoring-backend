package com.museotek.box.application.organisation;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.organisation.OrganisationHasBoxesException;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueOrganisationDto;
import com.museotek.box.infrastructure.repository.BoxRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrganisationAdminUseCasesTest {

    private final PlatformAdminGuard guard = mock(PlatformAdminGuard.class);
    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final BoxRepository boxRepository = mock(BoxRepository.class);
    private final OrganisationAdminUseCases useCases = new OrganisationAdminUseCases(guard, catalogueClient, boxRepository);

    private final UUID orgId = UUID.randomUUID();
    private final CatalogueOrganisationDto benaki =
            new CatalogueOrganisationDto(orgId.toString(), "Benaki", "benaki", "ACTIVE", false, null);

    @Test
    void createAndRename_trimAndGoToCatalogue() {
        when(catalogueClient.createOrganisation("Benaki", "benaki")).thenReturn(benaki);
        when(catalogueClient.renameOrganisation(orgId, "Benaki Museum")).thenReturn(benaki);

        assertThat(useCases.create("  Benaki ", " benaki ")).isSameAs(benaki);
        assertThat(useCases.rename(orgId, " Benaki Museum ")).isSameAs(benaki);
    }

    @Test
    void deletingAnOrganisationWithBoxes_isRefused_beforeAskingCatalogue() {
        when(boxRepository.findByOrgId(orgId)).thenReturn(List.of(new Box()));

        assertThatThrownBy(() -> useCases.delete(orgId)).isInstanceOf(OrganisationHasBoxesException.class);

        verify(catalogueClient, never()).deleteOrganisation(orgId);
    }

    @Test
    void deletingAnOrganisationWithoutBoxes_deletesItInCatalogue() {
        useCases.delete(orgId);

        verify(catalogueClient).deleteOrganisation(orgId);
    }

    @Test
    void notAPlatformAdmin_canDoNoneOfIt() {
        doThrow(new PlatformAdminRequiredException("no")).when(guard).requirePlatformAdmin(anyString());

        assertThatThrownBy(() -> useCases.create("Benaki", "benaki")).isInstanceOf(PlatformAdminRequiredException.class);
        assertThatThrownBy(() -> useCases.rename(orgId, "B")).isInstanceOf(PlatformAdminRequiredException.class);
        assertThatThrownBy(() -> useCases.delete(orgId)).isInstanceOf(PlatformAdminRequiredException.class);
        assertThatThrownBy(() -> useCases.restore(orgId)).isInstanceOf(PlatformAdminRequiredException.class);
        assertThatThrownBy(useCases::listDeleted).isInstanceOf(PlatformAdminRequiredException.class);
        verifyNoInteractions(catalogueClient, boxRepository);
    }
}
