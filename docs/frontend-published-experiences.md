# Publishing an experience, and experiences with gaps

As of 2026-12-02. All paths start with `/api/v1`.

## Draft and published versions

An experience has a **draft**: what the curator saves with `PUT /projects/{id}/experience`. Boxes never play
the draft. They play the latest **published version**, a frozen copy made when a manager publishes.

| Call | Who | Does |
|---|---|---|
| `POST /projects/{id}/publish` | managers | copies the current draft as the next published version. Every Box the experience is on plays it from then on |
| `GET /projects/{id}/published` | anyone with access | which version Boxes play, and whether the draft has changed since |
| `PUT /organisations/{orgId}/boxes/{boxId}/projects/{id}` | managers | puts the experience on a Box. It must have been published at least once |
| `DELETE /organisations/{orgId}/boxes/{boxId}/projects/{id}` | managers | takes it off the Box |

Both `publish` and `published` answer with:

```json
{
  "version": 3,
  "docVersion": 12,
  "publishedAt": "2026-12-02T10:15:00Z",
  "hasUnpublishedChanges": false,
  "warnings": []
}
```

- `version`: the published version Boxes play.
- `hasUnpublishedChanges`: `true` when the draft was saved after the last publish. Show a "Publish
  changes" button then.
- `warnings`: things worth fixing that don't block publishing (see below).

Publishing a draft that hasn't changed since the last publish does nothing and returns the current version.

## What a gap is

A gap is a choice the curator hasn't made yet, or a card used where it can't work:

- the start scene (`isStart: true`) has no start card (`startCard`);
- the start card is an `ACTION_ROLE` card (`EXIT`, `RIGHT`…). Those behave the same in every experience,
  so they can't start one;
- an `IMAGE`, `ILLUSTRATION`, `VIDEO`, `AUDIO` or `BOX_VIDEO` block has no `mediaId` (a `SCREEN` block's file is
  optional: a question can be text only);
- a `SCAN` rule has no card (`trigger.card`);
- a rule waits for the `ACTION_ROLE` `EXIT` card, which always ends the visit instead;
- a `VIDEO_ENDED` rule is in a scene that plays no video. "Plays a video" means a `VIDEO` or `BOX_VIDEO`
  block, or a `SCREEN` block showing a video file;
- a `BOX_AUDIO` effect has no sound (`url`).

The editor's to-fix banner should check the same things.

## When gaps are refused

- **Saving** a draft with gaps is always allowed, even when the experience is on a Box. Boxes keep playing
  the last published version.
- **Publishing** a draft with gaps is refused with `422`, and the gaps are in `details`:

```json
{
  "code": "EXPERIENCE_NOT_READY",
  "message": "Experience 3f2a… has gaps and can't be published yet",
  "details": [
    "scene '1' (Welcome) is the start scene but has no start card",
    "block '4' has no file chosen"
  ],
  "requestId": "..."
}
```

Nothing is published, and Boxes keep playing the previous version.

## Warnings

A successful publish can still list `warnings`. They depend on the organisation's cards, so they can appear
or disappear without a new publish:

- the organisation has no tagged `EXIT` card, so visitors can't leave a visit early;
- the experience uses a card that no tagged card matches yet, for example
  `no card with an RFID tag is COLOURED_CARD/WHITE, so nothing on a Box can trigger it yet`.

Show them after publishing, and on the experience's publish panel (`GET /projects/{id}/published`).

## The start card on a Box

Visitors pick an experience by placing its start card on the Box. So two experiences on the same Box can't
start with the same card: the same kind and type, for example both `COLOURED_CARD` `RED`. You get
`409 START_CARD_IN_USE`, with a `message` naming the other experience or the Box, when:

- you put an experience on a Box where another one starts with the same card;
- you publish an experience whose new start card is already used by another experience on one of its Boxes;
- you restore a deleted experience, and meanwhile another experience with the same start card was put on one of its
  Boxes. Nothing is restored.

## Other responses

| Response | When | What the frontend should do |
|---|---|---|
| `422 EXPERIENCE_NOT_READY` | publish with gaps | show `details` as the list to fix |
| `409 START_CARD_IN_USE` | publish, put on a Box, or restore | show the `message`; the curator picks another start card or takes one experience off the Box |
| `422 EXPERIENCE_NOT_PUBLISHED` | put on a Box before the first publish | ask to publish first |
| `404 EXPERIENCE_NOT_PUBLISHED` | `GET /projects/{id}/published` before the first publish | show "not published yet" |
| `403` | publish, or put on / take off a Box, by someone who isn't a manager | hide these buttons for non-managers |

## What the frontend should do

1. **Show the publish state** in the editor: the published version, and "unpublished changes" when
   `hasUnpublishedChanges` is `true`.
2. **Before publishing**, check the to-fix banner. If it has anything, don't send the publish; ask the
   curator to fix the gaps first.
3. **If a publish still gets `422 EXPERIENCE_NOT_READY`**, show `details` as the list of things to fix. The
   backend's check is the final one, so handle this even if step 2 found nothing.
4. **After a publish, show the `warnings`**, if any.
