package com.museotek.box.domain.order;

/** An order that can't be placed: no items, a bad item, too many cards, or a too long note. Maps to 400. */
public class InvalidOrderException extends RuntimeException {
    public InvalidOrderException(String message) {
        super(message);
    }
}
