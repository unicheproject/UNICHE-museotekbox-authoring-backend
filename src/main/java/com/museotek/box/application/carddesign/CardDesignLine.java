package com.museotek.box.application.carddesign;

import com.museotek.box.domain.carddesign.CardDesign;

/** A checked line: the card design and how many of it. */
public record CardDesignLine(CardDesign design, int quantity) {
}
