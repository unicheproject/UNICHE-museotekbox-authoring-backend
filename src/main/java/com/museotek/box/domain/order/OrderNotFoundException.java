package com.museotek.box.domain.order;

/** No such order, or it belongs to another organisation. Maps to 404 in GlobalExceptionHandler. */
public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException(String message) {
        super(message);
    }
}
