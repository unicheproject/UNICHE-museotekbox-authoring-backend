# Cards: kinds and types

As of 2026-12-02. All paths start with `/api/v1`.

A card (scan object) is something a visitor places on the Box. Every card is described by two fields:

- **`kind`**: what the card is.
- **`type`**: which one of that kind it is.

| kind | type | Example |
|---|---|---|
| `COLOURED_CARD` | a colour: `RED`, `GREEN`, `YELLOW`, `WHITE` | `RED` |
| `PRINTED_IMAGE` | the image URL | `https://…/lion.png` |
| `THREE_D_PRINTED_OBJECT` | the model reference | `models/amphora.glb` |
| `ACTION_ROLE` | a card that does the same in every experience: `EXIT`, `RIGHT`, `WRONG`, `A`, `B`, `C`, `D` | `EXIT` |
| `DRAFT` | none (a card that isn't decided yet) | |

A card also has an `rfidTag`: the ID of the chip in the physical card. A card without a tag can't be
scanned, so the Box never sees it.

## The list of kinds

Build the kind picker and the type input from this call instead of hard-coding the table above:

```
GET /organisations/{orgId}/scan-objects/kinds
```

```json
[
  { "kind": "COLOURED_CARD", "type": { "required": true, "values": ["RED", "GREEN", "YELLOW", "WHITE"], "description": "One of the colours" } },
  { "kind": "PRINTED_IMAGE", "type": { "required": true, "description": "The image URL, at most 255 characters, not a colour or an action role" } },
  { "kind": "THREE_D_PRINTED_OBJECT", "type": { "required": true, "description": "The model reference, at most 255 characters, not a colour or an action role" } },
  { "kind": "ACTION_ROLE", "type": { "required": true, "values": ["EXIT", "RIGHT", "WRONG", "A", "B", "C", "D"], "description": "One of the action roles, which behave the same in every experience" } },
  { "kind": "DRAFT", "type": { "required": false, "description": "No type" } }
]
```

- **`values` present:** show a dropdown with exactly these values.
- **No `values`:** show a text field.
- **`required: false`:** hide the type field.

## Managing cards

| Call | Does |
|---|---|
| `GET /organisations/{orgId}/scan-objects` | all the organisation's cards (`?collectionId=` for one collection) |
| `GET /organisations/{orgId}/scan-objects/{id}` | one card |
| `POST /organisations/{orgId}/scan-objects` | add a card → `201` |
| `PUT /organisations/{orgId}/scan-objects/{id}` | replace a card's fields → `200` |
| `DELETE /organisations/{orgId}/scan-objects/{id}` | delete a card → `204` |

**Who may do what.** Managers and curators work with **drafts** only: they may add, change and delete `DRAFT`
cards. Real cards (every other kind) arrive through orders; adding, changing or deleting one is for platform
admins, because it changes what the organisation's Boxes recognise at once. Turning a draft into a real card
counts as adding one. Anyone in the organisation may still list and view all cards. In the card screen, offer
only `DRAFT` to managers and curators, and hide edit and delete on real cards.

The body of `POST` and `PUT` is the same:

```json
{ "kind": "COLOURED_CARD", "type": "red", "rfidTag": "04A2B91C" }
```

- `rfidTag` is optional. It is trimmed, and a blank one (`""`, `"  "`) means the card has no tag.
- `PUT` replaces every field, so send the whole card. The kind may change, for example a draft becoming a
  printed image. The card keeps its id and stays in its collections.
- Colours and action roles may be sent in any case. They come back in capitals (`"red"` → `"RED"`).

Every card in a response looks like this:

```json
{ "id": 12, "orgId": "09e95c2c-…", "kind": "COLOURED_CARD", "type": "RED", "rfidTag": "04A2B91C" }
```

### Errors

| Response | Means |
|---|---|
| `400 INVALID_SCAN_OBJECT` | the kind is unknown, or the type doesn't fit the kind. The `message` says which |
| `409 DUPLICATE_RFID_TAG` | another card already has this tag |
| `404 SCAN_OBJECT_NOT_FOUND` | no such card in this organisation |
| `403 FORBIDDEN` | not a platform admin, and the card is (or would become) a real card, not a draft |

A type that doesn't fit its kind is refused, for example:

- `COLOURED_CARD` with `PURPLE`: not one of the colours;
- `PRINTED_IMAGE` with `RED`: a colour only belongs on a coloured card;
- `PRINTED_IMAGE` with `EXIT`: an action role only belongs on an `ACTION_ROLE` card;
- `DRAFT` with any type.

Show the `message` next to the type field.

## Cards in an experience

A rule and a start card don't point at one particular card. They point at a **kind and type**, so every
card that matches works. `{ "kind": "COLOURED_CARD", "type": "RED" }` means "any red card": all ten red
cards of a set trigger it.

In `PUT /projects/{id}/experience`:

- a scene's start card: `"startCard": { "kind": "COLOURED_CARD", "type": "RED" }`
- a `SCAN` rule's card: `"trigger": { "type": "SCAN", "card": { "kind": "ACTION_ROLE", "type": "RIGHT" } }`

Leave `startCard` or `card` out while the curator hasn't chosen one. Publishing then lists it as a gap.

The same kind/type rules apply, so a save is refused (`400`) with a message such as
`rule '1' card: RIGHT is an action role, which only an ACTION_ROLE can be`. Two more are refused:

- a `DRAFT` card;
- a `card` on any trigger other than `SCAN`.

A card picker can offer:

- **the kinds and their values** from `GET …/scan-objects/kinds`, so the curator can choose a card the
  organisation doesn't own yet;
- **the cards the organisation has** from `GET …/scan-objects`, grouped by `kind` + `type`. Ten red cards
  are one choice: "Red card".

### What can't be published

Publishing (`POST /projects/{id}/publish`) is refused with `422 EXPERIENCE_NOT_READY` when:

- the start scene has no `startCard`;
- the start card is an `ACTION_ROLE` card (`EXIT`, `RIGHT`…), because those behave the same in every
  experience;
- a `SCAN` rule has no `card`;
- a rule waits for `ACTION_ROLE` `EXIT`, because the Exit card always ends the visit.

### Publish warnings

Publishing still works with these, but the response's `warnings` lists them. Show them to the curator:

- the organisation has no tagged `EXIT` card, so visitors can't leave a visit early;
- the experience uses a card that no tagged card matches yet (for example a `WHITE` start card when no
  white card has a tag), so nothing on a Box can trigger it.
