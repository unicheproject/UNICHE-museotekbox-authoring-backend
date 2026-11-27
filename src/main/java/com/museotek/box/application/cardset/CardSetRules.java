package com.museotek.box.application.cardset;

import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.cardset.CardSetItemKind;
import com.museotek.box.domain.cardset.InvalidCardSetException;
import com.museotek.box.domain.scanobject.CardColour;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The checks a set must pass before it is saved, shared by create and update. */
final class CardSetRules {

    static final int MAX_NAME_LENGTH = 255;
    static final int MAX_DESCRIPTION_LENGTH = 1000;
    static final int MAX_ITEMS = 100;
    static final int MAX_QUANTITY = 10_000;

    private CardSetRules() {
    }

    /** The name trimmed; blank or longer than 255 characters is refused. */
    static String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidCardSetException("A set needs a name");
        }
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new InvalidCardSetException("A set name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        return trimmed;
    }

    /** The description trimmed; empty means none. */
    static String description(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String trimmed = description.trim();
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new InvalidCardSetException("A set description can be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        return trimmed;
    }

    /** The items, checked and in the order sent. A set needs at least one. */
    static List<CardSetItem> requireItems(List<CardSetItemInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new InvalidCardSetException("A set needs at least one item");
        }
        if (inputs.size() > MAX_ITEMS) {
            throw new InvalidCardSetException("A set can have at most " + MAX_ITEMS + " items");
        }
        List<CardSetItem> items = new ArrayList<>();
        for (int i = 0; i < inputs.size(); i++) {
            items.add(item(inputs.get(i), "Item " + (i + 1)));
        }
        return items;
    }

    private static CardSetItem item(CardSetItemInput input, String where) {
        if (input == null) {
            throw new InvalidCardSetException(where + " is empty");
        }
        CardSetItem item = new CardSetItem();
        item.setKind(kind(input.kind(), where));
        item.setName(required(input.name(), where + " needs a name", where + ": name"));
        if (input.quantity() == null || input.quantity() < 1 || input.quantity() > MAX_QUANTITY) {
            throw new InvalidCardSetException(where + " needs a quantity from 1 to " + MAX_QUANTITY);
        }
        item.setQuantity(input.quantity());

        // Each kind has exactly its own detail, like the real cards; the others must be left out.
        boolean hasColour = input.colour() != null;
        boolean hasImage = input.imageUrl() != null;
        boolean hasModel = input.modelRef() != null;
        switch (item.getKind()) {
            case COLOURED_CARD -> {
                if (hasImage || hasModel) {
                    throw new InvalidCardSetException(where + ": a coloured card has only a colour");
                }
                item.setColour(colour(input.colour(), where));
            }
            case PRINTED_IMAGE -> {
                if (hasColour || hasModel) {
                    throw new InvalidCardSetException(where + ": a printed image has only an imageUrl");
                }
                item.setImageUrl(required(input.imageUrl(), where + " needs an imageUrl", where + ": imageUrl"));
            }
            case THREE_D_PRINTED_OBJECT -> {
                if (hasColour || hasImage) {
                    throw new InvalidCardSetException(where + ": a 3D-printed object has only a modelRef");
                }
                item.setModelRef(required(input.modelRef(), where + " needs a modelRef", where + ": modelRef"));
            }
        }
        return item;
    }

    private static CardSetItemKind kind(String kind, String where) {
        if (kind == null) {
            throw new InvalidCardSetException(where + " needs a kind: " + Arrays.toString(CardSetItemKind.values()));
        }
        try {
            return CardSetItemKind.valueOf(kind);
        } catch (IllegalArgumentException e) {
            throw new InvalidCardSetException(where + ": unknown kind " + kind + ", expected one of "
                    + Arrays.toString(CardSetItemKind.values()));
        }
    }

    private static CardColour colour(String colour, String where) {
        if (colour == null) {
            throw new InvalidCardSetException(where + " needs a colour: " + Arrays.toString(CardColour.values()));
        }
        try {
            return CardColour.valueOf(colour);
        } catch (IllegalArgumentException e) {
            throw new InvalidCardSetException(where + ": unknown colour " + colour + ", expected one of "
                    + Arrays.toString(CardColour.values()));
        }
    }

    private static String required(String value, String missingMessage, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidCardSetException(missingMessage);
        }
        if (trimmed.length() > 255) {
            throw new InvalidCardSetException(field + " can be at most 255 characters");
        }
        return trimmed;
    }
}
