package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Collections (changeset 0040) against real Postgres + Liquibase: the cascades, the name index and the card queries.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ScanObjectCollectionRepositoryTest {

    @Autowired
    private TestEntityManager em;
    @Autowired
    private ScanObjectCollectionRepository collectionRepository;
    @Autowired
    private ScanObjectRepository scanObjectRepository;

    private final UUID orgId = UUID.randomUUID();
    private final UUID otherOrgId = UUID.randomUUID();

    @Test
    void theCardIdsAreStoredAndTheCardsAreFoundByCollection() {
        ScanObject red = card(orgId, "Red");
        ScanObject blue = card(orgId, "Blue");
        card(orgId, "Green");
        ScanObjectCollection colours = collection(orgId, "Colours", red, blue);
        em.clear();

        assertThat(collectionRepository.findByIdAndOrgId(colours.getId(), orgId).orElseThrow().getScanObjectIds())
                .containsExactlyInAnyOrder(red.getId(), blue.getId());
        assertThat(scanObjectRepository.findByOrgIdAndCollectionId(orgId, colours.getId()))
                .extracting(ScanObject::getType).containsExactlyInAnyOrder("Red", "Blue");
        assertThat(scanObjectRepository.findByOrgIdAndCollectionId(otherOrgId, colours.getId())).isEmpty();
    }

    @Test
    void aCardCanBeInSeveralCollections() {
        ScanObject red = card(orgId, "Red");
        ScanObjectCollection colours = collection(orgId, "Colours", red);
        ScanObjectCollection summer = collection(orgId, "Summer", red);
        em.clear();

        assertThat(scanObjectRepository.findByOrgIdAndCollectionId(orgId, colours.getId())).hasSize(1);
        assertThat(scanObjectRepository.findByOrgIdAndCollectionId(orgId, summer.getId())).hasSize(1);
    }

    @Test
    void deletingACard_takesItOutOfEveryCollection() {
        ScanObject red = card(orgId, "Red");
        ScanObject blue = card(orgId, "Blue");
        ScanObjectCollection colours = collection(orgId, "Colours", red, blue);
        em.clear();

        scanObjectRepository.deleteById(red.getId());
        em.flush();
        em.clear();

        assertThat(collectionRepository.findByIdAndOrgId(colours.getId(), orgId).orElseThrow().getScanObjectIds())
                .containsExactly(blue.getId());
    }

    @Test
    void deletingACollection_keepsItsCards() {
        ScanObject red = card(orgId, "Red");
        ScanObjectCollection colours = collection(orgId, "Colours", red);
        em.clear();

        collectionRepository.deleteById(colours.getId());
        em.flush();
        em.clear();

        assertThat(collectionRepository.findById(colours.getId())).isEmpty();
        assertThat(scanObjectRepository.findById(red.getId())).isPresent();
    }

    @Test
    void namesAreUniquePerOrg_ignoringCase() {
        collection(orgId, "Colours");
        collection(otherOrgId, "Colours");

        assertThat(collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, "COLOURS")).isTrue();
        assertThat(collectionRepository.existsByOrgIdAndNameIgnoreCase(UUID.randomUUID(), "Colours")).isFalse();
        // IDENTITY ids: the insert runs on persist.
        assertThatThrownBy(() -> collection(orgId, "colours"))
                .hasMessageContaining("uk_collections_org_name");
    }

    @Test
    void theListIsByName_andOnlyTheOrgsOwn() {
        collection(orgId, "Summer");
        collection(orgId, "Animals");
        collection(otherOrgId, "Theirs");
        em.clear();

        assertThat(collectionRepository.findByOrgIdOrderByNameAsc(orgId))
                .extracting(ScanObjectCollection::getName).containsExactly("Animals", "Summer");
    }

    @Test
    void findIdsByOrgIdAndIdIn_keepsOnlyTheOrgsOwnCards() {
        ScanObject own = card(orgId, "Red");
        ScanObject theirs = card(otherOrgId, "Blue");

        List<Long> found = scanObjectRepository.findIdsByOrgIdAndIdIn(orgId, Set.of(own.getId(), theirs.getId(), -1L));

        assertThat(found).containsExactly(own.getId());
    }

    private ScanObject card(UUID org, String type) {
        ScanObject card = new ScanObject();
        card.setKind(CardKind.COLOURED_CARD);
        card.setOrgId(org);
        card.setType(type);
        return em.persistAndFlush(card);
    }

    private ScanObjectCollection collection(UUID org, String name, ScanObject... cards) {
        ScanObjectCollection collection = new ScanObjectCollection();
        collection.setOrgId(org);
        collection.setName(name);
        Set<Long> ids = new LinkedHashSet<>();
        for (ScanObject card : cards) {
            ids.add(card.getId());
        }
        collection.setScanObjectIds(ids);
        collection.setCreatedAt(Instant.now());
        collection.setUpdatedAt(Instant.now());
        return em.persistAndFlush(collection);
    }
}
