package com.museotek.box.application.scanobject;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scanobject.ScanObjectNotFoundException;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DeleteScanObjectUseCaseTest {

    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    // A mock admin guard lets everything through (a platform admin); notAPlatformAdmin() makes it refuse.
    private final PlatformAdminGuard platformAdminGuard = mock(PlatformAdminGuard.class);
    private final RealCardGuard realCardGuard = new RealCardGuard(platformAdminGuard);
    private final DeleteScanObjectUseCase useCase = new DeleteScanObjectUseCase(orgAccessGuard, realCardGuard, scanObjectRepository, events);

    @Test
    void success_deletesScanObject() {
        UUID orgId = UUID.randomUUID();
        ScanObject card = new ScanObject();
        card.setKind(CardKind.COLOURED_CARD);
        card.setId(1L);
        when(scanObjectRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(card));

        useCase.execute(orgId, 1L);
        verify(events).publishEvent(new CardsChangedEvent(orgId));

        verify(orgAccessGuard).requireAccess(orgId);
        verify(scanObjectRepository).delete(card);
    }

    @Test
    void aManagerOrCurator_mayDeleteADraft_butNotARealCard() {
        notAPlatformAdmin();
        UUID orgId = UUID.randomUUID();
        ScanObject draft = new ScanObject();
        draft.setKind(CardKind.DRAFT);
        draft.setId(1L);
        ScanObject real = new ScanObject();
        real.setKind(CardKind.ACTION_ROLE);
        real.setId(2L);
        when(scanObjectRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(draft));
        when(scanObjectRepository.findByIdAndOrgId(2L, orgId)).thenReturn(Optional.of(real));

        useCase.execute(orgId, 1L);
        assertThatThrownBy(() -> useCase.execute(orgId, 2L)).isInstanceOf(PlatformAdminRequiredException.class);

        verify(scanObjectRepository).delete(draft);
        verify(scanObjectRepository, never()).delete(real);
    }

    @Test
    void notFound_throwsWithoutDeleting() {
        UUID orgId = UUID.randomUUID();
        when(scanObjectRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(orgId, 1L)).isInstanceOf(ScanObjectNotFoundException.class);

        verify(scanObjectRepository, never()).delete(any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void orgAccessDenied_neverTouchesRepository() {
        UUID orgId = UUID.randomUUID();
        when(orgAccessGuard.requireAccess(orgId)).thenThrow(new CatalogueForbiddenException("not a member"));

        assertThatThrownBy(() -> useCase.execute(orgId, 1L)).isInstanceOf(CatalogueForbiddenException.class);

        verifyNoInteractions(scanObjectRepository);
    }

    private void notAPlatformAdmin() {
        doThrow(new PlatformAdminRequiredException("no")).when(platformAdminGuard).requirePlatformAdmin(anyString());
    }
}
