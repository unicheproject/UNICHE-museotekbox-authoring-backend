package com.museotek.box.domain.cardset;

/** Another set already has this name (ignoring case). Maps to 409 in GlobalExceptionHandler. */
public class CardSetNameTakenException extends RuntimeException {
    public CardSetNameTakenException(String message) {
        super(message);
    }
}
