package com.museotek.box.application.carddesign;

import com.museotek.box.application.scanobject.ScanObjectRules;
import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Checks the lines of a set or an order. The caller passes how to build its own 400 exception, so a set says
 * INVALID_SET and an order INVALID_ORDER, with the same messages ("Item 2: unknown kind DRAFT").
 */
public final class CardDesignRules {

    public static final int MAX_LINES = 100;
    public static final int MAX_QUANTITY = 10_000;
    // Fulfilling creates one row per card, so an order stays a size one request can create. A set is held to the
    // same total, or it could never be ordered.
    public static final int MAX_ORDER_CARDS = 1000;
    private static final int MAX_TEXT_LENGTH = 255;
    private static final List<CardKind> ORDERABLE_KINDS =
            Arrays.stream(CardKind.values()).filter(CardKind::isOrderable).toList();

    private CardDesignRules() {
    }

    /** The lines, checked and in the order sent. At least one, at most 100. */
    public static List<CardDesignLine> requireLines(List<CardDesignInput> inputs, Function<String, RuntimeException> invalid) {
        if (inputs == null || inputs.isEmpty()) {
            throw invalid.apply("At least one item is needed");
        }
        if (inputs.size() > MAX_LINES) {
            throw invalid.apply("At most " + MAX_LINES + " items are allowed");
        }
        List<CardDesignLine> lines = new ArrayList<>();
        for (int i = 0; i < inputs.size(); i++) {
            lines.add(line(inputs.get(i), "Item " + (i + 1), invalid));
        }
        return lines;
    }

    private static CardDesignLine line(CardDesignInput input, String where, Function<String, RuntimeException> invalid) {
        if (input == null) {
            throw invalid.apply(where + " is empty");
        }
        CardDesign design = new CardDesign();
        design.setKind(kind(input.kind(), where, invalid));
        design.setName(text(input.name(), where + " needs a name", where + ": name", invalid));
        if (input.quantity() == null || input.quantity() < 1 || input.quantity() > MAX_QUANTITY) {
            throw invalid.apply(where + " needs a quantity from 1 to " + MAX_QUANTITY);
        }

        // Each kind has exactly its own detail, like the real cards; the others must be left out.
        boolean hasColour = input.colour() != null;
        boolean hasImage = input.imageUrl() != null;
        boolean hasModel = input.modelRef() != null;
        boolean hasRole = input.actionRole() != null;
        switch (design.getKind()) {
            case COLOURED_CARD -> {
                if (hasImage || hasModel || hasRole) {
                    throw invalid.apply(where + ": a coloured card has only a colour");
                }
                design.setColour(colour(input.colour(), where, invalid));
            }
            case PRINTED_IMAGE -> {
                if (hasColour || hasModel || hasRole) {
                    throw invalid.apply(where + ": a printed image has only an imageUrl");
                }
                design.setImageUrl(text(input.imageUrl(), where + " needs an imageUrl", where + ": imageUrl", invalid));
                requireCardType(CardKind.PRINTED_IMAGE, design.getImageUrl(), where, invalid);
            }
            case THREE_D_PRINTED_OBJECT -> {
                if (hasColour || hasImage || hasRole) {
                    throw invalid.apply(where + ": a 3D-printed object has only a modelRef");
                }
                design.setModelRef(text(input.modelRef(), where + " needs a modelRef", where + ": modelRef", invalid));
                requireCardType(CardKind.THREE_D_PRINTED_OBJECT, design.getModelRef(), where, invalid);
            }
            case ACTION_ROLE -> {
                if (hasColour || hasImage || hasModel) {
                    throw invalid.apply(where + ": an action role card has only an actionRole");
                }
                if (input.actionRole() == null || input.actionRole().isBlank()) {
                    throw invalid.apply(where + " needs an actionRole: " + Arrays.toString(ActionRole.values()));
                }
                requireCardType(CardKind.ACTION_ROLE, input.actionRole(), where, invalid);
                design.setActionRole(ActionRole.valueOf(input.actionRole().trim().toUpperCase(Locale.ROOT)));
            }
            case DRAFT -> throw new IllegalStateException("kind() lets orderable kinds only through");
        }
        return new CardDesignLine(design, input.quantity());
    }

    // The same rule as a card's own type (never a colour or an action role name), so every fulfilled card is one
    // that can be edited and used in an experience.
    private static void requireCardType(CardKind kind, String value, String where, Function<String, RuntimeException> invalid) {
        try {
            ScanObjectRules.requireType(kind, value);
        } catch (InvalidScanObjectException e) {
            throw invalid.apply(where + ": " + e.getMessage());
        }
    }

    private static CardKind kind(String kind, String where, Function<String, RuntimeException> invalid) {
        if (kind == null) {
            throw invalid.apply(where + " needs a kind: " + ORDERABLE_KINDS);
        }
        try {
            CardKind parsed = CardKind.valueOf(kind);
            if (parsed.isOrderable()) {
                return parsed;
            }
        } catch (IllegalArgumentException e) {
            // reported below
        }
        throw invalid.apply(where + ": unknown kind " + kind + ", expected one of " + ORDERABLE_KINDS);
    }

    private static CardColour colour(String colour, String where, Function<String, RuntimeException> invalid) {
        if (colour == null) {
            throw invalid.apply(where + " needs a colour: " + Arrays.toString(CardColour.values()));
        }
        try {
            return CardColour.valueOf(colour);
        } catch (IllegalArgumentException e) {
            throw invalid.apply(where + ": unknown colour " + colour + ", expected one of " + Arrays.toString(CardColour.values()));
        }
    }

    private static String text(String value, String missingMessage, String field, Function<String, RuntimeException> invalid) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw invalid.apply(missingMessage);
        }
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw invalid.apply(field + " can be at most " + MAX_TEXT_LENGTH + " characters");
        }
        return trimmed;
    }
}
