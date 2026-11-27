package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNameTakenException;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.InvalidCollectionException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Create, rename, set cards and delete, with the repositories mocked and the real CollectionRules.
class CollectionUseCasesTest {

    private static final Instant CREATED = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final ScanObjectCollectionRepository collectionRepository = mock(ScanObjectCollectionRepository.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final CollectionRules rules = new CollectionRules(scanObjectRepository);

    private final CreateCollectionUseCase create = new CreateCollectionUseCase(orgAccessGuard, collectionRepository, rules, CLOCK);
    private final RenameCollectionUseCase rename = new RenameCollectionUseCase(orgAccessGuard, collectionRepository, rules, CLOCK);
    private final SetCollectionCardsUseCase setCards = new SetCollectionCardsUseCase(orgAccessGuard, collectionRepository, rules, CLOCK);
    private final DeleteCollectionUseCase delete = new DeleteCollectionUseCase(orgAccessGuard, collectionRepository);

    private final UUID orgId = UUID.randomUUID();
    private final Long collectionId = 7L;

    {
        when(collectionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void create_savesTheTrimmedNameAndTheCards() {
        when(scanObjectRepository.findIdsByOrgIdAndIdIn(eq(orgId), any())).thenReturn(List.of(1L, 2L));

        ScanObjectCollection created = create.execute(orgId, " Colours ", List.of(1L, 2L));

        assertThat(created.getOrgId()).isEqualTo(orgId);
        assertThat(created.getName()).isEqualTo("Colours");
        assertThat(created.getScanObjectIds()).containsExactly(1L, 2L);
        assertThat(created.getCreatedAt()).isEqualTo(NOW);
        assertThat(created.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void create_withoutCards_isAnEmptyCollection() {
        ScanObjectCollection created = create.execute(orgId, "Colours", null);

        assertThat(created.getScanObjectIds()).isEmpty();
    }

    @Test
    void create_aTakenName_is409() {
        when(collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, "Colours")).thenReturn(true);

        assertThatThrownBy(() -> create.execute(orgId, "Colours", null)).isInstanceOf(CollectionNameTakenException.class);
        verify(collectionRepository, never()).save(any());
    }

    @Test
    void create_anotherOrgsCard_isRefused() {
        when(scanObjectRepository.findIdsByOrgIdAndIdIn(eq(orgId), any())).thenReturn(List.of());

        assertThatThrownBy(() -> create.execute(orgId, "Colours", List.of(5L))).isInstanceOf(InvalidCollectionException.class);
        verify(collectionRepository, never()).save(any());
    }

    @Test
    void create_withoutOrgAccess_touchesNothing() {
        when(orgAccessGuard.requireAccess(orgId)).thenThrow(new CatalogueForbiddenException("not a member"));

        assertThatThrownBy(() -> create.execute(orgId, "Colours", List.of(1L))).isInstanceOf(CatalogueForbiddenException.class);
        verifyNoInteractions(collectionRepository, scanObjectRepository);
    }

    @Test
    void rename_changesTheNameAndUpdatedAt() {
        stored(Set.of());

        ScanObjectCollection renamed = rename.execute(orgId, collectionId, "Summer");

        assertThat(renamed.getName()).isEqualTo("Summer");
        assertThat(renamed.getCreatedAt()).isEqualTo(CREATED);
        assertThat(renamed.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void rename_toAnotherCollectionsName_is409() {
        stored(Set.of());
        when(collectionRepository.existsByOrgIdAndNameIgnoreCaseAndIdNot(orgId, "Summer", collectionId)).thenReturn(true);

        assertThatThrownBy(() -> rename.execute(orgId, collectionId, "Summer")).isInstanceOf(CollectionNameTakenException.class);
        verify(collectionRepository, never()).save(any());
    }

    @Test
    void rename_anUnknownCollection_is404() {
        when(collectionRepository.findByIdAndOrgId(collectionId, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rename.execute(orgId, collectionId, "Summer")).isInstanceOf(CollectionNotFoundException.class);
    }

    @Test
    void setCards_replacesTheWholeList() {
        ScanObjectCollection collection = stored(Set.of(1L, 2L));
        when(scanObjectRepository.findIdsByOrgIdAndIdIn(eq(orgId), any())).thenReturn(List.of(2L, 3L));

        ScanObjectCollection updated = setCards.execute(orgId, collectionId, List.of(3L, 2L));

        assertThat(updated.getScanObjectIds()).containsExactly(3L, 2L);
        assertThat(updated.getUpdatedAt()).isEqualTo(NOW);
        verify(collectionRepository).save(collection);
    }

    @Test
    void setCards_anEmptyList_emptiesIt() {
        stored(Set.of(1L, 2L));

        assertThat(setCards.execute(orgId, collectionId, List.of()).getScanObjectIds()).isEmpty();
    }

    @Test
    void setCards_anotherOrgsCard_leavesTheCollectionAsItWas() {
        ScanObjectCollection collection = stored(Set.of(1L));
        when(scanObjectRepository.findIdsByOrgIdAndIdIn(eq(orgId), any())).thenReturn(List.of());

        assertThatThrownBy(() -> setCards.execute(orgId, collectionId, List.of(9L))).isInstanceOf(InvalidCollectionException.class);
        assertThat(collection.getScanObjectIds()).containsExactly(1L);
        verify(collectionRepository, never()).save(any());
    }

    @Test
    void delete_deletesTheCollection() {
        ScanObjectCollection collection = stored(Set.of(1L));

        delete.execute(orgId, collectionId);

        verify(collectionRepository).delete(collection);
    }

    @Test
    void delete_anUnknownCollection_is404() {
        when(collectionRepository.findByIdAndOrgId(collectionId, orgId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> delete.execute(orgId, collectionId)).isInstanceOf(CollectionNotFoundException.class);
        verify(collectionRepository, never()).delete(any());
    }

    private ScanObjectCollection stored(Set<Long> cardIds) {
        ScanObjectCollection collection = new ScanObjectCollection();
        collection.setId(collectionId);
        collection.setOrgId(orgId);
        collection.setName("Colours");
        collection.setScanObjectIds(new LinkedHashSet<>(cardIds));
        collection.setCreatedAt(CREATED);
        collection.setUpdatedAt(CREATED);
        when(collectionRepository.findByIdAndOrgId(collectionId, orgId)).thenReturn(Optional.of(collection));
        return collection;
    }
}
