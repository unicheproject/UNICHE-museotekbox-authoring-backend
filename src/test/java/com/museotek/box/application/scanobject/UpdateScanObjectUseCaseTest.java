package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scanobject.ScanObjectNotFoundException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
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
import static org.mockito.Mockito.when;

class UpdateScanObjectUseCaseTest {

    private final UUID orgId = UUID.randomUUID();
    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ScanObjectSupport scanObjectSupport = new ScanObjectSupport(scanObjectRepository);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final UpdateScanObjectUseCase useCase = new UpdateScanObjectUseCase(orgAccessGuard, scanObjectSupport, scanObjectRepository, events);

    @Test
    void replacesEveryField_andTheKindMayChange() {
        ScanObject draft = stored(CardKind.DRAFT, null, "TAG-1");
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, 1L, "PRINTED_IMAGE", "https://example.org/lion.png", "TAG-2");

        assertThat(result).isSameAs(draft);
        assertThat(result.getKind()).isEqualTo(CardKind.PRINTED_IMAGE);
        assertThat(result.getType()).isEqualTo("https://example.org/lion.png");
        assertThat(result.getRfidTag()).isEqualTo("TAG-2");
        verify(events).publishEvent(new CardsChangedEvent(orgId));
    }

    @Test
    void aBlankRfidTag_removesTheTag() {
        ScanObject card = stored(CardKind.COLOURED_CARD, "RED", "TAG-1");
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, 1L, "COLOURED_CARD", "RED", "");

        assertThat(result).isSameAs(card);
        assertThat(result.getRfidTag()).isNull();
    }

    @Test
    void keepingItsOwnRfidTag_isFine() {
        ScanObject card = stored(CardKind.COLOURED_CARD, "RED", "TAG-1");
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.of(card));
        when(scanObjectRepository.save(any(ScanObject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScanObject result = useCase.execute(orgId, 1L, "COLOURED_CARD", "GREEN", "TAG-1");

        assertThat(result.getType()).isEqualTo("GREEN");
    }

    @Test
    void aTypeThatDoesNotFitTheKind_changesNothing() {
        ScanObject card = stored(CardKind.COLOURED_CARD, "RED", null);

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, "COLOURED_CARD", "PURPLE", null))
                .isInstanceOf(InvalidScanObjectException.class);

        assertThat(card.getType()).isEqualTo("RED");
        verify(scanObjectRepository, never()).save(any());
    }

    @Test
    void anotherObjectsRfidTag_isRejected() {
        stored(CardKind.COLOURED_CARD, "RED", null);
        ScanObject other = new ScanObject();
        other.setId(2L);
        when(scanObjectRepository.findByRfidTag("TAG-2")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, "COLOURED_CARD", "RED", "TAG-2"))
                .isInstanceOf(DuplicateRfidTagException.class);

        verify(scanObjectRepository, never()).save(any());
    }

    @Test
    void notTheOrganisationsObject_is404() {
        when(scanObjectRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(orgId, 1L, "COLOURED_CARD", "RED", null))
                .isInstanceOf(ScanObjectNotFoundException.class);
    }

    private ScanObject stored(CardKind kind, String type, String rfidTag) {
        ScanObject scanObject = new ScanObject();
        scanObject.setId(1L);
        scanObject.setOrgId(orgId);
        scanObject.setKind(kind);
        scanObject.setType(type);
        scanObject.setRfidTag(rfidTag);
        when(scanObjectRepository.findByIdAndOrgId(1L, orgId)).thenReturn(Optional.of(scanObject));
        return scanObject;
    }
}
