package com.museotek.box.application.authorization;

import com.museotek.box.infrastructure.catalogue.CatalogueClient;
import com.museotek.box.infrastructure.catalogue.CatalogueMeAuthorizationDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlatformAdminGuardTest {

    private final CatalogueClient catalogueClient = mock(CatalogueClient.class);
    private final PlatformAdminGuard guard = new PlatformAdminGuard(catalogueClient);

    @Test
    void aPlatformAdmin_passes() {
        when(catalogueClient.getMeAuthorization()).thenReturn(me(true, List.of()));

        assertThatCode(guard::requirePlatformAdmin).doesNotThrowAnyException();
    }

    @Test
    void aManagerOfAnOrg_isRefused() {
        when(catalogueClient.getMeAuthorization()).thenReturn(me(false, List.of(UUID.randomUUID().toString())));

        assertThatThrownBy(guard::requirePlatformAdmin).isInstanceOf(PlatformAdminRequiredException.class);
    }

    private static CatalogueMeAuthorizationDto me(boolean platformAdmin, List<String> managed) {
        return new CatalogueMeAuthorizationDto("subject", platformAdmin, managed, List.of(), "etag", 60);
    }
}
