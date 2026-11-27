package com.museotek.box.application.cardset;

/**
 * One item as the admin sends it, before it is checked. kind and colour are text, so an unknown value gets a clear
 * 400 INVALID_SET instead of a binding error.
 */
public record CardSetItemInput(String kind, String name, Integer quantity, String colour, String imageUrl, String modelRef) {
}
