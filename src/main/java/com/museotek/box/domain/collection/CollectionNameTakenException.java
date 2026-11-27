package com.museotek.box.domain.collection;

/** The organisation already has a collection with this name (ignoring case). Maps to 409 in GlobalExceptionHandler. */
public class CollectionNameTakenException extends RuntimeException {
    public CollectionNameTakenException(String message) {
        super(message);
    }
}
