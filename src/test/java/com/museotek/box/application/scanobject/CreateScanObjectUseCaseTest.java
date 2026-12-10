package com.museotek.box.application.scanobject;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CreateScanObjectUseCaseTest {

    private final UUID orgId = UUID.randomUUID();
    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ScanObjectSupport scanObjectSupport = new ScanObjectSupport(scanObjectRepository);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    // A mock admin guard lets everything through (a platform admin); notAPlatformAdmin() makes it refuse.
    private final PlatformAdminGuard platformAdminGuard = mock(PlatformAdminGuard.class);
    private final RealCardGuard realCardGuard = new RealCardGuard(platformAdminGuard);
    private final CreateScanObjectUseCase useCase = new CreateScanObjectUseCase(orgAccessGuard, realCardGuard, scanObjectSupport, scanObjectRepository, events);

    @Test
    void savesTheObject_withTheCheckedType_andTellsTheBoxes() {
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.empty());
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, "COLOURED_CARD", "red", "TAG-1");

        verify(orgAccessGuard).requireAccess(orgId);
        assertThat(result.getOrgId()).isEqualTo(orgId);
        assertThat(result.getKind()).isEqualTo(CardKind.COLOURED_CARD);
        assertThat(result.getType()).isEqualTo("RED");
        assertThat(result.getRfidTag()).isEqualTo("TAG-1");
        verify(events).publishEvent(new CardsChangedEvent(orgId));
    }

    @Test
    void aDraft_hasNoType() {
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, "DRAFT", null, null);

        assertThat(result.getKind()).isEqualTo(CardKind.DRAFT);
        assertThat(result.getType()).isNull();
    }

    @Test
    void aBlankRfidTag_isStoredAsNoTag() {
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, "COLOURED_CARD", "RED", "  ");

        assertThat(result.getRfidTag()).isNull();
        verify(scanObjectRepository, never()).findByRfidTag(any());
    }

    @Test
    void theRfidTag_isTrimmed_beforeTheDuplicateCheck() {
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.empty());
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, "COLOURED_CARD", "RED", " TAG-1 ");

        assertThat(result.getRfidTag()).isEqualTo("TAG-1");
        verify(scanObjectRepository).findByRfidTag("TAG-1");
    }

    @Test
    void aManagerOrCurator_mayAddADraft() {
        notAPlatformAdmin();
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(useCase.execute(orgId, "DRAFT", null, null).getKind()).isEqualTo(CardKind.DRAFT);
    }

    @Test
    void aManagerOrCurator_mayNotAddARealCard() {
        notAPlatformAdmin();

        assertThatThrownBy(() -> useCase.execute(orgId, "COLOURED_CARD", "RED", "TAG-1"))
                .isInstanceOf(PlatformAdminRequiredException.class);
        verify(scanObjectRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void aTypeThatDoesNotFitTheKind_savesNothing() {
        assertThatThrownBy(() -> useCase.execute(orgId, "PRINTED_IMAGE", "RED", null))
                .isInstanceOf(InvalidScanObjectException.class);

        verify(scanObjectRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void duplicateRfidTag_savesNothing() {
        ScanObject other = new ScanObject();
        other.setId(2L);
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> useCase.execute(orgId, "COLOURED_CARD", "RED", "TAG-1"))
                .isInstanceOf(DuplicateRfidTagException.class);

        verify(scanObjectRepository, never()).save(any());
    }

    @Test
    void orgAccessDenied_neverTouchesRepository() {
        when(orgAccessGuard.requireAccess(orgId)).thenThrow(new CatalogueForbiddenException("not a member"));

        assertThatThrownBy(() -> useCase.execute(orgId, "COLOURED_CARD", "RED", "TAG-1"))
                .isInstanceOf(CatalogueForbiddenException.class);

        verifyNoInteractions(scanObjectRepository);
    }

    private void notAPlatformAdmin() {
        doThrow(new PlatformAdminRequiredException("no")).when(platformAdminGuard).requirePlatformAdmin(anyString());
    }
}
