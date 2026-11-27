package com.museotek.box.web.collection;

import com.museotek.box.domain.collection.ScanObjectCollection;

import java.time.Instant;
import java.util.List;

// scanObjectIds: the cards in it, so its size is the card count. The cards themselves: GET /scan-objects?collectionId=.
public record CollectionResponse(
        Long id,
        String name,
        List<Long> scanObjectIds,
        Instant createdAt,
        Instant updatedAt
) {

    public static CollectionResponse from(ScanObjectCollection collection) {
        return new CollectionResponse(collection.getId(), collection.getName(),
                List.copyOf(collection.getScanObjectIds()), collection.getCreatedAt(), collection.getUpdatedAt());
    }
}
