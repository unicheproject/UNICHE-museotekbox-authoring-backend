package com.museotek.box.player.socket;

import com.fasterxml.jackson.databind.JsonNode;
import com.museotek.box.application.box.BoxKeyChangedEvent;
import com.museotek.box.application.box.BoxesNeedSyncEvent;
import com.museotek.box.application.box.DisplayPresence;
import com.museotek.box.application.display.DisplaySessionsRevokedEvent;
import com.museotek.box.application.player.BoxPresenceUseCase;
import com.museotek.box.application.player.DisplayMediaLinks;
import com.museotek.box.application.player.PlayerBoxIdentity;
import com.museotek.box.application.player.PlayerDisplayView;
import com.museotek.box.application.scanobject.CardsChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who is connected for each Box: at most one Box connection and one display connection. A newer connection replaces
 * the older one (the newest wins). Keeps the two sides told about each other ({@code box.presence},
 * {@code display.presence}) and the Box's online status in the database, and relays between them: the Box's latest
 * {@code state} to its display (kept, so a display that connects later gets it at once), and the display's
 * {@code scene.shown}, {@code video.ended} and {@code media.failed} to the Box. In memory: only one copy of the app
 * runs.
 */
@Component
class Connections implements DisplayPresence {

    private static final Logger log = LoggerFactory.getLogger(Connections.class);

    private final Map<Long, DeviceConnection<PlayerDisplayView>> displays = new ConcurrentHashMap<>();
    private final Map<Long, DeviceConnection<PlayerBoxIdentity>> boxes = new ConcurrentHashMap<>();
    // The latest state of each Box. Kept when the Box drops, so a reloading display still shows the last picture.
    private final Map<Long, JsonNode> states = new ConcurrentHashMap<>();
    // One lock per Box. A connection opening and an older one closing for the same Box (or its display) take turns,
    // so the last presence written (the database status, the presence messages) matches who is really connected.
    private final Map<Long, Object> boxLocks = new ConcurrentHashMap<>();
    private final BoxPresenceUseCase presence;
    private final DisplayMediaLinks mediaLinks;

    Connections(BoxPresenceUseCase presence, DisplayMediaLinks mediaLinks) {
        this.presence = presence;
        this.mediaLinks = mediaLinks;
    }

    @Override
    public boolean isDisplayConnected(Long boxId) {
        return displays.containsKey(boxId);
    }

    void addDisplay(DeviceConnection<PlayerDisplayView> connection) {
        Long boxId = connection.device().boxId();
        synchronized (lockFor(boxId)) {
            DeviceConnection<PlayerDisplayView> previous = displays.put(boxId, connection);
            if (previous != null && previous != connection) {
                previous.withLogId(() -> {
                    log.info("Another display opened for box {}, closing this one", boxId);
                    previous.endWith(DeviceMessages.SESSION_REPLACED, "SESSION_REPLACED");
                });
            }
            connection.send(DeviceMessages.BOX_PRESENCE, DeviceMessages.boxPresence(boxes.containsKey(boxId)));
            JsonNode state = states.get(boxId);
            if (state != null) {
                connection.send(DeviceMessages.STATE, BoxState.forDisplay(state, connection.device().sessionId(), mediaLinks));
            }
            sendToBox(boxId, DeviceMessages.DISPLAY_PRESENCE, DeviceMessages.displayPresence(true));
        }
    }

    /** Forgets a display that closed, unless a newer one already took its Box. Safe to call twice. */
    void removeDisplay(DeviceConnection<PlayerDisplayView> connection) {
        Long boxId = connection.device().boxId();
        synchronized (lockFor(boxId)) {
            if (displays.remove(boxId, connection)) {
                sendToBox(boxId, DeviceMessages.DISPLAY_PRESENCE, DeviceMessages.displayPresence(false));
            }
        }
    }

    void addBox(DeviceConnection<PlayerBoxIdentity> connection) {
        Long boxId = connection.device().boxId();
        synchronized (lockFor(boxId)) {
            DeviceConnection<PlayerBoxIdentity> previous = boxes.put(boxId, connection);
            if (previous != null && previous != connection) {
                previous.withLogId(() -> {
                    log.info("Box {} connected again, closing its older connection", boxId);
                    previous.endWith(DeviceMessages.SESSION_REPLACED, "SESSION_REPLACED");
                });
            }
            presence.markOnline(boxId);
            // markOnline cleared what the Box plays in the database, so the Box's next state must be written down even
            // when it's the same as before the reconnect.
            states.remove(boxId);
            connection.send(DeviceMessages.DISPLAY_PRESENCE, DeviceMessages.displayPresence(displays.containsKey(boxId)));
            sendToDisplay(boxId, DeviceMessages.BOX_PRESENCE, DeviceMessages.boxPresence(true));
        }
    }

    /**
     * Forgets a Box connection that closed, unless a newer one already took over; then the Box is offline. Safe to
     * call twice.
     */
    void removeBox(DeviceConnection<PlayerBoxIdentity> connection) {
        Long boxId = connection.device().boxId();
        synchronized (lockFor(boxId)) {
            if (boxes.remove(boxId, connection)) {
                presence.markOffline(boxId);
                sendToDisplay(boxId, DeviceMessages.BOX_PRESENCE, DeviceMessages.boxPresence(false));
            }
        }
    }

    private Object lockFor(Long boxId) {
        return boxLocks.computeIfAbsent(boxId, id -> new Object());
    }

    /** The Box's new snapshot: kept, passed on to its display, and what it plays written down when that changed. */
    void relayState(DeviceConnection<PlayerBoxIdentity> connection, JsonNode state) {
        Long boxId = connection.device().boxId();
        if (boxes.get(boxId) != connection) {
            return; // A replaced connection that hasn't closed yet: the newer one speaks for the Box.
        }
        BoxState.Playing before = BoxState.playing(states.put(boxId, state));
        BoxState.Playing now = BoxState.playing(state);
        if (!now.equals(before)) {
            presence.reportPlaying(boxId, now.projectId(), now.sceneKey());
        }
        DeviceConnection<PlayerDisplayView> display = displays.get(boxId);
        if (display != null) {
            display.send(DeviceMessages.STATE, BoxState.forDisplay(state, display.device().sessionId(), mediaLinks));
        }
    }

    /** A display's message for its Box. Dropped when the Box isn't connected: it resends its state when it is. */
    void relayToBox(DeviceConnection<PlayerDisplayView> connection, String type, JsonNode payload) {
        Long boxId = connection.device().boxId();
        if (displays.get(boxId) == connection) {
            sendToBox(boxId, type, payload);
        }
    }

    // After the commit only: a revoke that rolls back must not close anything.
    @TransactionalEventListener
    public void onDisplaySessionsRevoked(DisplaySessionsRevokedEvent event) {
        Set<UUID> revoked = new HashSet<>(event.sessionIds());
        for (DeviceConnection<PlayerDisplayView> connection : displays.values()) {
            if (revoked.contains(connection.device().sessionId())) {
                removeDisplay(connection);
                connection.withLogId(() -> {
                    log.info("Display {} was revoked, closing its connection", connection.device().sessionId());
                    connection.endWith(DeviceMessages.SESSION_REVOKED, "SESSION_REVOKED");
                });
            }
        }
    }

    @TransactionalEventListener
    public void onBoxKeyChanged(BoxKeyChangedEvent event) {
        DeviceConnection<PlayerBoxIdentity> connection = boxes.get(event.boxId());
        states.remove(event.boxId());
        if (connection == null) {
            return;
        }
        removeBox(connection);
        connection.withLogId(() -> {
            log.info("The key of box {} was replaced or removed, closing its connection", event.boxId());
            connection.endWith(DeviceMessages.SESSION_REVOKED, "SESSION_REVOKED");
        });
    }

    // fallbackExecution: deleting and restoring an experience publish this outside a transaction.
    @TransactionalEventListener(fallbackExecution = true)
    public void onBoxesNeedSync(BoxesNeedSyncEvent event) {
        for (Long boxId : event.boxIds()) {
            sendToBox(boxId, DeviceMessages.SYNC_REQUIRED, Map.of());
            sendToDisplay(boxId, DeviceMessages.IDLE_CHANGED, Map.of());
        }
    }

    // Every Box of the org gets all the org's cards, so all of them sync. Its display too: start card names may change.
    // fallbackExecution: most card edits save outside a transaction of their own.
    @TransactionalEventListener(fallbackExecution = true)
    public void onCardsChanged(CardsChangedEvent event) {
        for (DeviceConnection<PlayerBoxIdentity> connection : boxes.values()) {
            if (connection.device().orgId().equals(event.orgId())) {
                connection.send(DeviceMessages.SYNC_REQUIRED, Map.of());
            }
        }
        for (DeviceConnection<PlayerDisplayView> connection : displays.values()) {
            if (connection.device().orgId().equals(event.orgId())) {
                connection.send(DeviceMessages.IDLE_CHANGED, Map.of());
            }
        }
    }

    // Nothing is connected right after startup, whatever the table says from before a restart or crash.
    @EventListener(ApplicationReadyEvent.class)
    public void resetPresence() {
        int boxCount = presence.markAllOffline();
        if (boxCount > 0) {
            log.info("Marked {} boxes offline at startup", boxCount);
        }
    }

    private void sendToBox(Long boxId, String type, Object payload) {
        DeviceConnection<PlayerBoxIdentity> connection = boxes.get(boxId);
        if (connection != null) {
            connection.send(type, payload);
        }
    }

    private void sendToDisplay(Long boxId, String type, Object payload) {
        DeviceConnection<PlayerDisplayView> connection = displays.get(boxId);
        if (connection != null) {
            connection.send(type, payload);
        }
    }
}
