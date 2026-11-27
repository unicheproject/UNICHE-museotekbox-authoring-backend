package com.museotek.box.domain.cardset;

/** A set that can't be saved: bad name or description, no items, or an item with a wrong quantity or detail. Maps to 400. */
public class InvalidCardSetException extends RuntimeException {
    public InvalidCardSetException(String message) {
        super(message);
    }
}
