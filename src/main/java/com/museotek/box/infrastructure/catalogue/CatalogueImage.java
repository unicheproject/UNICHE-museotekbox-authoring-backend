package com.museotek.box.infrastructure.catalogue;

/** An image as Catalogue serves it: its bytes and content type (e.g. image/png). */
public record CatalogueImage(byte[] bytes, String contentType) {
}
