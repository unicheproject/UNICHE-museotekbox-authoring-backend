package com.museotek.box.application.player;

/** What an RFID tag stands for: the card's kind and type (COLOURED_CARD/RED, ACTION_ROLE/EXIT...), which rules match. */
public record PlayerScanObject(String rfidTag, String kind, String type) {
}
