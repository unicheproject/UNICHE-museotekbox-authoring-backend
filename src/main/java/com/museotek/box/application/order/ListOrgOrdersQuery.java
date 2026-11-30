package com.museotek.box.application.order;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.infrastructure.repository.CardOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** The organisation's orders, newest first. Managers only, like placing them. */
@Service
public class ListOrgOrdersQuery {

    private final OrgAccessGuard orgAccessGuard;
    private final CardOrderRepository orderRepository;

    public ListOrgOrdersQuery(OrgAccessGuard orgAccessGuard, CardOrderRepository orderRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public List<CardOrder> execute(UUID orgId) {
        orgAccessGuard.requireManager(orgId);
        return orderRepository.findByOrgIdOrderByCreatedAtDescIdDesc(orgId);
    }
}
