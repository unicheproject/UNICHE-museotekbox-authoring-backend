package com.museotek.box.domain.order;

/** The order was already fulfilled or cancelled, so it can't be fulfilled or cancelled now. Maps to 409. */
public class OrderNotPendingException extends RuntimeException {
    public OrderNotPendingException(String message) {
        super(message);
    }
}
