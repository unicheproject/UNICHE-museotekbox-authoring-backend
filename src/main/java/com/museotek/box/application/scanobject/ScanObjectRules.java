package com.museotek.box.application.scanobject;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Binds a scan object's type to its kind:
 * <ul>
 *   <li>COLOURED_CARD: one of the colours (RED, GREEN...), stored in capitals;</li>
 *   <li>PRINTED_IMAGE, THREE_D_PRINTED_OBJECT: the image URL or model reference, and never a colour or an action
 *       role, which belong to those kinds only;</li>
 *   <li>ACTION_ROLE: one of the fixed cards (EXIT, RIGHT...), stored in capitals;</li>
 *   <li>DRAFT: no type.</li>
 * </ul>
 */
public final class ScanObjectRules {

    private static final int MAX_TYPE_LENGTH = 255;

    private ScanObjectRules() {
    }

    /**
     * What each kind's type must be, for the kinds list a client builds its form from. values is the closed list of
     * allowed types (the colours), or null when the type is free text.
     */
    public record KindRule(CardKind kind, boolean typeRequired, List<String> values, String description) {
    }

    /** Every kind with its type rule, in the order of {@link CardKind}. Kept next to {@link #requireType} on purpose. */
    public static List<KindRule> kinds() {
        return Arrays.stream(CardKind.values()).map(ScanObjectRules::rule).toList();
    }

    private static KindRule rule(CardKind kind) {
        return switch (kind) {
            case COLOURED_CARD -> new KindRule(kind, true, Arrays.stream(CardColour.values()).map(Enum::name).toList(),
                    "One of the colours");
            case PRINTED_IMAGE -> new KindRule(kind, true, null, "The image URL, at most " + MAX_TYPE_LENGTH + " characters, not a colour or an action role");
            case THREE_D_PRINTED_OBJECT -> new KindRule(kind, true, null,
                    "The model reference, at most " + MAX_TYPE_LENGTH + " characters, not a colour or an action role");
            case ACTION_ROLE -> new KindRule(kind, true, Arrays.stream(ActionRole.values()).map(Enum::name).toList(),
                    "One of the action roles, which behave the same in every experience");
            case DRAFT -> new KindRule(kind, false, null, "No type");
        };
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
                if (actionRole(trimmed) != null) {
                    throw new InvalidScanObjectException(trimmed + " is an action role, which only an ACTION_ROLE can be");
                }
                if (trimmed.length() > MAX_TYPE_LENGTH) {
                    throw new InvalidScanObjectException("The type can be at most " + MAX_TYPE_LENGTH + " characters");
                }
                yield trimmed;
            }
            case ACTION_ROLE -> {
                ActionRole card = actionRole(trimmed);
                if (card == null) {
                    throw new InvalidScanObjectException("An action role's type is one of " + Arrays.toString(ActionRole.values())
                            + (trimmed.isEmpty() ? "" : ", not " + trimmed));
                }
                yield card.name();
            }
            case DRAFT -> {
                if (!trimmed.isEmpty()) {
                    throw new InvalidScanObjectException("A DRAFT has no type");
                }
                yield null;
            }
        };
    }

    /**
     * A blank RFID tag means no tag: it becomes null, so the card counts as untagged and never reaches the Box.
     * Any other tag is trimmed, so " TAG-1" and "TAG-1" are the same tag.
     */
    public static String normaliseRfidTag(String rfidTag) {
        if (rfidTag == null || rfidTag.isBlank()) {
            return null;
        }
        return rfidTag.trim();
    }

    private static ActionRole actionRole(String value) {
        try {
            return ActionRole.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static CardColour colour(String value) {
        try {
            return CardColour.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
