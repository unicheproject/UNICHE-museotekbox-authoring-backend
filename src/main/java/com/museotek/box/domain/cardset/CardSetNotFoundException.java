package com.museotek.box.domain.cardset;

/** No set with the given id exists. Maps to 404 in GlobalExceptionHandler. */
public class CardSetNotFoundException extends RuntimeException {
    public CardSetNotFoundException(String message) {
        super(message);
    }
}
