package com.museotek.box.application.player;

import java.util.List;
import java.util.UUID;

/**
 * Everything a Box needs to run: itself, its experiences with their content and Box media, and which tag is which
 * kind of card. Plain values only, no entities, so the player package can hold and send it.
 */
public record PlayerBoxView(BoxSummary box, List<PlayerExperienceCopy> experiences, List<PlayerScanObject> scanObjects) {

    /** The Box itself. No serial number: it is private and nobody downstream needs it. */
    public record BoxSummary(Long id, UUID orgId, String name) {
    }

    public PlayerBoxView {
        experiences = List.copyOf(experiences);
        scanObjects = List.copyOf(scanObjects);
    }
}
