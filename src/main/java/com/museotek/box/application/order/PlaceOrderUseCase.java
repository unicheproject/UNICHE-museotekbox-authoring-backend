package com.museotek.box.application.order;

import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.carddesign.CardDesignRules;
import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.order.InvalidOrderException;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import com.museotek.box.infrastructure.security.CurrentPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A manager orders physical cards for their organisation. The order starts PENDING. */
@Service
public class PlaceOrderUseCase {

    // Fulfilling creates one row per card, so an order stays a size one request can create.
    public static final int MAX_TOTAL_CARDS = 1000;
    static final int MAX_NOTE_LENGTH = 1000;

    private final OrgAccessGuard orgAccessGuard;
    private final CardOrderRepository orderRepository;
    private final Clock clock;

    public PlaceOrderUseCase(OrgAccessGuard orgAccessGuard, CardOrderRepository orderRepository, Clock clock) {
        this.orgAccessGuard = orgAccessGuard;
        this.orderRepository = orderRepository;
        this.clock = clock;
    }

    @Transactional
    public CardOrder execute(UUID orgId, String note, List<CardDesignInput> items) {
        orgAccessGuard.requireManager(orgId);

        CardOrder order = pending(orgId, clock);
        order.setNote(note(note));
        CardDesignRules.requireLines(items, InvalidOrderException::new)
                .forEach(line -> order.addItem(CardOrderItem.of(line.design(), line.quantity())));
        requireAtMostMaxCards(order);
        return orderRepository.save(order);
    }

    // A new PENDING order of the organisation, made by the caller now, without items yet. Shared with OrderSetUseCase.
    static CardOrder pending(UUID orgId, Clock clock) {
        CardOrder order = new CardOrder();
        order.setOrgId(orgId);
        order.setStatus(CardOrderStatus.PENDING);
        order.setCreatedBy(CurrentPrincipal.subject().orElse(null));
        order.setCreatedAt(Instant.now(clock));
        return order;
    }

    static void requireAtMostMaxCards(CardOrder order) {
        if (order.totalCards() > MAX_TOTAL_CARDS) {
            throw new InvalidOrderException("An order can have at most " + MAX_TOTAL_CARDS + " cards, this one has "
                    + order.totalCards());
        }
    }

    private static String note(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String trimmed = note.trim();
        if (trimmed.length() > MAX_NOTE_LENGTH) {
            throw new InvalidOrderException("A note can be at most " + MAX_NOTE_LENGTH + " characters");
        }
        return trimmed;
    }
}
