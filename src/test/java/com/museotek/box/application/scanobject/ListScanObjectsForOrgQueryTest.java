package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListScanObjectsForOrgQueryTest {

    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ScanObjectCollectionRepository collectionRepository = mock(ScanObjectCollectionRepository.class);
    private final ListScanObjectsForOrgQuery query =
            new ListScanObjectsForOrgQuery(orgAccessGuard, scanObjectRepository, collectionRepository);

    private final UUID orgId = UUID.randomUUID();

    @Test
    void success_returnsScanObjectsForOrg() {
        ScanObject card = new ScanObject();
        card.setKind(CardKind.COLOURED_CARD);
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(card));

        var result = query.execute(orgId, null);

        assertThat(result).containsExactly(card);
        verifyNoInteractions(collectionRepository);
    }

    @Test
    void withACollection_returnsOnlyItsCards() {
        ScanObject card = new ScanObject();
        card.setKind(CardKind.COLOURED_CARD);
        when(collectionRepository.existsByIdAndOrgId(7L, orgId)).thenReturn(true);
        when(scanObjectRepository.findByOrgIdAndCollectionId(orgId, 7L)).thenReturn(List.of(card));

        assertThat(query.execute(orgId, 7L)).containsExactly(card);
        verify(scanObjectRepository, never()).findByOrgId(any());
    }

    @Test
    void anUnknownOrAnotherOrgsCollection_is404() {
        when(collectionRepository.existsByIdAndOrgId(7L, orgId)).thenReturn(false);

        assertThatThrownBy(() -> query.execute(orgId, 7L)).isInstanceOf(CollectionNotFoundException.class);
        verifyNoInteractions(scanObjectRepository);
    }

    @Test
    void orgAccessDenied_neverTouchesRepository() {
        when(orgAccessGuard.requireAccess(orgId)).thenThrow(new CatalogueForbiddenException("not a member"));

        assertThatThrownBy(() -> query.execute(orgId, null)).isInstanceOf(CatalogueForbiddenException.class);

        verifyNoInteractions(scanObjectRepository, collectionRepository);
    }
}
