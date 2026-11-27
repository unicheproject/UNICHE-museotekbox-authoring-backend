package com.museotek.box.domain.collection;

/** No collection with the given id exists for the given org. Maps to 404 in GlobalExceptionHandler. */
public class CollectionNotFoundException extends RuntimeException {
    public CollectionNotFoundException(String message) {
        super(message);
    }
}
