package com.museotek.box.application.collection;

import com.museotek.box.domain.collection.InvalidCollectionException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The checks a collection's name and cards must pass, shared by create, rename and the card list. */
@Component
public class CollectionRules {

    static final int MAX_NAME_LENGTH = 255;
    // Far above any real collection, and far below the database driver's limit on one query's parameters.
    static final int MAX_CARDS = 5000;

    private final ScanObjectRepository scanObjectRepository;

    public CollectionRules(ScanObjectRepository scanObjectRepository) {
        this.scanObjectRepository = scanObjectRepository;
    }

    /** The name trimmed; blank or longer than 255 characters is refused. */
    public String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidCollectionException("A collection needs a name");
        }
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new InvalidCollectionException("A collection name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        return trimmed;
    }

    /**
     * The card ids without repeats, in the order sent. Every id must be a card of this organisation: an unknown id,
     * or another organisation's card, is refused with the ids at fault. Null means no cards.
     */
    public Set<Long> requireOwnCards(UUID orgId, List<Long> scanObjectIds) {
        Set<Long> ids = new LinkedHashSet<>();
        if (scanObjectIds == null) {
            return ids;
        }
        if (scanObjectIds.size() > MAX_CARDS) {
            throw new InvalidCollectionException("A collection can hold at most " + MAX_CARDS + " cards");
        }
        for (Long id : scanObjectIds) {
            if (id == null) {
                throw new InvalidCollectionException("A card id can't be empty");
            }
            ids.add(id);
        }
        if (ids.isEmpty()) {
            return ids;
        }

        Set<Long> missing = new LinkedHashSet<>(ids);
        missing.removeAll(new HashSet<>(scanObjectRepository.findIdsByOrgIdAndIdIn(orgId, ids)));
        if (!missing.isEmpty()) {
            throw new InvalidCollectionException("No cards " + missing + " in this organisation");
        }
        return ids;
    }
}
