package com.museotek.box.application.scanobject;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ScanObjectSupportTest {

    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ScanObjectSupport support = new ScanObjectSupport(scanObjectRepository);

    private ScanObject existing(Long id) {
        ScanObject card = new ScanObject();
        card.setKind(CardKind.COLOURED_CARD);
        card.setId(id);
        return card;
    }

    @Test
    void ensureRfidTagAvailable_nullTag_isNoOp() {
        support.ensureRfidTagAvailable(null, null);

        verifyNoInteractions(scanObjectRepository);
    }

    @Test
    void ensureRfidTagAvailable_unusedTag_doesNothing() {
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.empty());

        support.ensureRfidTagAvailable("TAG-1", null);
    }

    @Test
    void ensureRfidTagAvailable_takenBySelf_doesNotThrow() {
        ScanObject self = existing(1L);
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.of(self));

        support.ensureRfidTagAvailable("TAG-1", 1L);
    }

    @Test
    void ensureRfidTagAvailable_takenByAnother_throws() {
        ScanObject other = existing(2L);
        when(scanObjectRepository.findByRfidTag("TAG-1")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> support.ensureRfidTagAvailable("TAG-1", 1L))
                .isInstanceOf(DuplicateRfidTagException.class);
    }

}
