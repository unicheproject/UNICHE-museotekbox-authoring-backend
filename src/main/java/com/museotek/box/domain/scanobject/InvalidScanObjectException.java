package com.museotek.box.domain.scanobject;

/** A scan object that can't be saved: an unknown kind, or a type that doesn't fit its kind. Maps to 400. */
public class InvalidScanObjectException extends RuntimeException {
    public InvalidScanObjectException(String message) {
        super(message);
    }
}
