# Error codes

Every error from the API has the same JSON body:

```json
{
  "code": "BOX_NOT_FOUND",
  "message": "No box 12 for org 3f2a…",
  "details": [],
  "requestId": "85b13f81-bc66-4ac8-a1d2-91f0568b4061"
}
```

- `code` is fixed and never changes. Decide what to show the user from `code`, not from `message`.
- `message` is English text for developers. It may change, so don't match on it.
- `details` is a list of strings. It is empty unless the code below says otherwise.
- `requestId` is also written in the backend log. Show it to the user on a 500, so they can report it.
  The same value comes back in the `X-Request-Id` response header.

There is one exception to this body: a stale save of the experience (409, see "Experience") returns
the current experience document instead.

## Login and access

- `UNAUTHENTICATED` (401): no access token, or the token is invalid or expired. Send the user to log in.
- `FORBIDDEN` (403): the user is logged in but may not do this. For example, an action only an
  organisation manager may do, or deleting someone else's comment.
- `NOT_FOUND` (404): the organisation or project does not exist, or the user has no access to it. The
  two cases are not told apart on purpose. Also returned for a URL that has no endpoint.

## Request format

- `VALIDATION_ERROR` (400): a field is missing, blank or too long, or the experience document is invalid.
  `details` lists each problem as `"field: reason"`.
- `MALFORMED_REQUEST` (400): the body is not valid JSON, or a value has the wrong type.
- `INVALID_PARAMETER` (400): a value in the URL or query string has the wrong type, e.g. an unknown
  `?type=` or a non-UUID id.
- `MISSING_HEADER` (400): a required header is missing, e.g. `If-Match` when saving the experience.
- Other request errors keep their HTTP status, with the status name as `code`, for example
  `METHOD_NOT_ALLOWED` (405: the path exists but not for this method) or `UNSUPPORTED_MEDIA_TYPE` (415: wrong
  `Content-Type`).

## Experience

- `EXPERIENCE_NOT_READY` (422): the experience can't be published yet. Saving a draft with gaps is
  allowed. `details` lists the gaps, e.g. a start scene without a start card, a video block
  without a video, an `ACTION_ROLE` card (`EXIT`, `RIGHT`…) as the start card, or a rule waiting for the
  `ACTION_ROLE` `EXIT` card.
- `START_CARD_IN_USE` (409): on assign, publish or restore, another experience on the same box already starts with
  this card (its latest published version). On restore, nothing is restored.
- `EXPERIENCE_NOT_PUBLISHED` (404): the experience has never been published (`GET /projects/{id}/published`).
  The same code with 422 when assigning a never-published experience to a box: publish it first.
- Stale save (409, no `code`): someone else saved the experience after you loaded it. The body is the
  current experience and the `ETag` header its version. Show it to the user and let them save again.

## Boxes

- `BOX_NOT_FOUND` (404): no such box in this organisation.
- `DUPLICATE_SERIAL_NUMBER` (409): another box already has this serial number.
- `PROJECT_NOT_IN_BOX_ORG` (422): the experience belongs to another organisation than the box.
- `DISPLAY_SESSION_NOT_FOUND` (404): no such display on this box, or it was already revoked.

## Scan objects

- `SCAN_OBJECT_NOT_FOUND` (404): no such scan object in this organisation.
- `DUPLICATE_RFID_TAG` (409): the RFID tag is already used, in this or any other organisation.
- `INVALID_SCAN_OBJECT` (400): the kind is unknown, or the type doesn't fit the kind (e.g. a printed image
  with the type `RED`). The message says which.

## Media

- `MEDIA_NOT_FOUND` (404): no such media item in this organisation.
- `MEDIA_IN_USE` (409): the item can't be deleted because an experience still uses it.
- `INVALID_MEDIA_NAME` (400): the name is blank or longer than 255 characters.
- `INVALID_UPLOAD` (400): no file was uploaded, the file is empty, or the request is not a valid multipart upload.
- `MEDIA_TOO_LARGE` (413): the file is over the size limit for its kind (image, audio or video).
- `UNSUPPORTED_MEDIA_TYPE` (415): the file type is not allowed, or the file's content doesn't match it.

## Comments

- `COMMENT_NOT_FOUND` (404): no such comment on this experience.
- `INVALID_COMMENT` (400): a reply to a reply (replies are one level deep), resolving or reopening a reply
  instead of a thread start, or an unknown `status` filter (expected `open`, `resolved` or `all`).
- `COMMENT_HAS_REPLIES` (409): a thread start can't be deleted by its author once it has replies.

## Templates

- `TEMPLATE_NOT_FOUND` (404): no such template, or it belongs to another organisation.
- `INVALID_TEMPLATE` (400): unknown type, blank or too long name, description over 1000 characters, or
  `defaults` not a JSON object or over 64 KB.
- `TEMPLATE_NOT_EDITABLE` (403): global templates can't be changed or deleted.

## Box API (`/box/**`)

Called by the Box with its Box key as `Authorization: Bearer <key>`. A manager makes the key in the CMS
(`POST /api/v1/organisations/{orgId}/boxes/{boxId}/key`); it is shown once.

- `BOX_KEY_INVALID` (401): no key, or it is unknown, was replaced by a newer key, or was removed. The Box needs a new
  key from the CMS. A user's login token and the serial number are refused here too.
- `MEDIA_NOT_FOUND` (404): no experience on this Box uses the media.

## Display API (`/display/**`)

Called by the display page with its display token as `Authorization: Bearer <token>`; media with a signed link
instead.

- `DISPLAY_TOKEN_INVALID` (401): no token, or it is unknown, revoked or expired, or its Box was deleted. The display
  has to be opened again from the CMS. A user's login token is refused here too.
- `MEDIA_LINK_INVALID` (403): the media link wasn't made by the tool, was changed, has expired (links last 12 hours,
  and a backend restart ends them all), or its display was revoked. Get a fresh link from the next message.
- `MEDIA_NOT_FOUND` (404): the media isn't used by any experience on the display's Box.

## Display and Box connections (websockets `/ws/display`, `/ws/box`)

On both websockets an error is a message with `"type": "error"` whose `payload` has the same fields as the HTTP error.
Its `requestId` is the connection's id in the backend log. "Closes" means the tool then closes the connection with
code 1008 and the error code as reason: don't reconnect after a 1008.

- `DISPLAY_TOKEN_INVALID` (display): the display token is unknown, revoked or expired, or its Box was deleted. Closes.
  The display has to be opened again from the CMS.
- `BOX_KEY_INVALID` (Box): the Box key is unknown, was replaced, or was removed. Closes. The Box needs a new key from
  the CMS.
- `TOO_MANY_RECONNECTS`: this display or Box logged in too often within a minute; try again in a minute. Closes.
- `LOGIN_TIMEOUT`: no `hello` within 5 seconds of connecting. Closes.
- `MALFORMED_MESSAGE`: not a JSON object with a text `type`, or `hello` without a text `payload.token` (display) or
  `payload.key` (Box), or a far too long one. Closes before login. After login: a Box `state` without a `payload`
  object whose `mode` is `IDLE`, `PLAYING` or `PLAYING_ON_BOX`, or a display report without a text `sessionId`, a
  whole-number `instance` and (for `video.ended`, `media.failed`) a text `blockKey`; the message is dropped and the
  connection stays open.
- `MESSAGE_NOT_ALLOWED`: a message type that isn't accepted at this point. Before login: anything but `hello`, and it
  closes. After login a Box sends only `state`, and a display only `scene.shown`, `video.ended` and `media.failed`;
  the connection stays open.
- `INTERNAL_ERROR`: an unexpected error in the backend. Closes (code 1011) before login.

Not errors, but the tool also ends a connection with these messages, closing with 1008 and the reason shown:
- `session.replaced` (`SESSION_REPLACED`): another connection for the same Box (another display, or the Box
  again) logged in; only the newest stays.
- `session.revoked` (`SESSION_REVOKED`): a manager revoked this display, replaced or removed this Box's key, or
  deleted the Box.

The tool pings every connection every 25 seconds (a websocket ping, which browsers and websocket libraries answer by
themselves) and closes one that hasn't answered for 60 seconds, with code 4500. Reconnect after that.

A message over 65536 characters closes the connection with code 1009.

## UNICHE Catalogue

Organisations, projects and permissions are checked with the UNICHE Catalogue. When it fails:

- `CONFLICT` (409): the Catalogue reported a conflict with the current state of a project or organisation.
- `UPSTREAM_VALIDATION_ERROR` (422): the Catalogue rejected the request as invalid.
- `UPSTREAM_TIMEOUT` (504): the Catalogue did not answer in time. Retrying later may work.
- `UPSTREAM_UNAVAILABLE` (503): the Catalogue can't be reached. Access can't be checked, so the request
  is refused.
- `UPSTREAM_INVALID_RESPONSE` (502): the Catalogue answered with something the backend can't use.

## Anything else

- `CONCURRENT_CHANGE` (409): another request changed the same data at the same moment (for example a double click
  that assigned the same experience twice). Reload and try again. Two requests taking the same RFID tag, collection
  name, set name or serial number at the same moment get that check's own code instead (`DUPLICATE_RFID_TAG`,
  `COLLECTION_NAME_TAKEN`, `SET_NAME_TAKEN`, `DUPLICATE_SERIAL_NUMBER`).
- `INTERNAL_ERROR` (500): an unexpected error in the backend. Show the `requestId` to the user.
