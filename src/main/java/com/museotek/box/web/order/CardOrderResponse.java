package com.museotek.box.web.order;

import com.museotek.box.domain.order.CardOrder;
import com.museotek.box.web.carddesign.CardLineResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

// collectionId: the collection made on fulfilment, holding the new cards; null before that or if it was deleted.
// setId, setName: the set ordered, for an order of a set (setId becomes null if the set is deleted); both null otherwise.
public record CardOrderResponse(
        Long id,
        UUID orgId,
        String status,
        String note,
        List<CardLineResponse> items,
        int totalCards,
        Instant createdAt,
        Instant fulfilledAt,
        Instant cancelledAt,
        Long collectionId,
        Long setId,
        String setName
) {

    public static CardOrderResponse from(CardOrder order) {
        return new CardOrderResponse(order.getId(), order.getOrgId(), order.getStatus().name(), order.getNote(),
                order.getItems().stream().map(item -> CardLineResponse.from(item.getDesign(), item.getQuantity())).toList(),
                order.totalCards(), order.getCreatedAt(), order.getFulfilledAt(), order.getCancelledAt(),
                order.getCollectionId(), order.getSetId(), order.getSetName());
    }
}
