package com.museotek.box.web.cardset;

import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.web.carddesign.CardLineResponse;

import java.time.Instant;
import java.util.List;

public record CardSetResponse(
        Long id,
        String name,
        String description,
        List<CardLineResponse> items,
        Instant createdAt,
        Instant updatedAt
) {

    public static CardSetResponse from(CardSet set) {
        return new CardSetResponse(set.getId(), set.getName(), set.getDescription(),
                set.getItems().stream().map(item -> CardLineResponse.from(item.getDesign(), item.getQuantity())).toList(),
                set.getCreatedAt(), set.getUpdatedAt());
    }
}
