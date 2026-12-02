package com.museotek.box.domain.carddesign;

/**
 * What a scan object physically is. Sets and orders use the physical kinds only: a draft is digital, so it can't be
 * bundled or ordered ({@link #isPhysical()}).
 */
public enum CardKind {
    COLOURED_CARD,
    PRINTED_IMAGE,
    THREE_D_PRINTED_OBJECT,
    DRAFT;

    public boolean isPhysical() {
        return this != DRAFT;
    }
}
