package com.museotek.box.application.cardset;

import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.carddesign.CardDesignRules;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.cardset.InvalidCardSetException;

import java.util.List;

/** The checks a set must pass before it is saved, shared by create and update. Items: {@link CardDesignRules}. */
final class CardSetRules {

    static final int MAX_NAME_LENGTH = 255;
    static final int MAX_DESCRIPTION_LENGTH = 1000;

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
    static List<CardSetItem> requireItems(List<CardDesignInput> inputs) {
        return CardDesignRules.requireLines(inputs, InvalidCardSetException::new).stream()
                .map(line -> CardSetItem.of(line.design(), line.quantity()))
                .toList();
    }
}
