package com.museotek.box.application.order;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.domain.order.OrderNotPendingException;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** A manager (or a platform admin) cancels a pending order. A fulfilled or cancelled order can't be cancelled. */
@Service
public class CancelOrderUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final CardOrderRepository orderRepository;
    private final Clock clock;

    public CancelOrderUseCase(OrgAccessGuard orgAccessGuard, CardOrderRepository orderRepository, Clock clock) {
        this.orgAccessGuard = orgAccessGuard;
        this.orderRepository = orderRepository;
        this.clock = clock;
    }

    @Transactional
    public CardOrder execute(UUID orgId, Long orderId) {
        orgAccessGuard.requireManager(orgId);

        CardOrder order = orderRepository.findByIdForUpdate(orderId)
                .filter(found -> found.getOrgId().equals(orgId))
                .orElseThrow(() -> new OrderNotFoundException("No order " + orderId + " for org " + orgId));
        if (order.getStatus() != CardOrderStatus.PENDING) {
            throw new OrderNotPendingException("Order " + orderId + " is " + order.getStatus() + " and can't be cancelled");
        }
        order.setStatus(CardOrderStatus.CANCELLED);
        order.setCancelledAt(Instant.now(clock));
        // The lock query doesn't fetch the items; the response needs them after the transaction (no open-in-view).
        Hibernate.initialize(order.getItems());
        return orderRepository.save(order);
    }
}
