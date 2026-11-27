package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.scanobject.ScanObject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ScanObjectRepository extends JpaRepository<ScanObject, Long> {
    Optional<ScanObject> findByRfidTag(String rfidTag);

    List<ScanObject> findByOrgId(UUID orgId);

    Optional<ScanObject> findByIdAndOrgId(Long id, UUID orgId);

    boolean existsByScanObjectTypeId(Long scanObjectTypeId);

    // Which of these ids are cards of this organisation; the rest don't exist or belong to another one.
    @Query("select s.id from ScanObject s where s.orgId = :orgId and s.id in :ids")
    List<Long> findIdsByOrgIdAndIdIn(@Param("orgId") UUID orgId, @Param("ids") Set<Long> ids);

    // The organisation's cards that are in this collection.
    @Query("""
            select s from ScanObject s
            where s.orgId = :orgId
              and s.id in (select i from ScanObjectCollection c join c.scanObjectIds i
                           where c.id = :collectionId and c.orgId = :orgId)
            """)
    List<ScanObject> findByOrgIdAndCollectionId(@Param("orgId") UUID orgId, @Param("collectionId") Long collectionId);
}
