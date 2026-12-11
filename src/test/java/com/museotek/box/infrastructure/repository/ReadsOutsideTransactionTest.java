package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.support.TestcontainersConfiguration;
import com.museotek.box.web.cardset.CardSetResponse;
import com.museotek.box.web.collection.CollectionResponse;
import com.museotek.box.web.order.CardOrderResponse;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The order, set and collection queries run without a transaction of their own (CLAUDE.md §12), and open-in-view is
 * off, so the controller maps what they return after the session is closed. These reads must therefore fetch
 * everything the responses use. No test transaction here, so each repository call gets its own, like in production.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReadsOutsideTransactionTest {

    @Autowired
    private CardOrderRepository orderRepository;
    @Autowired
    private CardSetRepository setRepository;
    @Autowired
    private ScanObjectCollectionRepository collectionRepository;

    private final UUID orgId = UUID.randomUUID();
    private CardOrder order;
    private CardSet set;
    private ScanObjectCollection collection;

    @BeforeEach
    void store() {
        order = new CardOrder();
        order.setOrgId(orgId);
        order.setStatus(CardOrderStatus.PENDING);
        order.setCreatedAt(Instant.now());
        order.addItem(CardOrderItem.of(design("Red"), 2));
        order = orderRepository.save(order);

        set = new CardSet();
        set.setName("Outside tx " + UUID.randomUUID());
        set.replaceItems(List.of(CardSetItem.of(design("Green"), 3)));
        set.setCreatedAt(Instant.now());
        set.setUpdatedAt(Instant.now());
        set = setRepository.save(set);

        collection = new ScanObjectCollection();
        collection.setOrgId(orgId);
        collection.setName("Outside tx");
        collection.setScanObjectIds(new LinkedHashSet<>());
        collection.setCreatedAt(Instant.now());
        collection.setUpdatedAt(Instant.now());
        collection = collectionRepository.save(collection);
    }

    @AfterEach
    void cleanUp() {
        orderRepository.deleteById(order.getId());
        setRepository.deleteById(set.getId());
        collectionRepository.deleteById(collection.getId());
    }

    @Test
    void withoutItsFetch_anOrdersItemsCantBeRead_soThisTestReallyRunsOutsideATransaction() {
        CardOrder plain = orderRepository.findById(order.getId()).orElseThrow();

        assertThatThrownBy(() -> plain.getItems().size()).isInstanceOf(LazyInitializationException.class);
    }

    @Test
    void orderReads_mapToTheirResponse() {
        assertThat(CardOrderResponse.from(orderRepository.findWithItemsById(order.getId()).orElseThrow()).items()).hasSize(1);
        assertThat(orderRepository.findByOrgIdOrderByCreatedAtDescIdDesc(orgId)).map(CardOrderResponse::from).hasSize(1);
        assertThat(orderRepository.findAllByOrderByCreatedAtDescIdDesc()).map(CardOrderResponse::from).isNotEmpty();
        assertThat(orderRepository.findByStatusOrderByCreatedAtDescIdDesc(CardOrderStatus.PENDING))
                .map(CardOrderResponse::from).isNotEmpty();
    }

    @Test
    void setReads_mapToTheirResponse() {
        assertThat(CardSetResponse.from(setRepository.findWithItemsById(set.getId()).orElseThrow()).items()).hasSize(1);
        assertThat(setRepository.findAllByOrderByNameAsc()).map(CardSetResponse::from).isNotEmpty();
    }

    @Test
    void collectionReads_mapToTheirResponse() {
        assertThat(CollectionResponse.from(collectionRepository.findByIdAndOrgId(collection.getId(), orgId).orElseThrow())
                .scanObjectIds()).isEmpty();
        assertThat(collectionRepository.findByOrgIdOrderByNameAsc(orgId)).map(CollectionResponse::from).hasSize(1);
    }

    private static CardDesign design(String name) {
        CardDesign design = new CardDesign();
        design.setKind(CardKind.COLOURED_CARD);
        design.setName(name);
        design.setColour(CardColour.valueOf(name.toUpperCase()));
        return design;
    }
}
