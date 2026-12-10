# The Box and the backend

As of 2026-12-04. For the team building the Box. It covers how the Box logs in, downloads its experiences, talks to its
display through the backend, and runs an experience.

**Who does what:**
- **The Box** has the RFID reader. It downloads every experience assigned to it and runs all of them itself, rules and
  timers included. A visitor places a card; the Box decides what happens next.
- **The display** is a TV next to the Box: a browser page that only draws what the Box tells it and reports back
  (a scene is on screen, a video ended).
- **The backend** stores experiences and media, and passes messages between the Box and its display. It never runs
  an experience.

```
  Box ── REST: download experiences and media ──▶ backend
  Box ◀═════════ websocket /ws/box ═════════════▶ backend ◀═══ websocket ═══▶ display
```

## What changed since the 2026-11-23 version

Cards are no longer grouped into **card types** with ids. A card is now described by its **kind** and **type**,
for example `{ "kind": "COLOURED_CARD", "type": "RED" }`. A rule or start card names a kind and type, and **any**
card with that kind and type matches it.

| Before | Now |
|---|---|
| `GET /box/sync` → `cardTypes` list | removed |
| `scanObjects`: `{ "rfidTag", "cardTypeId" }` | `{ "rfidTag", "kind", "type" }` |
| experience `startCardTypeId: 12` | `startCard: { "kind", "type" }` |
| content `contentSchemaVersion: 1` | `contentSchemaVersion: 2` |
| scene `initCardTypeId: 12` | scene `startCard: { "kind", "type" }` |
| `SCAN` trigger `scanObjectTypeId: 31` | `SCAN` trigger `card: { "kind", "type" }` |
| answer cards `A`, `B`, `C` | also `D` (2026-12-09): `ACTION_ROLE` / `D` can appear in `scanObjects` and rules |
| Exit card = card type with `exit: true` | the card `ACTION_ROLE` / `EXIT` |
| shared cards = card types with `universal: true` | the `ACTION_ROLE` cards `RIGHT`, `WRONG`, `A`, `B`, `C`, `D` |

The websocket messages did not change. Sections 2, 3 and 4 below describe the new format.

## Addresses

`{api}` below is the backend root including its context path: `https://<host>/museotekbox` (locally
`http://localhost:8080/museotekbox`).

| What | Address |
|---|---|
| REST | `{api}/box/...` with `Authorization: Bearer <box key>` |
| Websocket | `wss://<host>/museotekbox/ws/box` (locally `ws://`) |

## 1. The Box key

A manager makes the key in the CMS, on the Box's page ("Make key"). The CMS shows it **once**: 16 characters in
groups of four, like `K7QM-3XRD-9FZT-2HWB`. The Box stores it and uses it for everything below.

- The key is short enough to type by hand. Case and dashes don't matter, and the letters I, L and O count as the
  digits 1, 1 and 0 (the key itself never contains I, L, O or U). So `k7qm3xrd9fzt2hwb` works as well.
- Send it the same way everywhere: `Authorization: Bearer K7QM-3XRD-9FZT-2HWB` on REST, and
  `"payload": { "key": "K7QM-3XRD-9FZT-2HWB" }` in the websocket `hello`. No spaces in the `Authorization` header:
  the header can't carry them. Simplest is to store the key exactly as the CMS shows it.
- How the key gets from the CMS onto the Box is up to you (typed in a setup page, a USB stick, a QR code…).
- The key is the Box's only login. The serial number is just a label.
- Never put the key in a URL: URLs end up in logs.
- The key stops working when a manager makes a new one, removes it (for example for a stolen Box) or deletes the
  Box. The Box then gets `401 BOX_KEY_INVALID` on REST and `BOX_KEY_INVALID` on the websocket. Stop retrying and
  show "needs a new key".

## 2. Downloading (REST)

### `GET /box/sync`

Everything the Box runs, apart from the files themselves. Call it at start, after every reconnect, and whenever
the backend sends `sync.required`.

```json
{
  "box": { "id": 7, "orgId": "5a1e…", "name": "Hall A" },
  "experiences": [
    {
      "projectId": "9d1e…",
      "name": "Art out of the box",
      "version": 7,
      "output": "DISPLAY",
      "startCard": { "kind": "COLOURED_CARD", "type": "RED" },
      "publishedAt": "2026-11-20T09:00:00Z",
      "content": { "contentSchemaVersion": 2, "output": "DISPLAY", "variables": [], "scenes": [] },
      "media": [
        { "id": "6f1c2a…", "kind": "AUDIO", "contentType": "audio/mpeg", "size": 482113, "sha256": "e3b0c4…" }
      ]
    }
  ],
  "scanObjects": [
    { "rfidTag": "04A2B9C1", "kind": "COLOURED_CARD", "type": "RED" },
    { "rfidTag": "04A2B9C2", "kind": "ACTION_ROLE", "type": "EXIT" },
    { "rfidTag": "04A2B9C3", "kind": "ACTION_ROLE", "type": "RIGHT" }
  ]
}
```

- **`experiences`**: the latest published version of each experience on this Box, with its whole content (section
  3). Replace your stored experiences with this list: one that is no longer listed was unassigned or deleted.
- **`output`**: `DISPLAY` needs the display; `BOX` runs on the Box alone.
- **`startCard`**: the kind and type of card that starts this experience. Two experiences on the same Box never
  share a start card.
- **`scanObjects`**: what each RFID tag is: its `kind` and `type`. Rules talk about kinds and types, never tags: look
  the tag up here first. A tag not in the list is unknown: ignore it. Only cards that have a tag are listed.

**Cards.** A card matches a start card or a `SCAN` rule when **both** its `kind` and its `type` are equal to the
rule's (compare them as text, exactly). The kinds:

| kind | type | |
|---|---|---|
| `COLOURED_CARD` | `RED`, `GREEN`, `YELLOW` or `WHITE` | a plain coloured card |
| `PRINTED_IMAGE` | the image's URL | a card with a printed picture |
| `THREE_D_PRINTED_OBJECT` | a model reference | a 3D-printed object with a tag |
| `ACTION_ROLE` | `EXIT`, `RIGHT`, `WRONG`, `A`, `B`, `C` or `D` | cards with a fixed meaning, shared by all experiences |

`ACTION_ROLE` / `EXIT` is the Exit card (rule 11 in section 4). The other `ACTION_ROLE` cards (Right, Wrong, answers
A/B/C/D) can be used by any experience; what they do depends only on the current scene's rules (rule 12). An
`ACTION_ROLE` card is never a start card.
- **`media`** (per experience) lists the files the Box plays itself: `AUDIO` and `BOX_VIDEO` blocks, and a rule's `audio`, `boxVideo`
  and `BOX_AUDIO` sound. Download the ones you don't have yet. Pictures and videos on the display are not in the
  list: the display fetches those from the tool itself. A file no listed experience uses any more can be deleted.
- If an experience's `contentSchemaVersion` is higher than the Box knows, the format changed in a way old Boxes
  can't read: keep your previous copy of that experience and report it.

### `GET /box/media/{mediaId}/content`

The file itself. A media file never changes (a new upload gets a new id), so a downloaded file can be kept forever.
Check it against `sha256` from the list (it can be `null` for a few old files). Range requests work, so large
videos can resume. `404 MEDIA_NOT_FOUND`: no experience on this Box uses it.

You never need the display's files (pictures, videos, question screens, a reply's picture). In a `state` you send
only their `mediaId`s; the tool gives the display signed links to load them itself.

## 3. The experience content

```json
{
  "contentSchemaVersion": 2,
  "output": "DISPLAY",
  "variables": [
    { "key": "correct", "kind": "NUMBER", "initial": "0" },
    { "key": "foundKey", "kind": "FLAG", "initial": "false" }
  ],
  "scenes": [
    {
      "sceneKey": "1", "name": "Welcome", "position": 0, "isStart": true,
      "startCard": { "kind": "COLOURED_CARD", "type": "RED" },
      "blocks": [
        { "blockKey": "1", "type": "TEXT", "position": 0, "content": { "text": "Welcome!" } },
        { "blockKey": "2", "type": "VIDEO", "position": 1, "content": { "mediaId": "6f1c2a…" } }
      ],
      "rules": [
        {
          "ruleKey": "1", "position": 0,
          "trigger": { "type": "SCAN", "card": { "kind": "ACTION_ROLE", "type": "RIGHT" }, "seconds": null },
          "conditions": [ { "type": "VAR_CMP", "variable": "correct", "op": "GTE", "value": "2" } ],
          "effects": [
            { "type": "ADD_NUMBER", "variable": "correct", "amount": 1 },
            { "type": "REPLY", "color": "green", "text": "Correct!" }
          ],
          "destination": { "type": "GO_TO", "targetSceneKey": "2", "targetSceneKeys": null }
        }
      ]
    }
  ]
}
```

All values are text unless shown otherwise. Scenes, blocks and rules come sorted by `position`.

**Blocks** (`content` is exactly what the editor saved):

| type | what | played by |
|---|---|---|
| `TEXT` | words | display |
| `IMAGE`, `ILLUSTRATION` | a picture (`mediaId`) | display |
| `VIDEO` | a video (`mediaId`) | display |
| `SCREEN` | a question with up to four answers, maybe a picture or video | display |
| `AUDIO` | a sound (`mediaId`) | Box |
| `BOX_VIDEO` | a video on the Box's own screen (`mediaId`) | Box |

**Rule triggers:**

| type | fires when |
|---|---|
| `SCAN` | a card with the `kind` and `type` of `card` is placed |
| `SCAN_OTHER` | a card is placed that no `SCAN` rule of this scene handled |
| `TIMER_ELAPSED` | `seconds` seconds after entering the scene |
| `VIDEO_ENDED` | the scene's video ended (reported by the display, see 5) |
| `SCENE_ENTERED` | the scene is entered |
| `SESSION_STARTED` | the visit starts (start scene only) |

**Conditions** (all must hold; an empty list means always):
- `VAR_CMP`: a `NUMBER` variable compared with `value` (a whole number) using `op`: `GTE`, `LTE`, `GT`, `LT`, `EQ`,
  `NEQ`.
- `FLAG_IS`: a `FLAG` variable equals `value` (`true`/`false`).

**Effects** (in the listed order):
- `REPLY`: a reply to the visitor: `color` (always), and maybe `text`, a picture `media`, a sound `audio`, a video
  `boxVideo` (all media ids).
- `BOX_SCREEN`: `text` on the Box's own screen.
- `BOX_AUDIO`: a sound from the Box; `url` holds a media id.
- `SET_NUMBER` (`variable`, `value`), `ADD_NUMBER` (`variable`, `amount`, may be negative), `SET_FLAG` (`variable`,
  `value`).

**Destinations:**
- `GO_TO`: go to `targetSceneKey`.
- `GO_TO_RANDOM`: go to one of `targetSceneKeys` (two or more), picked at random.
- `STAY`: stay in this scene.
- `END`: the visit ends.

## 4. Running an experience: proposed rules, to agree

These say how a Box follows an experience. They are a **proposal**: please review them with us before building.

1. **Idle.** The Box waits for the start card of one of its experiences. Any other card is ignored.
2. **Starting a visit.** Variables get their `initial` values. The visitor enters the start scene (`isStart`).
   `SESSION_STARTED` rules run first, then `SCENE_ENTERED` rules.
3. **Which rule runs.** For each event, look only at the current scene's rules with that trigger, in order. The
   **first** one whose conditions all hold runs; the others don't. One event runs at most one rule.
4. **SCAN before SCAN_OTHER.** A card first tries the scene's `SCAN` rules for its kind and type. `SCAN_OTHER` rules run only
   if no `SCAN` rule ran.
5. **Conditions** are checked once, before the rule's effects run. **Effects** run in their listed order.
6. **Destinations.** `GO_TO` leaves the scene (stops its timers, video and sounds) and enters the target, running its
   `SCENE_ENTERED` rules; `GO_TO` to the same scene enters it again. `GO_TO_RANDOM` is the same with a random
   target. `STAY` leaves nothing: no `SCENE_ENTERED`, timers keep running. `END` goes back to idle.
7. **Timers** start when the scene is entered, fire at most once per entry, and restart on re-entry.
8. **Loop guard.** After 20 scene changes with no card, timer or video in between, the visit ends (and the Box logs
   it).
9. **Idle timeout.** No card for 5 minutes ends the visit, so a visitor who walks away doesn't block the Box.
10. **One experience at a time.** Another experience's start card during a visit is ignored, unless the scene has a
    rule for that card (same kind and type). So is the current experience's own start card.
11. **Exit card** (`ACTION_ROLE` / `EXIT`) ends any visit in any scene, before the scene's rules are looked at. Ignored while
    idle.
12. **Shared cards** (`ACTION_ROLE` / `RIGHT`, `WRONG`, `A`, `B`, `C`, `D`) work in every experience; what they do depends only on the current
    scene's rules.
13. **Changes during a visit.** If a new version arrives (`sync.required`) while a visit runs, finish the visit on
    the old version and switch afterwards.

**Still to decide together:**
- What a card with no matching rule does: nothing, or a default "try another card" reply.
- What happens when the display drops during a video: `video.ended` never comes. Either the Box gives up after a
  while, or it treats `display.presence` with `connected: false` like the video ended.
- What the Box can output (sound, lights, its own screen), which decides how `REPLY`, `BOX_AUDIO`, `BOX_SCREEN`,
  `AUDIO` and `BOX_VIDEO` work in a `BOX` experience.

## 5. The websocket

### Logging in

Open `/ws/box` and, within 5 seconds, send:

```json
{ "v": 1, "type": "hello", "seq": 1, "sentAt": "2026-11-23T10:00:00Z", "payload": { "key": "<box key>" } }
```

Every message in both directions has this envelope. `seq` counts up from 1 on each connection. The backend reads only
`type` and `payload`.

The backend answers `hello.ok` with `{ "boxId", "orgId" }`, then `display.presence` with `{ "connected": true | false }`.
Then the Box **sends its current `state`**, every time it connects.

### What the Box sends: `state`

The only message the Box sends after `hello`. It is a full picture of what the display should show **now**. Send a
new one every time that picture changes.

```json
{
  "mode": "PLAYING",
  "session": { "id": "c0ffee…", "projectId": "9d1e…", "publishedVersion": 7, "name": "Art out of the box" },
  "scene": {
    "instance": 12,
    "sceneKey": "1",
    "blocks": [ { "blockKey": "2", "type": "VIDEO", "content": { "mediaId": "6f1c2a…" } } ]
  },
  "overlay": { "type": "REPLY", "color": "green", "text": "Correct!", "mediaId": null }
}
```

- **`mode`**: `IDLE` (no visit), `PLAYING` (a visit of a `DISPLAY` experience) or `PLAYING_ON_BOX` (a visit of a `BOX`
  experience; the display shows "in use"). For `IDLE`, `session`, `scene` and `overlay` can be left out.
- **`session.id`**: a new random id per visit, made by the Box.
- **`scene.instance`**: a number the Box raises **every time a scene is entered**, also when the same scene is
  entered again. The display restarts videos only when it changes.
- **`scene.blocks`**: the scene's blocks copied from the content as they are.
- **`overlay`**: the latest `REPLY`, or `null`. A reply in the same scene is a new `state` with the **same**
  `instance` and a new `overlay`, so the video underneath keeps playing.

The backend checks only `mode`. It keeps the latest `state`, so a display that reloads gets it at once, and passes it
to the display. For media it adds signed links itself; the Box only sends `mediaId`s.

### What the Box receives

| type | payload | what to do |
|---|---|---|
| `hello.ok` | `{ boxId, orgId }` | logged in; send `state` |
| `display.presence` | `{ connected }` | the display came or went |
| `scene.shown` | `{ sessionId, instance }` | the scene is on the display |
| `video.ended` | `{ sessionId, instance, blockKey }` | run the scene's `VIDEO_ENDED` rules |
| `media.failed` | `{ sessionId, instance, blockKey }` | a file wouldn't load on the display; don't wait for it |
| `sync.required` | `{}` | experiences or cards changed: call `GET /box/sync` (between visits, see rule 13) |
| `session.replaced` | `{}` | the same key logged in somewhere else; this connection closes |
| `session.revoked` | `{}` | the key stopped working; this connection closes |
| `error` | `{ code, message, details, requestId }` | see "Errors" |

**Ignore `scene.shown`, `video.ended` and `media.failed` whose `sessionId` or `instance` isn't the current one.**
A late report from a scene the visitor already left must do nothing.

### Staying connected

- The backend sends a websocket ping every 25 seconds. Answer it with a pong; most websocket libraries do this
  by themselves. A connection silent for 60 seconds is closed (code 4500).
- **After a close with code 1008, don't reconnect.** The close reason says why: `BOX_KEY_INVALID`,
  `SESSION_REVOKED`, `SESSION_REPLACED`, `LOGIN_TIMEOUT`, `MALFORMED_MESSAGE`, `MESSAGE_NOT_ALLOWED`,
  `TOO_MANY_RECONNECTS` (this one: try again after a minute).
- **After any other close** (network, backend restart): reconnect after a few seconds plus a random 0–5 seconds,
  waiting longer after each failed try (up to about 30 seconds). More than 10 logins within a minute block the Box
  for a minute.
- While disconnected, keep running a `BOX` experience as usual: it needs no network. A `DISPLAY` experience can't
  reach its display; what to do then is open (see 4).
- After reconnecting: `hello`, send `state`, call `GET /box/sync`.

## Errors

REST errors look like this, with the HTTP status:

```json
{ "code": "BOX_KEY_INVALID", "message": "…", "details": [], "requestId": "…" }
```

On the websocket an error is a message with `"type": "error"` and the same fields in `payload`. Before login every
error closes the connection: with 1008 for a refusal (don't reconnect), or with 1011 for `INTERNAL_ERROR`, an
unexpected error in the backend (reconnect as after any other close). After login, `MALFORMED_MESSAGE` (for example a `state` without a valid `mode`)
and `MESSAGE_NOT_ALLOWED` (anything but `state`) only drop that one message.

`requestId` is what to give the backend developer when reporting a problem: it finds the request or connection in
the log.

The full list of codes is in `docs/error-codes.md`, section "Display and Box connections".
