package com.museotek.box.application.carddesign;

/**
 * One line as the caller sends it, for a set or an order, before it is checked. kind and colour are text, so an
 * unknown value gets a clear 400 with the line at fault instead of a binding error.
 */
public record CardDesignInput(String kind, String name, Integer quantity, String colour, String imageUrl, String modelRef,
                              String actionRole) {

    /** A line of any kind but ACTION_ROLE. */
    public CardDesignInput(String kind, String name, Integer quantity, String colour, String imageUrl, String modelRef) {
        this(kind, name, quantity, colour, imageUrl, modelRef, null);
    }
}
