package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.domain.order.CardOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CardOrderRepository extends JpaRepository<CardOrder, Long> {

    // The items come in the same query, so a list of N orders isn't N+1 queries. Newest first.
    @EntityGraph(attributePaths = "items")
    List<CardOrder> findByOrgIdOrderByCreatedAtDescIdDesc(UUID orgId);

    @EntityGraph(attributePaths = "items")
    List<CardOrder> findAllByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = "items")
    List<CardOrder> findByStatusOrderByCreatedAtDescIdDesc(CardOrderStatus status);

    @EntityGraph(attributePaths = "items")
    Optional<CardOrder> findWithItemsById(Long id);

    // Row lock until the transaction ends: a fulfil and a cancel of the same order run one after the other, so an
    // order is never fulfilled twice, or both fulfilled and cancelled.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CardOrder o where o.id = :id")
    Optional<CardOrder> findByIdForUpdate(@Param("id") Long id);
}
