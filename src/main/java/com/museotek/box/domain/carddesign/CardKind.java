package com.museotek.box.domain.carddesign;

/**
 * What a scan object is. Sets and orders take only the orderable kinds ({@link #isOrderable()}): every physical card,
 * action roles included; a draft is digital.
 */
public enum CardKind {
    COLOURED_CARD,
    PRINTED_IMAGE,
    THREE_D_PRINTED_OBJECT,
    ACTION_ROLE,
    DRAFT;

    public boolean isOrderable() {
        return this != DRAFT;
    }
}
