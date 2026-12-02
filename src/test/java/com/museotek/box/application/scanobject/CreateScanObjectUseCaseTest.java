package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scanobject.ScanObjectType;
import com.museotek.box.domain.scanobject.ScanObjectTypeNotFoundException;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.repository.ScanObjectTypeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CreateScanObjectUseCaseTest {

    private final UUID orgId = UUID.randomUUID();
    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ScanObjectTypeRepository scanObjectTypeRepository = mock(ScanObjectTypeRepository.class);
    private final ScanObjectSupport scanObjectSupport = new ScanObjectSupport(scanObjectRepository, scanObjectTypeRepository);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CreateScanObjectUseCase useCase = new CreateScanObjectUseCase(orgAccessGuard, scanObjectSupport, scanObjectRepository, events);

    @Test
    void savesTheObject_withTheCheckedType_andTellsTheBoxes() {
        ScanObjectType cardType = new ScanObjectType();
        cardType.setId(5L);
        when(scanObjectTypeRepository.findByIdAndOrgId(5L, orgId)).thenReturn(Optional.of(cardType));
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.empty());
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, "COLOURED_CARD", "red", "TAG-1", 5L);

        verify(orgAccessGuard).requireAccess(orgId);
        assertThat(result.getOrgId()).isEqualTo(orgId);
        assertThat(result.getKind()).isEqualTo(CardKind.COLOURED_CARD);
        assertThat(result.getType()).isEqualTo("RED");
        assertThat(result.getRfidTag()).isEqualTo("TAG-1");
        assertThat(result.getScanObjectType()).isEqualTo(cardType);
        verify(events).publishEvent(new CardsChangedEvent(orgId));
    }

    @Test
    void aDraft_hasNoType() {
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, "DRAFT", null, null, null);

        assertThat(result.getKind()).isEqualTo(CardKind.DRAFT);
        assertThat(result.getType()).isNull();
        assertThat(result.getScanObjectType()).isNull();
    }

    @Test
    void aTypeThatDoesNotFitTheKind_savesNothing() {
        assertThatThrownBy(() -> useCase.execute(orgId, "PRINTED_IMAGE", "RED", null, null))
                .isInstanceOf(InvalidScanObjectException.class);

        verify(scanObjectRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void duplicateRfidTag_savesNothing() {
        ScanObject other = new ScanObject();
        other.setId(2L);
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> useCase.execute(orgId, "COLOURED_CARD", "RED", "TAG-1", null))
                .isInstanceOf(DuplicateRfidTagException.class);

        verify(scanObjectRepository, never()).save(any());
    }

    @Test
    void unknownCardType_savesNothing() {
        when(scanObjectTypeRepository.findByIdAndOrgId(5L, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(orgId, "COLOURED_CARD", "RED", null, 5L))
                .isInstanceOf(ScanObjectTypeNotFoundException.class);

        verify(scanObjectRepository, never()).save(any());
    }

    @Test
    void orgAccessDenied_neverTouchesRepository() {
        when(orgAccessGuard.requireAccess(orgId)).thenThrow(new CatalogueForbiddenException("not a member"));

        assertThatThrownBy(() -> useCase.execute(orgId, "COLOURED_CARD", "RED", "TAG-1", null))
                .isInstanceOf(CatalogueForbiddenException.class);

        verifyNoInteractions(scanObjectRepository);
    }
}
