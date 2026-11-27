package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNameTakenException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Any member of the organisation makes a collection, optionally with its first cards. */
@Service
public class CreateCollectionUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectCollectionRepository collectionRepository;
    private final CollectionRules rules;
    private final Clock clock;

    public CreateCollectionUseCase(OrgAccessGuard orgAccessGuard, ScanObjectCollectionRepository collectionRepository,
                                   CollectionRules rules, Clock clock) {
        this.orgAccessGuard = orgAccessGuard;
        this.collectionRepository = collectionRepository;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    public ScanObjectCollection execute(UUID orgId, String name, List<Long> scanObjectIds) {
        orgAccessGuard.requireAccess(orgId);

        String checkedName = rules.requireName(name);
        if (collectionRepository.existsByOrgIdAndNameIgnoreCase(orgId, checkedName)) {
            throw new CollectionNameTakenException("A collection named " + checkedName + " already exists");
        }

        Instant now = Instant.now(clock);
        ScanObjectCollection collection = new ScanObjectCollection();
        collection.setOrgId(orgId);
        collection.setName(checkedName);
        collection.setScanObjectIds(rules.requireOwnCards(orgId, scanObjectIds));
        collection.setCreatedAt(now);
        collection.setUpdatedAt(now);
        return collectionRepository.save(collection);
    }
}
