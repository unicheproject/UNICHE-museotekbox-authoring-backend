package com.museotek.box.application.order;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderItem;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * A manager orders one of the platform's sets for their organisation. The order gets a copy of the set's items, so
 * editing or deleting the set later doesn't change it, and remembers the set's id and name (the collection made on
 * fulfilment is named after the set). Same rules as any order otherwise: starts PENDING, at most 1000 cards.
 */
@Service
public class OrderSetUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final CardSetRepository cardSetRepository;
    private final CardOrderRepository orderRepository;
    private final Clock clock;

    public OrderSetUseCase(OrgAccessGuard orgAccessGuard, CardSetRepository cardSetRepository,
                           CardOrderRepository orderRepository, Clock clock) {
        this.orgAccessGuard = orgAccessGuard;
        this.cardSetRepository = cardSetRepository;
        this.orderRepository = orderRepository;
        this.clock = clock;
    }

    @Transactional
    public CardOrder execute(UUID orgId, Long setId) {
        orgAccessGuard.requireManager(orgId);
        CardSet set = cardSetRepository.findWithItemsById(setId)
                .orElseThrow(() -> new CardSetNotFoundException("No set " + setId));

        CardOrder order = PlaceOrderUseCase.pending(orgId, clock);
        order.setSetId(set.getId());
        order.setSetName(set.getName());
        set.getItems().forEach(item -> order.addItem(CardOrderItem.of(item.getDesign().copy(), item.getQuantity())));
        PlaceOrderUseCase.requireAtMostMaxCards(order);
        return orderRepository.save(order);
    }
}
