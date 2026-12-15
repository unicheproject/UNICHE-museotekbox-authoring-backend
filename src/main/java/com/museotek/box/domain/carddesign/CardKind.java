package com.museotek.box.domain.carddesign;

/**
 * What a scan object is. Sets and orders take only the orderable kinds ({@link #isOrderable()}): every physical card,
 * action roles included; a draft is digital.
 */
public enum CardKind {
    COLOURED_CARD("Coloured card"),
    PRINTED_IMAGE("Printed image"),
    THREE_D_PRINTED_OBJECT("3D printed object"),
    ACTION_ROLE("Action role"),
    DRAFT("Draft");

    private final String label;

    CardKind(String label) {
        this.label = label;
    }

    /** The name people read, in English, e.g. "Coloured card". */
    public String label() {
        return label;
    }

    public boolean isOrderable() {
        return this != DRAFT;
    }
}
