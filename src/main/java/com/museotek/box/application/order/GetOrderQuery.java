package com.museotek.box.application.order;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Any organisation's order. Platform admins only. */
@Service
public class GetOrderQuery {

    private final PlatformAdminGuard platformAdminGuard;
    private final CardOrderRepository orderRepository;

    public GetOrderQuery(PlatformAdminGuard platformAdminGuard, CardOrderRepository orderRepository) {
        this.platformAdminGuard = platformAdminGuard;
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public CardOrder execute(Long orderId) {
        platformAdminGuard.requirePlatformAdmin();
        return orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("No order " + orderId));
    }
}
