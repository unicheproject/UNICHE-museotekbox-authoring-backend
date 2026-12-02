package com.museotek.box.application.player;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What an RFID tag stands for: the card's kind and type (COLOURED_CARD/RED, ACTION_ROLE/EXIT...), and, while rules
 * still use them, its card type. An ACTION_ROLE card may have no card type: its type alone says what it does.
 */
public record PlayerScanObject(
        String rfidTag,
        @Schema(deprecated = true, description = "Going away: match on kind and type instead") Long cardTypeId,
        String kind,
        String type) {
}
