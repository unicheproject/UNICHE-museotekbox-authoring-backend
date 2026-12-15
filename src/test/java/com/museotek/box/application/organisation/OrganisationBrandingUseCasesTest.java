package com.museotek.box.application.organisation;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.application.orgaccess.OrgManagerRequiredException;
import com.museotek.box.domain.media.InvalidMediaUploadException;
import com.museotek.box.domain.media.MediaTooLargeException;
import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrganisationBrandingUseCasesTest {

    private final OrgAccessGuard guard = mock(OrgAccessGuard.class);
    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final OrganisationManagersUseCases managers = new OrganisationManagersUseCases(guard, catalogueClient);
    private final OrganisationImageUseCases images = new OrganisationImageUseCases(guard, catalogueClient);

    private final UUID orgId = UUID.randomUUID();

    @Test
    void managers_areCheckedFirst_thenChangedInCatalogue() {
        UUID userId = UUID.randomUUID();

        managers.add(orgId, " maria@museum.gr ");
        managers.remove(orgId, userId);

        var order = inOrder(guard, catalogueClient);
        order.verify(guard).requireManager(orgId);
        order.verify(catalogueClient).addOrgManager(orgId, "maria@museum.gr");
        order.verify(guard).requireManager(orgId);
        order.verify(catalogueClient).removeOrgManager(orgId, userId);
    }

    @Test
    void notAManager_changesNothing() {
        when(guard.requireManager(orgId)).thenThrow(new OrgManagerRequiredException("no"));

        assertThatThrownBy(() -> managers.add(orgId, "maria@museum.gr")).isInstanceOf(OrgManagerRequiredException.class);
        assertThatThrownBy(() -> images.remove(orgId)).isInstanceOf(OrgManagerRequiredException.class);
        verifyNoInteractions(catalogueClient);
    }

    @Test
    void aLogo_ofAnAllowedTypeAndSize_goesToCatalogue_withTheTypeInLowerCase() {
        images.set(orgId, new byte[]{1, 2, 3}, "logo.png", "Image/PNG");

        verify(guard).requireManager(orgId);
        verify(catalogueClient).setOrganisationImage(orgId, new byte[]{1, 2, 3}, "logo.png", "image/png");
    }

    @Test
    void aWrongLogo_isRefused_beforeAnyCall() {
        assertThatThrownBy(() -> images.set(orgId, new byte[0], "logo.png", "image/png"))
                .isInstanceOf(InvalidMediaUploadException.class);
        assertThatThrownBy(() -> images.set(orgId, new byte[]{1}, "logo.gif", "image/gif"))
                .isInstanceOf(InvalidMediaUploadException.class).hasMessageContaining("PNG, JPEG or WebP");
        assertThatThrownBy(() -> images.set(orgId, new byte[(int) OrganisationImageUseCases.MAX_BYTES + 1], "big.png",
                "image/png")).isInstanceOf(MediaTooLargeException.class);

        verifyNoInteractions(guard);
        verify(catalogueClient, never()).setOrganisationImage(any(), any(), any(), any());
    }
}
