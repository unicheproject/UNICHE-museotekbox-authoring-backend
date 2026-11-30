package com.museotek.box.application.order;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderStatus;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Every organisation's orders, newest first, optionally only one status. Platform admins only: they fulfil them. */
@Service
public class ListAllOrdersQuery {

    private final PlatformAdminGuard platformAdminGuard;
    private final CardOrderRepository orderRepository;

    public ListAllOrdersQuery(PlatformAdminGuard platformAdminGuard, CardOrderRepository orderRepository) {
        this.platformAdminGuard = platformAdminGuard;
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public List<CardOrder> execute(CardOrderStatus status) {
        platformAdminGuard.requirePlatformAdmin();
        if (status == null) {
            return orderRepository.findAllByOrderByCreatedAtDescIdDesc();
        }
        return orderRepository.findByStatusOrderByCreatedAtDescIdDesc(status);
    }
}
