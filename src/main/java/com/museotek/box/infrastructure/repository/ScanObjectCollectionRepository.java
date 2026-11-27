package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.collection.ScanObjectCollection;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScanObjectCollectionRepository extends JpaRepository<ScanObjectCollection, Long> {

    // The card ids come in the same query, so a list of N collections isn't N+1 queries.
    @EntityGraph(attributePaths = "scanObjectIds")
    List<ScanObjectCollection> findByOrgIdOrderByNameAsc(UUID orgId);

    @EntityGraph(attributePaths = "scanObjectIds")
    Optional<ScanObjectCollection> findByIdAndOrgId(Long id, UUID orgId);

    boolean existsByIdAndOrgId(Long id, UUID orgId);

    boolean existsByOrgIdAndNameIgnoreCase(UUID orgId, String name);

    boolean existsByOrgIdAndNameIgnoreCaseAndIdNot(UUID orgId, String name, Long id);
}
