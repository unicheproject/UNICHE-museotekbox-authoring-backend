package com.museotek.box.web.cardset;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;

import java.time.Instant;
import java.util.List;

public record CardSetResponse(
        Long id,
        String name,
        String description,
        List<Item> items,
        Instant createdAt,
        Instant updatedAt
) {

    // Only the detail of the item's own kind is sent; the other two are left out.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(String kind, String name, int quantity, String colour, String imageUrl, String modelRef) {

        static Item from(CardSetItem item) {
            return new Item(item.getKind().name(), item.getName(), item.getQuantity(),
                    item.getColour() == null ? null : item.getColour().name(), item.getImageUrl(), item.getModelRef());
        }
    }

    public static CardSetResponse from(CardSet set) {
        return new CardSetResponse(set.getId(), set.getName(), set.getDescription(),
                set.getItems().stream().map(Item::from).toList(), set.getCreatedAt(), set.getUpdatedAt());
    }
}
