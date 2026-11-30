package com.museotek.box.domain.order;

public enum CardOrderStatus {
    /** Placed by a manager; can still be cancelled. */
    PENDING,
    /** A platform admin sent the cards; the organisation's cards and their collection exist. */
    FULFILLED,
    /** Cancelled while pending, by a manager or a platform admin. */
    CANCELLED
}
