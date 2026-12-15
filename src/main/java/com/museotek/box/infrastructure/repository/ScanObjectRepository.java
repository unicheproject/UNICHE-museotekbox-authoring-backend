package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.scanobject.ScanObject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ScanObjectRepository extends JpaRepository<ScanObject, Long> {

    // How many physical pieces (every scan object but drafts) each of these organisations has; none is left out.
    @Query("""
            select s.orgId as orgId, count(s) as total from ScanObject s
            where s.orgId in :orgIds and s.kind <> com.museotek.box.domain.carddesign.CardKind.DRAFT
            group by s.orgId
            """)
    List<OrgCount> countPiecesByOrg(@Param("orgIds") Collection<UUID> orgIds);
    Optional<ScanObject> findByRfidTag(String rfidTag);

    // Which of these RFID tags a card (of any organisation) already has.
    @Query("select s.rfidTag from ScanObject s where s.rfidTag in :tags")
    List<String> findTakenRfidTags(@Param("tags") Set<String> tags);

    List<ScanObject> findByOrgId(UUID orgId);

    Optional<ScanObject> findByIdAndOrgId(Long id, UUID orgId);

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
