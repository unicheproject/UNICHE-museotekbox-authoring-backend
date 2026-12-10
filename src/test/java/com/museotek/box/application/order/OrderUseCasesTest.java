package com.museotek.box.application.order;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.application.orgaccess.OrgManagerRequiredException;
import com.museotek.box.application.scanobject.CardsChangedEvent;
import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.order.InvalidOrderException;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.domain.order.OrderNotPendingException;
import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Place, order a set, cancel and fulfil with the repositories mocked.
class OrderUseCasesTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final CardDesignInput RED = new CardDesignInput("COLOURED_CARD", "Red card", 3, "RED", null, null);
    private static final CardDesignInput OWL = new CardDesignInput("THREE_D_PRINTED_OBJECT", "Owl", 1, null, null, "owl.stl");

    private final OrgAccessGuard orgAccessGuard = mock(OrgAccessGuard.class);
    private final PlatformAdminGuard platformAdminGuard = mock(PlatformAdminGuard.class);
    private final CardOrderRepository orderRepository = mock(CardOrderRepository.class);
    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final ScanObjectCollectionRepository collectionRepository = mock(ScanObjectCollectionRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CardSetRepository cardSetRepository = mock(CardSetRepository.class);

    private final PlaceOrderUseCase place = new PlaceOrderUseCase(orgAccessGuard, orderRepository, CLOCK);
    private final OrderSetUseCase orderSet = new OrderSetUseCase(orgAccessGuard, cardSetRepository, orderRepository, CLOCK);
    private final CancelOrderUseCase cancel = new CancelOrderUseCase(orgAccessGuard, orderRepository, CLOCK);
    private final FulfilOrderUseCase fulfil = new FulfilOrderUseCase(platformAdminGuard, orderRepository,
            scanObjectRepository, collectionRepository, events, CLOCK);

    private final UUID orgId = UUID.randomUUID();

    {
        when(orderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void place_savesAPendingOrderWithItsItemsInOrder() {
        CardOrder order = place.execute(orgId, " For the new room ", List.of(RED, OWL));

        assertThat(order.getOrgId()).isEqualTo(orgId);
        assertThat(order.getStatus()).isEqualTo(CardOrderStatus.PENDING);
        assertThat(order.getNote()).isEqualTo("For the new room");
        assertThat(order.getItems()).extracting(CardOrderItem::getPosition, item -> item.getDesign().getName(), CardOrderItem::getQuantity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(0, "Red card", 3), org.assertj.core.groups.Tuple.tuple(1, "Owl", 1));
        assertThat(order.totalCards()).isEqualTo(4);
        assertThat(order.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void place_notAManager_touchesNothing() {
        when(orgAccessGuard.requireManager(orgId)).thenThrow(new OrgManagerRequiredException("no"));

        assertThatThrownBy(() -> place.execute(orgId, null, List.of(RED))).isInstanceOf(OrgManagerRequiredException.class);
        verifyNoInteractions(orderRepository);
    }

    @Test
    void place_badOrders_areRefused() {
        assertThatThrownBy(() -> place.execute(orgId, null, List.of())).isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> place.execute(orgId, null, List.of(new CardDesignInput("COLOURED_CARD", "x", 1, null, null, null))))
                .isInstanceOf(InvalidOrderException.class).hasMessageContaining("Item 1 needs a colour");
        assertThatThrownBy(() -> place.execute(orgId, null, List.of(new CardDesignInput("PRINTED_IMAGE", "x", 1, null, "red", null))))
                .isInstanceOf(InvalidOrderException.class).hasMessageContaining("Item 1").hasMessageContaining("colour");
        assertThatThrownBy(() -> place.execute(orgId, null, List.of(new CardDesignInput("THREE_D_PRINTED_OBJECT", "x", 1, null, null, "A"))))
                .isInstanceOf(InvalidOrderException.class).hasMessageContaining("Item 1").hasMessageContaining("action role");
        assertThatThrownBy(() -> place.execute(orgId, "x".repeat(1001), List.of(RED)))
                .isInstanceOf(InvalidOrderException.class).hasMessageContaining("note");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void place_moreThan1000CardsInAll_isRefused() {
        CardDesignInput many = new CardDesignInput("COLOURED_CARD", "Red card", 600, "RED", null, null);

        assertThatThrownBy(() -> place.execute(orgId, null, List.of(many, many)))
                .isInstanceOf(InvalidOrderException.class).hasMessageContaining("1200");
    }

    @Test
    void orderSet_copiesTheSetsItems_andRemembersTheSet() {
        CardSet set = givenSet(5L, "Coloured cards", 10, 10);

        CardOrder order = orderSet.execute(orgId, 5L);

        assertThat(order.getStatus()).isEqualTo(CardOrderStatus.PENDING);
        assertThat(order.getOrgId()).isEqualTo(orgId);
        assertThat(order.getSetId()).isEqualTo(5L);
        assertThat(order.getSetName()).isEqualTo("Coloured cards");
        assertThat(order.getNote()).isNull();
        assertThat(order.getCreatedAt()).isEqualTo(NOW);
        assertThat(order.getItems()).extracting(item -> item.getDesign().getName(), CardOrderItem::getQuantity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Red card", 10), org.assertj.core.groups.Tuple.tuple("Owl", 10));
        assertThat(order.getItems().get(0).getDesign().getColour()).isEqualTo(CardColour.RED);
        // A copy: the order line doesn't share the set item's design.
        assertThat(order.getItems().get(0).getDesign()).isNotSameAs(set.getItems().get(0).getDesign());
        verify(orderRepository).save(order);
    }

    @Test
    void orderSet_unknownSet_is404() {
        when(cardSetRepository.findWithItemsById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderSet.execute(orgId, 9L)).isInstanceOf(CardSetNotFoundException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void orderSet_notAManager_touchesNothing() {
        when(orgAccessGuard.requireManager(orgId)).thenThrow(new OrgManagerRequiredException("no"));

        assertThatThrownBy(() -> orderSet.execute(orgId, 5L)).isInstanceOf(OrgManagerRequiredException.class);
        verifyNoInteractions(cardSetRepository, orderRepository);
    }

    @Test
    void orderSet_moreThan1000CardsInAll_isRefused() {
        givenSet(5L, "Big set", 600, 600);

        assertThatThrownBy(() -> orderSet.execute(orgId, 5L))
                .isInstanceOf(InvalidOrderException.class).hasMessageContaining("1200");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancel_aPendingOrder() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);

        CardOrder cancelled = cancel.execute(orgId, 12L);

        assertThat(cancelled.getStatus()).isEqualTo(CardOrderStatus.CANCELLED);
        assertThat(cancelled.getCancelledAt()).isEqualTo(NOW);
        verify(orderRepository).save(order);
    }

    @Test
    void cancel_aFulfilledOrder_is409() {
        stored(orgId, CardOrderStatus.FULFILLED);

        assertThatThrownBy(() -> cancel.execute(orgId, 12L)).isInstanceOf(OrderNotPendingException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancel_anotherOrgsOrder_is404() {
        stored(UUID.randomUUID(), CardOrderStatus.PENDING);

        assertThatThrownBy(() -> cancel.execute(orgId, 12L)).isInstanceOf(OrderNotFoundException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void fulfil_createsOneTaggedCardPerOrderedCard_andACollectionOfThem() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 3));
        order.addItem(CardOrderItem.of(design(CardKind.THREE_D_PRINTED_OBJECT, "Owl"), 1));
        List<ScanObject> savedCards = givenCardsGetIds();
        when(collectionRepository.save(any())).thenAnswer(invocation -> {
            ScanObjectCollection collection = invocation.getArgument(0);
            collection.setId(55L);
            return collection;
        });

        CardOrder fulfilled = fulfil.execute(12L, List.of(List.of("R1", "R2", "R3"), List.of("O1")));

        assertThat(savedCards).extracting(ScanObject::getType).containsExactly("RED", "RED", "RED", "owl.stl");
        assertThat(savedCards).extracting(ScanObject::getRfidTag).containsExactly("R1", "R2", "R3", "O1");
        assertThat(savedCards).allMatch(card -> card.getOrgId().equals(orgId));
        assertThat(savedCards).extracting(ScanObject::getKind).containsExactly(CardKind.COLOURED_CARD, CardKind.COLOURED_CARD,
                CardKind.COLOURED_CARD, CardKind.THREE_D_PRINTED_OBJECT);

        ArgumentCaptor<ScanObjectCollection> collection = ArgumentCaptor.forClass(ScanObjectCollection.class);
        verify(collectionRepository).save(collection.capture());
        assertThat(collection.getValue().getName()).isEqualTo("Order 12");
        assertThat(collection.getValue().getOrgId()).isEqualTo(orgId);
        assertThat(collection.getValue().getScanObjectIds()).containsExactly(1L, 2L, 3L, 4L);

        assertThat(fulfilled.getStatus()).isEqualTo(CardOrderStatus.FULFILLED);
        assertThat(fulfilled.getFulfilledAt()).isEqualTo(NOW);
        assertThat(fulfilled.getCollectionId()).isEqualTo(55L);
        verify(events).publishEvent(new CardsChangedEvent(orgId));
    }

    @Test
    void fulfil_aTakenCollectionName_getsANumber() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 1));
        givenCardsGetIds();
        when(collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, "Order 12")).thenReturn(true);
        when(collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, "Order 12 (2)")).thenReturn(true);
        when(collectionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        fulfil.execute(12L, List.of(List.of("R1")));

        ArgumentCaptor<ScanObjectCollection> collection = ArgumentCaptor.forClass(ScanObjectCollection.class);
        verify(collectionRepository).save(collection.capture());
        assertThat(collection.getValue().getName()).isEqualTo("Order 12 (3)");
    }

    @Test
    void fulfil_anOrderOfASet_namesTheCollectionAfterTheSet() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.setSetId(5L);
        order.setSetName("Coloured cards");
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 1));
        givenCardsGetIds();
        when(collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, "Coloured cards")).thenReturn(true);
        when(collectionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        fulfil.execute(12L, List.of(List.of("R1")));

        ArgumentCaptor<ScanObjectCollection> collection = ArgumentCaptor.forClass(ScanObjectCollection.class);
        verify(collectionRepository).save(collection.capture());
        assertThat(collection.getValue().getName()).isEqualTo("Coloured cards (2)");
    }

    @Test
    void fulfil_aTakenLongSetName_isShortenedToFitTheNumber() {
        String longName = "x".repeat(255);
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.setSetName(longName);
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 1));
        givenCardsGetIds();
        when(collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, longName)).thenReturn(true);
        when(collectionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        fulfil.execute(12L, List.of(List.of("R1")));

        ArgumentCaptor<ScanObjectCollection> collection = ArgumentCaptor.forClass(ScanObjectCollection.class);
        verify(collectionRepository).save(collection.capture());
        assertThat(collection.getValue().getName()).hasSize(255).endsWith(" (2)");
    }

    @Test
    void fulfil_aCancelledOrder_is409_andCreatesNothing() {
        stored(orgId, CardOrderStatus.CANCELLED);

        assertThatThrownBy(() -> fulfil.execute(12L, List.of())).isInstanceOf(OrderNotPendingException.class);
        verifyNoInteractions(scanObjectRepository, collectionRepository, events);
    }

    @Test
    void fulfil_notAPlatformAdmin_touchesNothing() {
        doThrow(new PlatformAdminRequiredException("no")).when(platformAdminGuard).requirePlatformAdmin();

        assertThatThrownBy(() -> fulfil.execute(12L, List.of())).isInstanceOf(PlatformAdminRequiredException.class);
        verifyNoInteractions(orderRepository, scanObjectRepository, collectionRepository);
    }

    @Test
    void fulfil_tagsThatDontMatchTheLines_areRefused_andCreateNothing() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 2));
        order.addItem(CardOrderItem.of(design(CardKind.THREE_D_PRINTED_OBJECT, "Owl"), 1));

        List<List<List<String>>> bad = new ArrayList<>();
        bad.add(null);                                                    // no tags at all
        bad.add(List.of(List.of("R1", "R2")));                            // a line missing
        bad.add(List.of(List.of("R1"), List.of("O1")));                   // too few tags on line 1
        bad.add(List.of(List.of("R1", "R2", "R3"), List.of("O1")));       // too many
        bad.add(List.of(List.of("R1", " "), List.of("O1")));              // blank
        bad.add(List.of(List.of("R1", "x".repeat(256)), List.of("O1")));  // too long
        bad.add(List.of(List.of("R1", "R2"), List.of("R1")));             // sent twice
        bad.add(List.of(List.of("R1", " R1 "), List.of("O1")));           // the same tag once trimmed
        List<List<String>> nullLine = new ArrayList<>();
        nullLine.add(List.of("R1", "R2"));
        nullLine.add(null);
        bad.add(nullLine);

        for (List<List<String>> tags : bad) {
            assertThatThrownBy(() -> fulfil.execute(12L, tags)).as("tags %s", tags).isInstanceOf(InvalidOrderException.class);
        }
        verify(scanObjectRepository, never()).saveAll(anyList());
        verifyNoInteractions(collectionRepository, events);
        assertThat(order.getStatus()).isEqualTo(CardOrderStatus.PENDING);
    }

    @Test
    void fulfil_anActionRoleLine_makesTaggedActionRoleCards() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        CardDesign exit = design(CardKind.ACTION_ROLE, "Exit card");
        exit.setActionRole(ActionRole.EXIT);
        order.addItem(CardOrderItem.of(exit, 2));
        List<ScanObject> savedCards = givenCardsGetIds();
        when(collectionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        fulfil.execute(12L, List.of(List.of("E1", "E2")));

        assertThat(savedCards).extracting(ScanObject::getKind).containsOnly(CardKind.ACTION_ROLE);
        assertThat(savedCards).extracting(ScanObject::getType).containsOnly("EXIT");
    }

    @Test
    void place_anActionRoleLine_keepsItsRole_inCapitals() {
        when(orderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CardOrder order = place.execute(orgId, null, List.of(new CardDesignInput("ACTION_ROLE", "Answer D", 4, null, null, null, "d")));

        assertThat(order.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getDesign().getKind()).isEqualTo(CardKind.ACTION_ROLE);
            assertThat(item.getDesign().getActionRole()).isEqualTo(ActionRole.D);
        });
    }

    @Test
    void fulfil_trimsTheTags() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 2));
        List<ScanObject> savedCards = givenCardsGetIds();
        when(collectionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        fulfil.execute(12L, List.of(List.of(" R1", "R2 ")));

        assertThat(savedCards).extracting(ScanObject::getRfidTag).containsExactly("R1", "R2");
    }

    @Test
    void fulfil_aTagAlreadyOnACard_is409_andCreatesNothing() {
        CardOrder order = stored(orgId, CardOrderStatus.PENDING);
        order.addItem(CardOrderItem.of(design(CardKind.COLOURED_CARD, "Red card"), 2));
        when(scanObjectRepository.findTakenRfidTags(Set.of("R1", "R2"))).thenReturn(List.of("R2"));

        assertThatThrownBy(() -> fulfil.execute(12L, List.of(List.of("R1", "R2"))))
                .isInstanceOf(DuplicateRfidTagException.class)
                .hasMessageContaining("R2");
        verify(scanObjectRepository, never()).saveAll(anyList());
        verifyNoInteractions(collectionRepository, events);
    }

    private CardSet givenSet(Long id, String name, int reds, int owls) {
        CardSet set = new CardSet();
        set.setId(id);
        set.setName(name);
        set.replaceItems(List.of(CardSetItem.of(design(CardKind.COLOURED_CARD, "Red card"), reds),
                CardSetItem.of(design(CardKind.THREE_D_PRINTED_OBJECT, "Owl"), owls)));
        when(cardSetRepository.findWithItemsById(id)).thenReturn(Optional.of(set));
        return set;
    }

    private CardOrder stored(UUID org, CardOrderStatus status) {
        CardOrder order = new CardOrder();
        order.setId(12L);
        order.setOrgId(org);
        order.setStatus(status);
        order.setCreatedAt(Instant.parse("2026-11-20T10:00:00Z"));
        when(orderRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(order));
        return order;
    }

    // saveAll gives the cards ids 1, 2, 3... and the test reads back what was saved.
    @SuppressWarnings("unchecked")
    private List<ScanObject> givenCardsGetIds() {
        List<ScanObject> saved = new ArrayList<>();
        AtomicLong ids = new AtomicLong();
        when(scanObjectRepository.saveAll(anyList())).thenAnswer(invocation -> {
            List<ScanObject> cards = invocation.getArgument(0);
            cards.forEach(card -> card.setId(ids.incrementAndGet()));
            saved.addAll(cards);
            return cards;
        });
        return saved;
    }

    private static CardDesign design(CardKind kind, String name) {
        CardDesign design = new CardDesign();
        design.setKind(kind);
        design.setName(name);
        if (kind == CardKind.COLOURED_CARD) {
            design.setColour(CardColour.RED);
        } else {
            design.setModelRef("owl.stl");
        }
        return design;
    }
}
