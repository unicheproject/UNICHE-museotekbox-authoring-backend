package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Replaces a collection's cards with the list sent, as a checkbox picker saves it. An empty list empties it. */
@Service
public class SetCollectionCardsUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectCollectionRepository collectionRepository;
    private final CollectionRules rules;
    private final Clock clock;

    public SetCollectionCardsUseCase(OrgAccessGuard orgAccessGuard, ScanObjectCollectionRepository collectionRepository,
                                     CollectionRules rules, Clock clock) {
        this.orgAccessGuard = orgAccessGuard;
        this.collectionRepository = collectionRepository;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    public ScanObjectCollection execute(UUID orgId, Long collectionId, List<Long> scanObjectIds) {
        orgAccessGuard.requireAccess(orgId);

        ScanObjectCollection collection = collectionRepository.findByIdAndOrgId(collectionId, orgId)
                .orElseThrow(() -> new CollectionNotFoundException("No collection " + collectionId + " for org " + orgId));

        // Checked before anything changes, so a refused list leaves the collection as it was.
        Set<Long> ids = rules.requireOwnCards(orgId, scanObjectIds);
        collection.getScanObjectIds().clear();
        collection.getScanObjectIds().addAll(ids);
        collection.setUpdatedAt(Instant.now(clock));
        return collectionRepository.save(collection);
    }
}
