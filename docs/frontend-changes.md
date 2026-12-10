# Changes for the frontend in the next release

As of 2026-12-09. All paths start with `/api/v1`. Sections 1–4, 7 and 8 are **breaking**: the old calls and
fields no longer exist. Sections 9–11 add new errors and limits that the frontend should handle; section 12 relaxes
two things; section 13 limits card changes to drafts. Each section links to the doc with the details.

## 1. Cards are now a kind and a type

Card types are gone. A card is described by its **kind** and **type**, for example
`{ "kind": "COLOURED_CARD", "type": "RED" }`.

| kind | type |
|---|---|
| `COLOURED_CARD` | `RED`, `GREEN`, `YELLOW` or `WHITE` |
| `PRINTED_IMAGE` | the image's URL |
| `THREE_D_PRINTED_OBJECT` | a model reference |
| `ACTION_ROLE` | `EXIT`, `RIGHT`, `WRONG`, `A`, `B`, `C` or `D` (cards with a fixed meaning, shared by all experiences) |
| `DRAFT` | empty (a card not decided yet) |

`GET /organisations/{orgId}/scan-objects/kinds` returns this table, so the frontend doesn't need to hard-code it.

**Card calls** (`/organisations/{orgId}/scan-objects`):

| Before | Now |
|---|---|
| `POST …/scan-objects/coloured-cards`, `/printed-images`, `/three-d-printed-objects`, `/drafts` | `POST …/scan-objects` with `{ "kind", "type", "rfidTag" }` |
| `PATCH …/scan-objects/{kind path}/{id}` | `PUT …/scan-objects/{id}` with the same body (replaces every field; the kind may change) |
| response `{ id, orgId, scanObjectTypeId, name, rfidTag, reusable, kind, colour, imageUrl, modelRef }` | response `{ id, orgId, kind, type, rfidTag }` |
| — | `GET …/scan-objects/kinds` (new) |

`GET` list, `GET …/{id}` and `DELETE …/{id}` are unchanged. A card no longer has a `name` or `reusable`.
A type that doesn't fit the kind gives `400 INVALID_SCAN_OBJECT`.

**Removed:** every `/organisations/{orgId}/scan-object-types` call (list, get, create, update, delete), and the
error codes `SCAN_OBJECT_TYPE_NOT_FOUND`, `SCAN_OBJECT_TYPE_IN_USE`, `EXIT_CARD_TYPE_TAKEN` and
`INVALID_SCAN_OBJECT_TYPE`. The Exit card is now the card `ACTION_ROLE` / `EXIT`, and the old "universal" cards are
the other `ACTION_ROLE` cards.

Details: `frontend-cards.md`.

## 2. Cards in an experience

In `GET` and `PUT /projects/{id}/experience`, a card is a kind and type instead of a card type id. It means "any
card of this kind and type".

| Where | Before | Now |
|---|---|---|
| scene | `"initCardTypeId": 12` | `"startCard": { "kind": "COLOURED_CARD", "type": "RED" }` |
| `SCAN` rule | `"trigger": { "type": "SCAN", "scanObjectTypeId": 31 }` | `"trigger": { "type": "SCAN", "card": { "kind": "ACTION_ROLE", "type": "RIGHT" } }` |

An `ACTION_ROLE` card can't be a start card, and no rule can wait for `ACTION_ROLE` / `EXIT` (the Exit card always
ends the visit). Both are gaps that block publishing.

Details: `experience-api-flow.md` ("Cards in an experience").

## 3. Publishing: gaps and warnings

Saving a draft is always allowed, gaps or not. `POST /projects/{id}/publish` refuses a draft with gaps
(`422 EXPERIENCE_NOT_READY`, the gaps in `details`). A new gap: a rule that can never run, because an earlier rule
in the same scene waits for the same card and runs whenever this one would (the Box only runs the first matching
rule). A successful publish can return `warnings` that don't block it:
- the organisation has no tagged `ACTION_ROLE` / `EXIT` card, so visitors can't end a visit;
- the experience uses a card (kind and type) that no tagged card in the organisation matches;
- new: a scene waits for both answer cards (A, B, C, D) and RIGHT/WRONG cards.

Show `details` as the list to fix, and the `warnings` after a publish.

Details: `frontend-published-experiences.md`.

## 4. Only platform admins can create or delete boxes, and create, change or delete templates

These now answer `403 FORBIDDEN` for anyone who isn't a platform admin, managers included:
- `POST /organisations/{orgId}/boxes` and `DELETE /organisations/{orgId}/boxes/{boxId}`
- `POST /organisations/{orgId}/templates`, `PATCH /organisations/{orgId}/templates/{templateId}` and
  `DELETE /organisations/{orgId}/templates/{templateId}`

Hide or disable these buttons unless `GET /me/authorization` returns `"platformAdmin": true`. Everything else on
boxes and templates (listing, getting a template, assigning experiences, Box keys, displays) works as before.

## 5. The display's idle screen

`GET /display/idle` returns each experience's start card as a kind and type:

| Before | Now |
|---|---|
| `"startCard": { "typeId": 12, "name": "Red star" }` | `"startCard": { "kind": "COLOURED_CARD", "type": "RED" }` |

There is no card name any more: build the label ("Place the red card to start") from the kind and type.

Details: `frontend-display-page.md`.

## 6. New: list organisations

`GET /organisations` returns the organisations the user can see, sorted by name, each as
`{ "id", "name", "slug", "status" }`:
- a platform admin gets **every** organisation (for the admin pages);
- anyone else gets only the organisations they belong to.

## 7. Ordering a set has a new URL

| Before | Now |
|---|---|
| `POST /organisations/{orgId}/sets/{setId}/order` | `POST /organisations/{orgId}/orders/from-set/{setId}` |

Same behaviour: managers only, no body, answers `201` with the new `PENDING` order (with `setId` and `setName`).
Errors: `404 SET_NOT_FOUND`, `400 INVALID_ORDER` if the set has more than 1000 cards.

## 8. Fulfilling an order takes the RFID tags

Cards now ship already tagged, so the platform admin sends every card's RFID tag when marking an order as sent.
`POST /orders/{orderId}/fulfil` needs a body (it had none before): one entry per order line, in the same order as
the order's `items`, each with one tag per card of that line.

```json
{ "items": [
  { "rfidTags": ["04A1B2C3", "04A1B2C4", "04A1B2C5"] },
  { "rfidTags": ["04D5E6F7"] }
] }
```

The new cards come out tagged, so they work on a Box straight away; the museum no longer scans them in.
Errors, and nothing is created:
- `400 INVALID_ORDER`: the number of lines or of tags on a line doesn't match the order, or a tag is blank, over 255
  characters or sent twice;
- `409 DUPLICATE_RFID_TAG`: a tag is already on a card (the message lists which);
- `409 ORDER_NOT_PENDING`: the order is already fulfilled or cancelled.

## 9. Restoring an experience can answer 409 START_CARD_IN_USE

While an experience is deleted, its start card doesn't count on its Boxes, so another experience with the same start
card may have been put on one of them meanwhile. `POST /projects/{id}/restore` now checks that first and answers
`409 START_CARD_IN_USE` (the `message` names the Box) instead of restoring. Nothing is restored. Show the `message`;
the curator takes one of the two experiences off that Box, or changes a start card, and restores again.

## 10. New error: 409 CONCURRENT_CHANGE

Any save can answer `409 CONCURRENT_CHANGE` when another request changed the same data at the same moment, for
example a double click that puts the same experience on a Box twice. Reload and let the user try again.

Two requests taking the same RFID tag, collection name, set name or serial number at the same moment get that check's
usual code instead (`DUPLICATE_RFID_TAG`, `COLLECTION_NAME_TAKEN`, `SET_NAME_TAKEN`, `DUPLICATE_SERIAL_NUMBER`).
Before, both cases were a `500`.

## 11. New limits

All of these answer `400`; before, some were a `500` and some were accepted.

| What | Limit | Error |
|---|---|---|
| scene, block and rule keys in an experience save | a positive whole number of at most 9 digits | `400 VALIDATION_ERROR` |
| a scene's name | at most 255 characters | `400 VALIDATION_ERROR` |
| the lists in an experience save (`variables`, `scenes`, `blocks`, `rules`) | no empty (`null`) entries | `400 VALIDATION_ERROR` |
| `position` of scenes, and of blocks and rules within a scene | 0 or more, no two the same (send 0, 1, 2… in the order shown) | `400 VALIDATION_ERROR` |
| `scanObjectIds` when creating a collection or setting its cards | at most 5000 | `400 INVALID_COLLECTION` |
| an order or set line's `imageUrl` / `modelRef` | not a colour or action role name (`red`, `EXIT`, `A`…), like a card's type | `400 INVALID_ORDER` / `400 INVALID_SET` |

A card's `rfidTag` is now trimmed, and a blank one (`""`, `"  "`) means the card has no tag. Before, a blank tag was
stored as it was: the card counted as tagged, and a second card with a blank tag got `409 DUPLICATE_RFID_TAG`.

## 12. A fourth answer card, and question screens without a file

- **New action role `D`.** A `SCREEN` question has up to four answers, so there are now four answer cards:
  `ACTION_ROLE` `A`, `B`, `C` and `D`. `GET …/scan-objects/kinds` already lists it; a card picker built from that
  list needs no change.
- **A `SCREEN` block's picture or video is optional when publishing.** A text-only question used to block publish
  (`422 EXPERIENCE_NOT_READY`, "has no file chosen"). Now it publishes. The other media blocks (`IMAGE`,
  `ILLUSTRATION`, `VIDEO`, `AUDIO`, `BOX_VIDEO`) still need their file.

## 13. Only drafts for managers and curators; action-role cards can be ordered

- **Cards.** Managers and curators may add, change and delete `DRAFT` cards only. Adding, changing or deleting
  any other card (or turning a draft into one) is for platform admins and answers `403 FORBIDDEN` otherwise.
  Reading cards is unchanged. Real cards arrive through orders.
- **Action-role cards in sets and orders.** A set or order line may now have kind `ACTION_ROLE`, with the new field
  `actionRole` (`EXIT`, `RIGHT`, `WRONG`, `A`, `B`, `C` or `D`, any case; comes back in capitals). Like the other
  kinds, it has only its own detail: no `colour`, `imageUrl` or `modelRef`. Order and set responses carry
  `actionRole` on every line (`null` for other kinds). Fulfilling such a line makes tagged `ACTION_ROLE` cards.

```json
{ "kind": "ACTION_ROLE", "name": "Exit cards", "quantity": 2, "actionRole": "EXIT" }
```
