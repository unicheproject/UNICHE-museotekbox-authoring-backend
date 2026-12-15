package com.museotek.box.application.box;

/** Whether a display is connected to a Box right now. Kept by the player websockets, in memory. */
public interface DisplayPresence {

    boolean isDisplayConnected(Long boxId);
}
