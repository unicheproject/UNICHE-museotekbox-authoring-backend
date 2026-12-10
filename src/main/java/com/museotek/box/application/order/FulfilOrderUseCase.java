package com.museotek.box.application.order;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.scanobject.CardsChangedEvent;
import com.museotek.box.application.scanobject.ScanObjectRules;
import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.order.InvalidOrderException;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.domain.order.OrderNotPendingException;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.security.CurrentPrincipal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A platform admin marks a pending order as sent. In the same transaction the organisation gets:
 * <ul>
 *   <li>one card per ordered card, with the line's kind and type (COLOURED_CARD/RED, an image URL, a model reference)
 *   and its RFID tag: the cards are tagged before they ship, so they work on a Box straight away;</li>
 *   <li>a collection holding them, so they are easy to find: named after the set for an order of a set, otherwise
 *   "Order {id}".</li>
 * </ul>
 * The admin sends one list of tags per order line, in the order's line order, with exactly one tag per card of
 * that line. Every tag must be new: not blank, at most 255 characters, not repeated, not on any existing card.
 */
@Service
public class FulfilOrderUseCase {

    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_TAG_LENGTH = 255;

    private final PlatformAdminGuard platformAdminGuard;
    private final CardOrderRepository orderRepository;
    private final ScanObjectRepository scanObjectRepository;
    private final ScanObjectCollectionRepository collectionRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public FulfilOrderUseCase(PlatformAdminGuard platformAdminGuard, CardOrderRepository orderRepository,
                              ScanObjectRepository scanObjectRepository, ScanObjectCollectionRepository collectionRepository,
                              ApplicationEventPublisher events, Clock clock) {
        this.platformAdminGuard = platformAdminGuard;
        this.orderRepository = orderRepository;
        this.scanObjectRepository = scanObjectRepository;
        this.collectionRepository = collectionRepository;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public CardOrder execute(Long orderId, List<List<String>> rfidTagsPerLine) {
        platformAdminGuard.requirePlatformAdmin();

        CardOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException("No order " + orderId));
        if (order.getStatus() != CardOrderStatus.PENDING) {
            throw new OrderNotPendingException("Order " + orderId + " is " + order.getStatus() + " and can't be fulfilled");
        }

        List<List<String>> tagsPerLine = trimmed(rfidTagsPerLine);
        requireTagsMatch(order, tagsPerLine);

        List<ScanObject> cards = new ArrayList<>();
        List<CardOrderItem> items = order.getItems();
        for (int line = 0; line < items.size(); line++) {
            for (String rfidTag : tagsPerLine.get(line)) {
                cards.add(card(order, items.get(line).getDesign(), rfidTag));
            }
        }
        List<ScanObject> saved = scanObjectRepository.saveAll(cards);

        Instant now = Instant.now(clock);
        ScanObjectCollection collection = new ScanObjectCollection();
        collection.setOrgId(order.getOrgId());
        collection.setName(freeCollectionName(order));
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        saved.forEach(card -> ids.add(card.getId()));
        collection.setScanObjectIds(ids);
        collection.setCreatedAt(now);
        collection.setUpdatedAt(now);
        collection = collectionRepository.save(collection);

        order.setStatus(CardOrderStatus.FULFILLED);
        order.setFulfilledAt(now);
        order.setFulfilledBy(CurrentPrincipal.subject().orElse(null));
        order.setCollectionId(collection.getId());
        CardOrder fulfilled = orderRepository.save(order);
        events.publishEvent(new CardsChangedEvent(order.getOrgId()));
        return fulfilled;
    }

    // One list per line, one tag per card, every tag new. Line numbers in messages count from 1, as the admin sees them.
    // Same tag rules as a hand-made scan object: blank becomes null (and is then rejected), the rest is trimmed.
    private static List<List<String>> trimmed(List<List<String>> rfidTagsPerLine) {
        if (rfidTagsPerLine == null) {
            return null;
        }
        List<List<String>> result = new ArrayList<>();
        for (List<String> tags : rfidTagsPerLine) {
            if (tags == null) {
                result.add(null);
                continue;
            }
            List<String> line = new ArrayList<>();
            for (String tag : tags) {
                line.add(ScanObjectRules.normaliseRfidTag(tag));
            }
            result.add(line);
        }
        return result;
    }

    private void requireTagsMatch(CardOrder order, List<List<String>> rfidTagsPerLine) {
        List<CardOrderItem> items = order.getItems();
        if (rfidTagsPerLine == null || rfidTagsPerLine.size() != items.size()) {
            throw new InvalidOrderException("Order " + order.getId() + " has " + items.size()
                    + " lines; send one list of RFID tags per line");
        }
        Set<String> seen = new HashSet<>();
        for (int line = 0; line < items.size(); line++) {
            List<String> tags = rfidTagsPerLine.get(line);
            int quantity = items.get(line).getQuantity();
            if (tags == null || tags.size() != quantity) {
                throw new InvalidOrderException("Line " + (line + 1) + " has " + quantity + " cards but "
                        + (tags == null ? 0 : tags.size()) + " RFID tags");
            }
            for (String tag : tags) {
                if (tag == null || tag.isBlank() || tag.length() > MAX_TAG_LENGTH) {
                    throw new InvalidOrderException("Line " + (line + 1) + " has a blank RFID tag or one over "
                            + MAX_TAG_LENGTH + " characters");
                }
                if (!seen.add(tag)) {
                    throw new InvalidOrderException("RFID tag " + tag + " is sent twice");
                }
            }
        }
        List<String> taken = scanObjectRepository.findTakenRfidTags(seen);
        if (!taken.isEmpty()) {
            throw new DuplicateRfidTagException("These RFID tags are already on a card: " + String.join(", ", taken));
        }
    }

    private static ScanObject card(CardOrder order, CardDesign design, String rfidTag) {
        ScanObject card = new ScanObject();
        card.setKind(design.getKind());
        card.setType(switch (design.getKind()) {
            case COLOURED_CARD -> design.getColour().name();
            case PRINTED_IMAGE -> design.getImageUrl();
            case THREE_D_PRINTED_OBJECT -> design.getModelRef();
            case ACTION_ROLE -> design.getActionRole().name();
            case DRAFT -> throw new IllegalStateException("An order line is never a DRAFT");
        });
        card.setOrgId(order.getOrgId());
        card.setRfidTag(rfidTag);
        return card;
    }

    // The set's name ("Coloured cards") for an order of a set, otherwise "Order 12"; with " (2)", " (3)"... if the
    // organisation already has a collection of that name. The suffix fits in 255 characters (a set name can be 255).
    private String freeCollectionName(CardOrder order) {
        String base = order.getSetName() != null ? order.getSetName() : "Order " + order.getId();
        String name = base;
        for (int n = 2; collectionRepository.existsByOrgIdAndNameIgnoreCase(order.getOrgId(), name); n++) {
            String suffix = " (" + n + ")";
            int room = MAX_NAME_LENGTH - suffix.length();
            name = (base.length() > room ? base.substring(0, room) : base) + suffix;
        }
        return name;
    }
}
