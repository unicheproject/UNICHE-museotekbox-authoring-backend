package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Deletes a collection. Its cards stay; nothing else points at a collection, so nothing else changes. */
@Service
public class DeleteCollectionUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectCollectionRepository collectionRepository;

    public DeleteCollectionUseCase(OrgAccessGuard orgAccessGuard, ScanObjectCollectionRepository collectionRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.collectionRepository = collectionRepository;
    }

    @Transactional
    public void execute(UUID orgId, Long collectionId) {
        orgAccessGuard.requireAccess(orgId);
        ScanObjectCollection collection = collectionRepository.findByIdAndOrgId(collectionId, orgId)
                .orElseThrow(() -> new CollectionNotFoundException("No collection " + collectionId + " for org " + orgId));
        collectionRepository.delete(collection);
    }
}
