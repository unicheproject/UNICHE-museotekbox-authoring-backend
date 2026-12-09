# The display page

As of 2026-12-04. How the CMS frontend opens a display for a Box and what the display page itself does.

A **display** is a TV or monitor next to one Box. It is a page of the CMS frontend, `/display/{orgId}/{boxId}`,
shown full screen in a browser. The Box runs the experience; the display only draws what the Box tells it, and
reports back when a scene is on screen or a video has ended.

## Addresses

The examples below use `{api}` for the backend root, including its context path. Locally that is
`http://localhost:8080/museotekbox`.

| What | Address | Login |
|---|---|---|
| CMS endpoints | `{api}/api/v1/...` | the user's Keycloak token, as usual |
| Display REST | `{api}/display/...` | `Authorization: Bearer <display token>` |
| Display websocket | `ws(s)://<backend host>/museotekbox/ws/display` | display token, in the first message |
| Media | `{api}` + a link from `mediaLinks` | none: the link is signed |

The websocket accepts only connections from the CMS's own address (its Origin). If the page runs on a new address,
the backend's `PLAYER_SOCKET_ALLOWED_ORIGINS` setting has to include it.

## 1. On the Box's page in the CMS

**"Open display" button (managers only).** It opens a new tab at `/display/{orgId}/{boxId}`. The new tab does the
rest (step 2).

**List of open displays** (any member can see it):

`GET /api/v1/organisations/{orgId}/boxes/{boxId}/display-sessions`

```json
[
  {
    "id": "3b0c…",
    "createdAt": "2026-11-20T09:12:00Z",
    "lastSeenAt": "2026-11-23T08:01:00Z",
    "expiresAt": "2026-12-23T08:01:00Z"
  }
]
```

Revoked and expired displays aren't listed. `lastSeenAt` is a good "last active" column: it changes at most once an
hour.

**"Revoke" per row (managers only):**

`DELETE /api/v1/organisations/{orgId}/boxes/{boxId}/display-sessions/{id}` → `204`. If that display is connected,
it is disconnected at once (it receives `session.revoked`, see below). `404 DISPLAY_SESSION_NOT_FOUND` if it was
already revoked.

## 2. Getting the token (display page, first time only)

The display page doesn't use the manager's login for anything except this one call. The manager can log out
afterwards, or the login can expire. The display keeps working.

1. Look in `localStorage` for this Box's token, for example under the key `museotek.display.{boxId}`. If one is
   there, go to step 3.
2. If not, call with the manager's login:

   `POST /api/v1/organisations/{orgId}/boxes/{boxId}/display-sessions` (no body) → `201`

   ```json
   { "id": "3b0c…", "token": "q9X…43 characters…", "createdAt": "…", "expiresAt": "…" }
   ```

   Save `token` in `localStorage`. **This is the only time the token is sent**: it can't be read again. A non-manager
   gets `403`.

The token stops working after 30 days without use (every use extends it), when a manager revokes it, or when the
Box is deleted.

Never put the token in a URL: URLs end up in logs.

## 3. Starting up (every page load)

1. **Idle screen data:** `GET {api}/display/idle` with `Authorization: Bearer <token>`

   ```json
   {
     "orgName": "Museum of Art",
     "boxId": 7,
     "boxName": "Hall A",
     "boxStatus": "ONLINE",
     "experiences": [
       {
         "projectId": "9d1e…",
         "name": "Art out of the box",
         "output": "DISPLAY",
         "startCard": { "kind": "COLOURED_CARD", "type": "RED" }
       }
     ]
   }
   ```

   This is what the idle screen shows: the Box's experiences, each with the card that starts it ("Place the red
   card to start"). `startCard` is the card's kind and type, the same as in the editor (see `frontend-cards.md`);
   there is no card name any more, so build the label from the kind and type. `startCard` can be `null`. `orgName` can be `null` for a display opened before
   2026-11-17; opening it again fills it.

   A `401 DISPLAY_TOKEN_INVALID` means the token no longer works: remove it from `localStorage` and show "This
   display was closed. Open it again from the Box's page in the CMS." Don't create a new token by yourself, even if
   the manager is still logged in in this browser: otherwise revoking would never stick.

2. **Websocket:** open `/ws/display` and, within 5 seconds, send:

   ```json
   { "v": 1, "type": "hello", "seq": 1, "sentAt": "2026-11-23T10:00:00Z", "payload": { "token": "q9X…" } }
   ```

   The backend answers, in this order:
   - `hello.ok` with `{ "sessionId", "boxId", "orgId" }`;
   - `box.presence` with `{ "online": true | false }`;
   - `state`, the Box's latest picture, if the backend has one.

## 4. Messages

Every message, in both directions, looks like this:

```json
{ "v": 1, "type": "state", "seq": 42, "sentAt": "2026-11-23T10:15:30Z", "payload": { } }
```

`seq` counts up from 1 on each connection. The backend reads only `type` and `payload` from the display.

### Received by the display

| type | payload | what to do |
|---|---|---|
| `hello.ok` | `{ sessionId, boxId, orgId }` | logged in |
| `state` | the picture to show (below) | draw it |
| `box.presence` | `{ online }` | `false`: keep the current picture, add a small "reconnecting" mark. `true`: remove it |
| `idle.changed` | `{}` | the Box's experiences or cards changed: call `GET /display/idle` again |
| `session.replaced` | `{}` | another display opened for this Box. Show "Opened on another screen". The connection then closes; don't reconnect |
| `session.revoked` | `{}` | a manager revoked this display, or the Box was deleted. Remove the token, show the "closed" message from step 3. Don't reconnect |
| `error` | `{ code, message, details, requestId }` | see "Errors" |

### `state`

A full snapshot: draw exactly this, forgetting the previous one.

```json
{
  "mode": "PLAYING",
  "session": { "id": "c0ffee…", "projectId": "9d1e…", "publishedVersion": 7, "name": "Art out of the box" },
  "scene": {
    "instance": 12,
    "sceneKey": "4",
    "blocks": [ { "blockKey": "9", "type": "VIDEO", "content": { "mediaId": "6f1c2a…" } } ]
  },
  "overlay": { "type": "REPLY", "color": "green", "text": "Correct!", "mediaId": null },
  "mediaLinks": { "6f1c2a…": "/display/media/6f1c2a…/content?session=…&expires=…&signature=…" }
}
```

- **`mode`**
  - `IDLE`: show the idle screen from step 3.
  - `PLAYING`: show `scene`, and `overlay` on top if there is one.
  - `PLAYING_ON_BOX`: a visitor is playing an experience that doesn't use the display. Show something like "In use"
    instead of the idle screen.
- **`scene.blocks`** are the blocks exactly as the editor saves them (same `type` and `content`). Draw `TEXT`,
  `IMAGE`, `ILLUSTRATION`, `VIDEO` and `SCREEN`. `AUDIO` and `BOX_VIDEO` are played by the Box: skip them.
- **`scene.instance`** goes up every time a scene starts, also when the same scene starts again. Restart media
  **only when `instance` changes**. A reply to a card arrives as a new `state` with the same `instance` and an
  `overlay`: the video underneath must keep playing.
- **`overlay`** is a reply to a card: a coloured message, sometimes with a picture (`mediaId`). `null` when there is
  none.
- **Media:** for every `mediaId` (in blocks and the overlay), take `mediaLinks[mediaId]` and put `{api}` in front of
  it: `<video src="{api}/display/media/…">`. Don't build media addresses yourself, and don't keep links between
  snapshots: each snapshot brings fresh ones. A link works for 12 hours.

### Sent by the display

Always copy `sessionId` from `state.session.id` and `instance` from `state.scene.instance`.

| type | payload | when |
|---|---|---|
| `scene.shown` | `{ "sessionId", "instance" }` | once per new `instance`, when the scene is on screen and its media can play |
| `video.ended` | `{ "sessionId", "instance", "blockKey" }` | a video block finished |
| `media.failed` | `{ "sessionId", "instance", "blockKey" }` | a file won't load (the `error` event of `<video>`/`<img>`). The Box can then move on instead of waiting |

The Box ignores reports about a scene that is already over, so sending one late does no harm. Send nothing else:
any other type gets `MESSAGE_NOT_ALLOWED`.

## 5. Staying connected

- The backend sends a websocket ping every 25 seconds; the browser answers by itself. Nothing to do in code.
- **When the connection closes:**
  - close code **1008**: don't reconnect. The close reason says why (`DISPLAY_TOKEN_INVALID`, `SESSION_REVOKED`,
    `SESSION_REPLACED`, `TOO_MANY_RECONNECTS`, `LOGIN_TIMEOUT`, `MALFORMED_MESSAGE`, `MESSAGE_NOT_ALLOWED`). For
    `TOO_MANY_RECONNECTS` you may try again after a minute.
  - **any other code** (network drop, backend restart, 4500 for a dead connection, 1011): reconnect after a few
    seconds, plus a random 0–5 seconds so not every display reconnects at once. Wait longer after each failed try,
    up to about 30 seconds. Keep the current picture on screen meanwhile.
- After reconnecting, start again from `hello` (step 3.2). The backend sends the latest `state` again. If it is the
  same `instance`, nothing restarts; after a backend restart a video may start from the beginning.
- More than 10 logins of the same display within a minute block it for a minute (`TOO_MANY_RECONNECTS`): that's
  why reconnects need the delay.

## 6. Media and the browser

- Browsers don't autoplay video with sound until someone has interacted with the page. On a museum PC, start the
  browser in kiosk mode with autoplay allowed (Chrome: `--kiosk --autoplay-policy=no-user-gesture-required`).
  Otherwise show a "Tap to start" button once after loading.
- A media link answers `403 MEDIA_LINK_INVALID` when it expired or the display was revoked, and `404
  MEDIA_NOT_FOUND` when the file isn't used on this Box. Either way, send `media.failed`; the next `state` brings
  fresh links.

## Errors

On the websocket an error is a message with `"type": "error"`:

```json
{ "v": 1, "type": "error", "seq": 3, "sentAt": "…",
  "payload": { "code": "MALFORMED_MESSAGE", "message": "…", "details": [], "requestId": "…" } }
```

Errors before login close the connection (1008). After login, `MALFORMED_MESSAGE` and `MESSAGE_NOT_ALLOWED` only
drop that one message: the connection stays open. Fix the message being sent; don't retry it.

`requestId` is what to give the backend developer when reporting a problem: it finds the connection in the log.

The full list of codes is in `docs/error-codes.md`, sections "Display API" and "Display and Box connections".
