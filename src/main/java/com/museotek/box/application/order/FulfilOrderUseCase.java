package com.museotek.box.application.order;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.scanobject.CardsChangedEvent;
import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.domain.order.OrderNotPendingException;
import com.museotek.box.domain.scanobject.ColouredCard;
import com.museotek.box.domain.scanobject.PrintedImage;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scanobject.ThreeDPrintedObject;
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
import java.util.LinkedHashSet;
import java.util.List;

/**
 * A platform admin marks a pending order as sent. In the same transaction the organisation gets:
 * <ul>
 *   <li>one card per ordered card, without an RFID tag or card type: the museum scans each one in and gives it a type
 *   (a card without a tag never reaches a Box);</li>
 *   <li>a collection holding them, so they are easy to find: named after the set for an order of a set, otherwise
 *   "Order {id}".</li>
 * </ul>
 * Cards of a line with quantity 10 are named "Red card 1" to "Red card 10"; a single card keeps the line's name.
 */
@Service
public class FulfilOrderUseCase {

    private static final int MAX_NAME_LENGTH = 255;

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
    public CardOrder execute(Long orderId) {
        platformAdminGuard.requirePlatformAdmin();

        CardOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException("No order " + orderId));
        if (order.getStatus() != CardOrderStatus.PENDING) {
            throw new OrderNotPendingException("Order " + orderId + " is " + order.getStatus() + " and can't be fulfilled");
        }

        List<ScanObject> cards = new ArrayList<>();
        for (CardOrderItem item : order.getItems()) {
            for (int i = 1; i <= item.getQuantity(); i++) {
                cards.add(card(order, item.getDesign(), item.getQuantity() == 1 ? null : i));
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

    private static ScanObject card(CardOrder order, CardDesign design, Integer number) {
        ScanObject card = switch (design.getKind()) {
            case COLOURED_CARD -> {
                ColouredCard coloured = new ColouredCard();
                coloured.setColour(design.getColour());
                yield coloured;
            }
            case PRINTED_IMAGE -> {
                PrintedImage image = new PrintedImage();
                image.setImageUrl(design.getImageUrl());
                yield image;
            }
            case THREE_D_PRINTED_OBJECT -> {
                ThreeDPrintedObject model = new ThreeDPrintedObject();
                model.setModelRef(design.getModelRef());
                yield model;
            }
        };
        card.setOrgId(order.getOrgId());
        card.setName(name(design.getName(), number));
        return card;
    }

    // "Red card 7"; the design name is shortened if the number wouldn't fit in 255 characters.
    private static String name(String designName, Integer number) {
        if (number == null) {
            return designName;
        }
        String suffix = " " + number;
        int room = MAX_NAME_LENGTH - suffix.length();
        return (designName.length() > room ? designName.substring(0, room) : designName) + suffix;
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
