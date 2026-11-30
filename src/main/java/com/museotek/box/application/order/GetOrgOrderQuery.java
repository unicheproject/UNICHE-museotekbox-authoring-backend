package com.museotek.box.application.order;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** One of the organisation's orders. Managers only. Another organisation's order is a 404. */
@Service
public class GetOrgOrderQuery {

    private final OrgAccessGuard orgAccessGuard;
    private final CardOrderRepository orderRepository;

    public GetOrgOrderQuery(OrgAccessGuard orgAccessGuard, CardOrderRepository orderRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public CardOrder execute(UUID orgId, Long orderId) {
        orgAccessGuard.requireManager(orgId);
        return orderRepository.findWithItemsById(orderId)
                .filter(order -> order.getOrgId().equals(orgId))
                .orElseThrow(() -> new OrderNotFoundException("No order " + orderId + " for org " + orgId));
    }
}
