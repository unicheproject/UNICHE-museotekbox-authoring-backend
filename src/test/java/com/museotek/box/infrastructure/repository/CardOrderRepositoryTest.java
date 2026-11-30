package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Orders (changesets 0043, 0044) against real Postgres + Liquibase: items in order, the lists, the lock query, the collection link.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CardOrderRepositoryTest {

    @Autowired
    private TestEntityManager em;
    @Autowired
    private CardOrderRepository repository;

    private final UUID orgId = UUID.randomUUID();

    @Test
    void anOrderAndItsItems_areStoredAndReadBackInOrder() {
        CardOrder order = order(orgId, CardOrderStatus.PENDING, "2026-11-01T10:00:00Z", "Red", "Green");
        em.clear();

        CardOrder read = repository.findWithItemsById(order.getId()).orElseThrow();

        assertThat(read.getItems()).extracting(item -> item.getDesign().getName()).containsExactly("Red", "Green");
        assertThat(read.getItems().get(0).getDesign().getColour()).isEqualTo(CardColour.RED);
        assertThat(read.totalCards()).isEqualTo(4);
    }

    @Test
    void theOrgsOrders_newestFirst_andTheStatusFilter() {
        CardOrder older = order(orgId, CardOrderStatus.FULFILLED, "2026-11-01T10:00:00Z", "Red");
        CardOrder newer = order(orgId, CardOrderStatus.PENDING, "2026-11-02T10:00:00Z", "Red");
        CardOrder others = order(UUID.randomUUID(), CardOrderStatus.PENDING, "2026-11-03T10:00:00Z", "Red");
        em.clear();

        assertThat(repository.findByOrgIdOrderByCreatedAtDescIdDesc(orgId))
                .extracting(CardOrder::getId).containsExactly(newer.getId(), older.getId());
        assertThat(repository.findByStatusOrderByCreatedAtDescIdDesc(CardOrderStatus.PENDING))
                .extracting(CardOrder::getId).contains(newer.getId(), others.getId()).doesNotContain(older.getId());
    }

    @Test
    void theLockQuery_findsTheOrder() {
        CardOrder order = order(orgId, CardOrderStatus.PENDING, "2026-11-01T10:00:00Z", "Red");
        em.clear();

        assertThat(repository.findByIdForUpdate(order.getId())).isPresent();
    }

    @Test
    void deletingTheOrdersCollection_keepsTheOrder_withoutTheLink() {
        ScanObjectCollection collection = new ScanObjectCollection();
        collection.setOrgId(orgId);
        collection.setName("Order 1");
        collection.setCreatedAt(Instant.now());
        collection.setUpdatedAt(Instant.now());
        em.persistAndFlush(collection);
        CardOrder order = order(orgId, CardOrderStatus.FULFILLED, "2026-11-01T10:00:00Z", "Red");
        order.setCollectionId(collection.getId());
        em.persistAndFlush(order);

        em.remove(collection);
        em.flush();
        em.clear();

        assertThat(repository.findById(order.getId()).orElseThrow().getCollectionId()).isNull();
    }

    @Test
    void deletingTheOrdersSet_keepsTheOrderAndTheSetsName_withoutTheLink() {
        CardSet set = new CardSet();
        set.setName("Order test set");
        set.setCreatedAt(Instant.now());
        set.setUpdatedAt(Instant.now());
        em.persistAndFlush(set);
        CardOrder order = order(orgId, CardOrderStatus.PENDING, "2026-11-01T10:00:00Z", "Red");
        order.setSetId(set.getId());
        order.setSetName("Order test set");
        em.persistAndFlush(order);

        em.remove(set);
        em.flush();
        em.clear();

        CardOrder read = repository.findById(order.getId()).orElseThrow();
        assertThat(read.getSetId()).isNull();
        assertThat(read.getSetName()).isEqualTo("Order test set");
    }

    private CardOrder order(UUID org, CardOrderStatus status, String createdAt, String... names) {
        CardOrder order = new CardOrder();
        order.setOrgId(org);
        order.setStatus(status);
        order.setCreatedAt(Instant.parse(createdAt));
        for (String name : names) {
            CardDesign design = new CardDesign();
            design.setKind(CardKind.COLOURED_CARD);
            design.setName(name);
            design.setColour(CardColour.valueOf(name.toUpperCase()));
            order.addItem(CardOrderItem.of(design, 2));
        }
        return em.persistAndFlush(order);
    }
}
