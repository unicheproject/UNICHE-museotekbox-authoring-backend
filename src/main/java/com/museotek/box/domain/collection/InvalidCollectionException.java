package com.museotek.box.domain.collection;

/** A collection that can't be saved: a blank or too long name, or cards that aren't the organisation's. Maps to 400. */
public class InvalidCollectionException extends RuntimeException {
    public InvalidCollectionException(String message) {
        super(message);
    }
}
