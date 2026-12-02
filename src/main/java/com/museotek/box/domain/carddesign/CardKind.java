package com.museotek.box.domain.carddesign;

/**
 * What a scan object is. Sets and orders take only the orderable kinds ({@link #isOrderable()}): a draft is digital,
 * and action roles aren't sold that way yet.
 */
public enum CardKind {
    COLOURED_CARD,
    PRINTED_IMAGE,
    THREE_D_PRINTED_OBJECT,
    ACTION_ROLE,
    DRAFT;

    public boolean isOrderable() {
        return this == COLOURED_CARD || this == PRINTED_IMAGE || this == THREE_D_PRINTED_OBJECT;
    }
}
