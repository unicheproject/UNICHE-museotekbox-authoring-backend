package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class GetCollectionQuery {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectCollectionRepository collectionRepository;

    public GetCollectionQuery(OrgAccessGuard orgAccessGuard, ScanObjectCollectionRepository collectionRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.collectionRepository = collectionRepository;
    }

    @Transactional(readOnly = true)
    public ScanObjectCollection execute(UUID orgId, Long collectionId) {
        orgAccessGuard.requireAccess(orgId);
        return collectionRepository.findByIdAndOrgId(collectionId, orgId)
                .orElseThrow(() -> new CollectionNotFoundException("No collection " + collectionId + " for org " + orgId));
    }
}
