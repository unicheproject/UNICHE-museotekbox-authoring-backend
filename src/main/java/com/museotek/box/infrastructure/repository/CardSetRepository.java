package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.cardset.CardSet;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CardSetRepository extends JpaRepository<CardSet, Long> {

    // The items come in the same query, so a list of N sets isn't N+1 queries.
    @EntityGraph(attributePaths = "items")
    List<CardSet> findAllByOrderByNameAsc();

    @EntityGraph(attributePaths = "items")
    Optional<CardSet> findWithItemsById(Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
