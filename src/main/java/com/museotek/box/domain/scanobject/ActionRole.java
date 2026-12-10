package com.museotek.box.domain.scanobject;

/**
 * The types of an ACTION_ROLE scan object: cards whose behaviour is the same in every experience. EXIT always ends the
 * visit; RIGHT, WRONG and the answers A, B, C, D always mean that answer (a SCREEN question has up to four answers). A fixed list, because each one carries
 * behaviour.
 */
public enum ActionRole {
    EXIT,
    RIGHT,
    WRONG,
    A,
    B,
    C,
    D
}
