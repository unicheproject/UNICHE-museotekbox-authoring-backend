package com.museotek.box.application.collection;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.collection.ScanObjectCollection;
import com.museotek.box.infrastructure.repository.ScanObjectCollectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** The organisation's collections by name, each with its card ids. Any member of the organisation. */
@Service
public class ListCollectionsQuery {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectCollectionRepository collectionRepository;

    public ListCollectionsQuery(OrgAccessGuard orgAccessGuard, ScanObjectCollectionRepository collectionRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.collectionRepository = collectionRepository;
    }

    @Transactional(readOnly = true)
    public List<ScanObjectCollection> execute(UUID orgId) {
        orgAccessGuard.requireAccess(orgId);
        return collectionRepository.findByOrgIdOrderByNameAsc(orgId);
    }
}
