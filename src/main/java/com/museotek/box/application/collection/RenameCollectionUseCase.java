package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNameTakenException;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class RenameCollectionUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectCollectionRepository collectionRepository;
    private final CollectionRules rules;
    private final Clock clock;

    public RenameCollectionUseCase(OrgAccessGuard orgAccessGuard, ScanObjectCollectionRepository collectionRepository,
                                   CollectionRules rules, Clock clock) {
        this.orgAccessGuard = orgAccessGuard;
        this.collectionRepository = collectionRepository;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    public ScanObjectCollection execute(UUID orgId, Long collectionId, String name) {
        orgAccessGuard.requireAccess(orgId);

        ScanObjectCollection collection = collectionRepository.findByIdAndOrgId(collectionId, orgId)
                .orElseThrow(() -> new CollectionNotFoundException("No collection " + collectionId + " for org " + orgId));
        String checkedName = rules.requireName(name);
        // Another collection with this name; changing only the case of its own name is fine.
        if (collectionRepository.existsByOrgIdAndNameIgnoreCaseAndIdNot(orgId, checkedName, collectionId)) {
            throw new CollectionNameTakenException("A collection named " + checkedName + " already exists");
        }

        collection.setName(checkedName);
        collection.setUpdatedAt(Instant.now(clock));
        return collectionRepository.save(collection);
    }
}
