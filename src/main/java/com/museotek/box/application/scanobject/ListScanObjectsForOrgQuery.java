package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ListScanObjectsForOrgQuery {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectRepository scanObjectRepository;
    private final ScanObjectCollectionRepository collectionRepository;

    public ListScanObjectsForOrgQuery(OrgAccessGuard orgAccessGuard, ScanObjectRepository scanObjectRepository,
                                      ScanObjectCollectionRepository collectionRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.scanObjectRepository = scanObjectRepository;
        this.collectionRepository = collectionRepository;
    }

    /** All the organisation's cards, or only those in one of its collections (404 if it has no such collection). */
    public List<ScanObject> execute(UUID orgId, Long collectionId) {
        orgAccessGuard.requireAccess(orgId);
        if (collectionId == null) {
            return scanObjectRepository.findByOrgId(orgId);
        }
        if (!collectionRepository.existsByIdAndOrgId(collectionId, orgId)) {
            throw new CollectionNotFoundException("No collection " + collectionId + " for org " + orgId);
        }
        return scanObjectRepository.findByOrgIdAndCollectionId(orgId, collectionId);
    }
}
