package com.museotek.box.application.scanobject;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;

import java.util.Arrays;
import java.util.Locale;

/**
 * Binds a scan object's type to its kind:
 * <ul>
 *   <li>COLOURED_CARD: one of the colours (RED, GREEN...), stored in capitals;</li>
 *   <li>PRINTED_IMAGE, THREE_D_PRINTED_OBJECT: the image URL or model reference, and never a colour, which only a
 *       coloured card can be;</li>
 *   <li>DRAFT: no type.</li>
 * </ul>
 */
public final class ScanObjectRules {

    private static final int MAX_TYPE_LENGTH = 255;

    private ScanObjectRules() {
    }

    public static CardKind requireKind(String kind) {
        if (kind == null) {
            throw new InvalidScanObjectException("A kind is needed: " + Arrays.toString(CardKind.values()));
        }
        try {
            return CardKind.valueOf(kind);
        } catch (IllegalArgumentException e) {
            throw new InvalidScanObjectException("Unknown kind " + kind + ", expected one of " + Arrays.toString(CardKind.values()));
        }
    }

    /** The type to store for this kind: a colour in capitals, the trimmed text, or null for a draft. */
    public static String requireType(CardKind kind, String type) {
        String trimmed = type == null ? "" : type.trim();
        return switch (kind) {
            case COLOURED_CARD -> {
                CardColour colour = colour(trimmed);
                if (colour == null) {
                    throw new InvalidScanObjectException("A coloured card's type is one of " + Arrays.toString(CardColour.values())
                            + (trimmed.isEmpty() ? "" : ", not " + trimmed));
                }
                yield colour.name();
            }
            case PRINTED_IMAGE, THREE_D_PRINTED_OBJECT -> {
                if (trimmed.isEmpty()) {
                    throw new InvalidScanObjectException("A " + kind + " needs a type: its "
                            + (kind == CardKind.PRINTED_IMAGE ? "image URL" : "model reference"));
                }
                if (colour(trimmed) != null) {
                    throw new InvalidScanObjectException(trimmed + " is a colour, which only a COLOURED_CARD can have");
                }
                if (trimmed.length() > MAX_TYPE_LENGTH) {
                    throw new InvalidScanObjectException("The type can be at most " + MAX_TYPE_LENGTH + " characters");
                }
                yield trimmed;
            }
            case DRAFT -> {
                if (!trimmed.isEmpty()) {
                    throw new InvalidScanObjectException("A DRAFT has no type");
                }
                yield null;
            }
        };
    }

    private static CardColour colour(String value) {
        try {
            return CardColour.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
