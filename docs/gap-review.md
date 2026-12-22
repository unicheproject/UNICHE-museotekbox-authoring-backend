# Gap review

Date: 2026-12-09. Code reviewed: `main` at `cf23517`, plus the uncommitted RFID tag change (blank tag = no tag, tags
trimmed). Full test suite at that point: 694 tests, all green.

What this is: a read-only review of the whole backend, looking for bugs, missing checks, errors that end in a 500
instead of a clear 4xx, and behaviour that doesn't match the docs. Five areas: security, Box sync and devices,
experiences and publishing, orders/cards/media, and the changes since the last push. Every finding below was checked
against the code. Nothing was changed during the review.

Status values: **open**, **fixed** (with commit), **decided** (with the decision), **won't fix** (with the reason).

Overall: the code is in good shape. Every endpoint has its access check, validation is thorough, media storage is
safe, and the tests are dense. Most gaps are about two requests arriving at the same moment (a race), and unusual
input that ends in a 500.

---

## 1. Real bugs

### 1.1 Two saves with the same If-Match can both succeed — fixed in bcc5f8b
- Where: `SaveExperienceUseCase.java:95`.
- What happens: save reads the project's `docVersion` and compares it with the `If-Match` header, but without a row
  lock, and `Project` has no `@Version` column. Two saves sent at the same moment (two tabs, or a double-click) both
  pass the check.
- Result: both get 200 with the same ETag, and the stored experience is a mix of the two documents. If a publish runs
  between the two saves, the next publish sees "unchanged" and does nothing, so the Boxes keep playing an older copy.
- Fix: load the project with the existing `findByIdForUpdate` (a row lock), as publish already does.

### 1.2 Restoring a deleted experience skips the start-card check — fixed in bcc5f8b
- Where: `RestoreProjectUseCase`.
- Background: two experiences on the same Box must never share a start card, otherwise the Box can't tell which one a
  visitor picked. The check ignores deleted experiences.
- Scenario: experience P1 (start card RED) is on Box 7 and gets deleted. P2, also RED, is assigned to Box 7, which is
  allowed because P1 is deleted. P1 is restored. Box 7 now has two experiences with the RED start card.
- Fix: on restore, run the same start-card check as assign, and refuse the restore (or unassign it from that Box).

### 1.3 After a reconnect, the CMS shows a playing Box as playing nothing — fixed in bcc5f8b
- Where: `Connections.relayState` (around line 104), with `BoxPresenceUseCase.markOnline/markOffline`.
- What happens: going offline or online clears the Box's current project and scene in the database. The server only
  writes what the Box plays when it differs from the last state it got, and it keeps that last state across a
  reconnect. The Box sends the same state again after reconnecting, so nothing is written.
- Result: the CMS shows the Box online but playing nothing, until the scene changes (minutes, during a long video).
- Fix: forget the stored state when the Box disconnects, or always write the first state after login.

### 1.4 Orders and card sets accept card designs that the card rules reject — fixed in bcc5f8b
- Where: `CardDesignRules` (the PRINTED_IMAGE and THREE_D_PRINTED_OBJECT branches).
- What happens: a printed image's URL or a 3D object's model reference must never be a colour name or an action role
  name (`ScanObjectRules.requireType`). Orders and sets only check "not blank, at most 255 characters".
- Scenario: an order line `{kind: PRINTED_IMAGE, imageUrl: "red"}` is fulfilled. The new card can't be edited
  (`PUT` returns 400 even with its own values) and no experience can use it.
- Fix: run `ScanObjectRules.requireType` on imageUrl and modelRef in `CardDesignRules`.

---

## 2. Errors that end in a 500 instead of a 4xx

### 2.1 No handler for database constraint errors — fixed in 88df566
`GlobalExceptionHandler` has no handler for `DataIntegrityViolationException` (the database refusing a row because of
a unique or foreign key constraint). The app checks first and saves after, so when two requests arrive at the same
moment both pass the check and the second save fails with a 500. Cases found:
- the same RFID tag saved twice (scan object create/update, or fulfil);
- the same collection name or card set name created twice. During fulfil this rolls back the whole fulfilment;
- assigning the same experience to a Box twice (a double-click);
- the same new scene key in two saves (see 1.1).

Fix: one handler that answers 409 with a clear code. Optionally map the known constraint names to the existing codes
(`uk_scan_objects_rfid_tag` → `DUPLICATE_RFID_TAG`).

### 2.2 A very long numeric key gives a 500 — fixed in 88df566
- Where: `ExperienceDocumentValidator.java:45` (`KEY_PATTERN` has no length limit), `:600` and
  `SaveExperienceUseCase.java:330-335` (`Integer.parseInt`).
- Scenario: `sceneKey: "99999999999"` → `NumberFormatException` → 500. `"2147483647"` passes but then overflows the
  key counter.
- Fix: limit keys to 9 digits in `KEY_PATTERN`.

### 2.3 Malformed experience documents give a 500 — fixed in 88df566
- A scene name over 255 characters: `ExperienceWriteRequest` has `@NotBlank` but no `@Size(max = 255)`, and the column
  is `VARCHAR(255)`.
- A null element in a list (`scenes: [null]`, `variables: [null]`, `blocks: [null]`, `rules: [null]`): the lists are
  `@NotNull List<X>`, not `List<@NotNull X>`, so `toDocument()` throws a `NullPointerException`.

### 2.4 No limit on the number of card ids sent to a collection — fixed in 88df566
- Where: `CollectionController` request records, `CollectionRules.requireOwnCards`.
- Scenario: more than ~65,000 ids → one `IN (...)` query over PostgreSQL's parameter limit → 500.
- Fix: `@Size(max = ...)`, for example 1000 like orders.

---

## 3. Decisions needed

### 3.1 Who may change cards — decided and fixed (uncommitted, 2026-12-09)
Decision: managers and curators create, change and delete drafts only. Real cards come through orders; writing one
(including turning a draft into one, and permanent delete) is for platform admins. Action-role cards became orderable,
since museums could no longer make them by hand. Collections and media stay open to members.

### 3.2 Is a SCREEN block's file optional? — decided and fixed (uncommitted, 2026-12-09)
Decision: optional. A question is text plus answer cards; the file is decoration. Also added answer card `D`,
since a SCREEN has up to four answers but only `A`-`C` existed.

`BlockRepository.findMediaBlockKeysWithoutMedia` treats a SCREEN block without a file as a gap, so publish returns
422. `BlockType` and `docs/experience-api-flow.md` say the file is optional; `docs/frontend-published-experiences.md`
lists it as a gap. Example: a question screen with text answers only can't be published.

### 3.3 Duplicate positions — decided and fixed in 447b730
Decision: a position is 0 or more and unique among its siblings (scenes in the experience; blocks, and rules, within a
scene); the save check refuses anything else with 400. Order stays position alone.

Two rules (or scenes, or blocks) with the same `position` are accepted. The validator checks them in the document's
order, but the database returns them ordered by position only, with no tie-breaker, so the published order can differ.
The Box runs only the first matching rule, so a different order can change which rule runs. Options: reject duplicate
positions, or sort by position then key everywhere.

### 3.4 RFID tag letter case — open, needs the Box team
Tags are compared exactly, so `04a2b9c1` and `04A2B9C1` are two different cards. The Box matches scanned tags against
the synced list itself. Question for the Box team: what format does the reader report? If it is always upper-case hex,
convert tags to upper case in `ScanObjectRules.normaliseRfidTag`.

### 3.5 to 3.11: rules that clash with how a museum would use the tool — 3.5, 3.8, 3.10, 3.11 fixed (uncommitted, 2026-12-10), 3.6, 3.7, 3.9 open (found 2026-12-09)
Second pass, looking for rules that are stricter than real use needs, or two parts of the system that disagree.

- **3.5 A catch-all followed by another scan rule is refused, though the Box runs it fine.** Confirmed.
  `ExperienceDocumentValidator` (around line 262) refuses any `SCAN` or `SCAN_OTHER` rule after a `SCAN_OTHER` in
  the same scene ("can never run"), ignoring conditions. The Box contract (`box-device-api.md` §4 rules 3 and 4) says
  `SCAN` rules are always tried before `SCAN_OTHER` whatever their position, and the first rule whose conditions
  hold runs. So "wrong card, first try: try again" then "wrong card: the answer was B" is refused although it works.
  Fix: drop the error for `SCAN` after `SCAN_OTHER`; for `SCAN_OTHER` after `SCAN_OTHER`, refuse only when the
  earlier one's conditions are a subset of the later one's (same logic as the shadowed-rule gap).
  **Fixed (uncommitted, 2026-12-10):** the save error is gone. A catch-all that an earlier catch-all always beats
  is now a publish gap in `ExperienceGaps`, like a shadowed `SCAN` rule.
- **3.6 The 5-minute idle timeout counts only cards.** Box contract, "proposal, to agree". A guided presentation
  driven by timers or videos, or an 8-minute documentary, is cut off at 5 minutes, and a timer of 300 seconds or
  more can never fire. Needs the Box team: restart the idle clock on any rule firing, or warn on long timers.
- **3.7 `VIDEO_ENDED` after a Box video: nobody reports the end.** The publish check counts a `BOX_VIDEO` block as
  "the scene plays a video", but the docs say the display reports `VIDEO_ENDED`, and the display skips `BOX_VIDEO`
  (a Box-only experience has no display at all). Needs the Box team: document that the Box fires it for its own
  video, or stop counting `BOX_VIDEO` in `findSceneIdsWithVideo`.
- **3.8 A REPLY on a Box-only experience can be silent and still publish.** Confirmed. On BOX output a REPLY is only
  its sound, but a REPLY without `audio` publishes, while a `BOX_AUDIO` without a sound is a gap. Fix: on BOX output,
  a REPLY without `audio` or `boxVideo` is a gap.
  **Fixed as a warning (uncommitted, 2026-12-10):** a publish warning in `PublishWarnings`, not a gap, because what
  the Box can output (lights, its own screen) is still to agree with the Box team (`box-device-api.md` §4).
- **3.9 Output (DISPLAY or BOX) can never change.** Confirmed. A museum that buys a screen later must rebuild its
  Box-only experience by hand (there is no copy). Every save already runs the output checks, so allowing the change,
  at least BOX to DISPLAY, would just list what to fix ("REPLY needs a color").
- **3.10 A REPLY's colour is required but any text passes.** Confirmed. "banana" or "verde" saves and publishes, and
  the display can't draw it. Fix: a closed list (the card colours, any case).
  **Fixed (uncommitted, 2026-12-10):** a REPLY colour, when given, must be red, green, yellow or white in any case;
  anything else is a save error.
- **3.11 Audio files are limited to 20 MB.** Confirmed (`MEDIA_AUDIO_MAX_BYTES`). That is about 2 minutes of WAV;
  a 4-minute narration is refused while video gets 200 MB. Fix: raise to about 100 MB, or say "use MP3" in the error.
  **Fixed (uncommitted, 2026-12-10):** the error for a too-large audio file now says to save it as MP3 (20 MB of
  MP3 is about 20 minutes). The limit stays 20 MB; raise `MEDIA_AUDIO_MAX_BYTES` if WAV is really needed.

---

## 4. Smaller items

| # | Item | Where | Status |
|---|------|-------|--------|
| 4.1 | Scenes nobody can reach (no GO_TO / GO_TO_RANDOM leads there) publish without any notice. Fits as a non-blocking warning. | `PublishWarnings` | fixed (uncommitted, 2026-12-14): warned, following GO_TO / GO_TO_RANDOM from the start scene |
| 4.2 | A start card on a scene that isn't the start scene is accepted and stored, and can cause a confusing "no tagged card" warning. Reject it, or ignore it unless the scene is the start scene. | `ExperienceDocumentValidator`, `SaveExperienceUseCase.upsertScene` | fixed (uncommitted, 2026-12-14): save rejects it; the warning only looks at the start scene's card |
| 4.3 | Renaming a Box doesn't tell the Box or its display, so they show the old name until the next sync. One line: publish `BoxesNeedSyncEvent`. | `UpdateBoxUseCase.java:35` | fixed (uncommitted, 2026-12-11) |
| 4.4 | A card set can hold more cards than an order allows (1000), so it can never be ordered. Check the total when a set is saved. | `CardSetRules.requireItems` | fixed (uncommitted, 2026-12-11) |
| 4.5 | A failed media upload (disk full) leaves a partial file on disk with no row pointing at it. `Files.deleteIfExists(target)` in the catch block. | `LocalDiskMediaStorage.store` | fixed (uncommitted, 2026-12-11) |
| 4.6 | 8 queries are `@Transactional(readOnly = true)`, against `CLAUDE.md` §12: they hold a database connection while waiting for Catalogue. If Catalogue is slow, the connection pool can run dry. | `Get/ListCollection(s)Query`, `Get/ListOrgOrder(s)Query`, `GetOrderQuery`, `ListAllOrdersQuery`, `Get/ListCardSet(s)Query` | fixed (uncommitted, 2026-12-11) |
| 4.7 | Renaming a project in Catalogue doesn't reach the Boxes: republish sees the same `docVersion` and does nothing. Not checked where the device shows the name. | `PublishExperienceUseCase.java:91` | fixed (uncommitted, 2026-12-14): confirmed (Box list and display idle screen showed the name frozen at publish). Devices now show the project's current name (`PublishedExperience.currentName()`), and a rename through `UpdateProjectUseCase` tells the experience's Boxes to sync. A rename made directly in Catalogue shows at the Box's next sync. |
| 4.8 | Two assigns at the same moment of different experiences with the same start card can both pass the check. Lock the Box row in assign. | `AssignProjectToBoxUseCase.java:70-79` | fixed (uncommitted, 2026-12-14): confirmed, and publish had the same race. Assign locks the project row, then the Box row; publish locks the project row, then its Boxes in id order (`BoxRepository.lockById`, `lockIdsByAssignedProject`). Restore is not covered: its check runs before a Catalogue call, outside a transaction. |
| 4.9 | A Box closing and logging in again at the same moment can end up marked OFFLINE while connected. Small window. | `Connections.addBox/removeBox` | fixed (uncommitted, 2026-12-15): confirmed; the display side had the same race (the Box told "no display" while one is connected). One lock per Box in `Connections`: connecting and closing take turns. |
| 4.10 | A websocket that closes while its login is being checked can stay registered as connected. | `DeviceSocketHandler.java:173-188` | fixed (uncommitted, 2026-12-15): confirmed. The connection is marked closed first thing on close; `hello` checks the mark after registering and unregisters a connection that closed meanwhile. |
| 4.11 | The "rule never runs" publish check only catches exact condition subsets (`correct GTE 2` before `correct GTE 3` is not caught). Deliberate: it never blocks a rule wrongly. | `ExperienceGaps` | won't fix |

---

## 5. Missing tests

- ~~Fulfil with no request body → 400 (`OrderControllersTest`)~~: added (uncommitted, 2026-12-09).
- ~~Restore with a start card already used on the Box (`RestoreProjectUseCaseTest`)~~: added with 1.2.
- ~~A Box reconnecting with the same state (`BoxSocketHandlerTest`)~~: added with 1.3.
- ~~No web-level test for `ExperienceController` (If-Match, 409 with the current document, 400)~~: added as
  `ExperienceControllerTest` (uncommitted, 2026-12-09).
- ~~A SCREEN block without a file (`GapQueriesTest`), once 3.2 is decided~~: added with 3.2.

---

## 6. Stale docs

- `CLAUDE.md:229-230` (§12 open points) says card edits don't send `sync.required` yet. They do
  (`Connections.onCardsChanged`). — fixed (uncommitted, 2026-12-09)
- `docs/box-device-api.md` "Errors" says every error before login closes with 1008. An unexpected server error closes
  with 1011, which is right (the Box should retry); only the doc is wrong. — fixed (uncommitted, 2026-12-09)
- `docs/communication.md` "Still open" asked how the idle screen shows a start card's colour. Settled since cards are
  a kind and a type (the colour is the type). — removed (uncommitted, 2026-12-09)
- `DeleteCardSetUseCase` and `DeleteCollectionUseCase` Javadocs say nothing points at a set or collection. Orders do
  (`card_orders.set_id`, `card_orders.collection_id`, both set to empty on delete, which is fine). — fixed (uncommitted, 2026-12-11)

---

## 7. Checked and fine

- **Security:** every org- or project-scoped use case calls its access guard first; every lookup by id includes the org
  or project; collections accept only the org's own cards and experiences only the org's own media; device paths
  (`/box/**`, `/display/**`, `/ws/**`) have their own security, so user and device tokens don't cross over; revoking a
  display or replacing a Box key closes the socket after commit; display media links are signed (constant-time check,
  expiry, session re-checked); Swagger is off by default; actuator exposes only `health` and `info`.
- **Box sync:** only the latest published copy is sent, deleted experiences are left out, untagged and DRAFT cards are
  left out, media is limited to files the Box plays; publish, assign, unassign, delete, restore and card changes all
  trigger a sync; a replaced connection can't speak for the Box.
- **Experiences:** scene targets must exist, GO_TO_RANDOM needs two or more different scenes, keys are unique and
  checked against the project counter, variables and conditions are type-checked, exactly one start scene, media must
  belong to the org and be the right kind; publish takes a row lock and checks gaps and start cards.
- **Orders:** fulfil locks the order row, checks tag counts, duplicates (after trimming) and existing tags in one query,
  and saves everything in one transaction; cancel uses the same lock.
- **Media:** server-made file names, extension from a fixed list, paths kept inside the upload folder, type, size and
  first bytes checked before writing, delete refused while anything uses the file.
- **Deletes:** deleting a card removes it from collections; deleting a set or collection empties the link on orders.

---


🟢 ΦΑΣΗ 1: Εύκολα (για τις σελίδες που υπάρχουν ήδη) — ✅ ολοκληρώθηκε

1. ✅ Λίστα όλων των χρηστών
   → GET /users  { name, email, platformAdmin, organisations[{orgId, orgName, role}], status, lastSignInAt }

2. ✅ Στη λίστα οργανισμών να έρχονται και managers, ημερομηνία, πλήθη
   → GET /organisations  + managers[{name, email}], createdAt, boxes, pieces, experiences

3. ✅ Διόρθωση μελών οργανισμού: σωστός ρόλος (τώρα όλοι CURATOR), όνομα για όλους,
   status, τελευταία είσοδος, μόνο Museotek Box (τώρα και iGuide), πιο γρήγορο (τώρα 7–16 δευτ.)
   → GET /organisations/{id}/members

4. ✅ Στο κουτί: αν έχει οθόνη, και τι παίζει με όνομα
   → …/boxes  + hasDisplay, currentProject{id, name}

5. ✅ Στις εμπειρίες: αν είναι δημοσιευμένη, σε ποια κουτιά είναι, μόνο Museotek Box
   → GET /organisations/{id}/projects  + published, boxes[{id, name}]


🟡 ΦΑΣΗ 2: Ενέργειες (μέσω Catalogue/Keycloak) — ✅ ολοκληρώθηκε

6.  ✅ Νέος οργανισμός                 → POST /organisations  {name, slug}
7.  ✅ Αλλαγή ονόματος / status        → PATCH /organisations/{id} (μόνο όνομα· αντί για status: DELETE / restore)
8.  ✅ Προσθήκη / αφαίρεση manager     → POST / DELETE /organisations/{id}/managers
9.  ✅ Logo οργανισμού                 → passthrough του image του Catalogue

🔴 ΦΑΣΗ 3: Αποθήκη, κάρτες, sets (θέλει συζήτηση, αλλάζει τη βάση)

Ιδέα: η εταιρεία κρατάει κουτιά και κάρτες σε αποθήκη και τα δίνει σε μουσεία.

10. Αποθήκη κουτιών
    Σήμερα: κάθε κουτί πρέπει να ανήκει σε οργανισμό.
    Θέλουμε: κουτί χωρίς οργανισμό, και δώσε / μετέφερε / πάρε πίσω.
    → boxes.org_id nullable, POST /boxes, PUT /boxes/{id}/organisation, GET /boxes

11. ✅ Κατάλογος καρτών — υπάρχει ήδη: κάθε γραμμή set / παραγγελίας έχει σχέδιο με όνομα και εικόνα,
    και η κάρτα έχει kind + type. Όνομα στην κάρτα δεν χρειάζεται.
    Σήμερα: η κάρτα έχει μόνο kind, type, rfidTag, χωρίς όνομα.
    Θέλουμε: είδος με όνομα και εικόνα (π.χ. "Ρέπλικα Ακρόπολη").
    → GET / POST / PUT /card-designs

12. ❌ Κομμάτια στην αποθήκη — δεν χρειάζεται (δεν έχουμε αποθήκη)
    Σήμερα: κάθε κάρτα πρέπει να ανήκει σε οργανισμό, χωρίς αριθμό.
    Θέλουμε: "φτιάξε 10 κομμάτια" με RFID και αριθμό (#001), στην αποθήκη,
    και δώσε / πάρε πίσω.
    → scan_objects.org_id nullable, POST /card-designs/{id}/pieces,
    PUT /scan-objects/{id}/organisation, GET /scan-objects (με αναζήτηση RFID)

13. ✅ Sets — υπάρχει ήδη: sets {design, quantity}, παραγγελία από set, fulfil με RFID ανά γραμμή.
    Η κάρτα δεν χρειάζεται να ξέρει το set της (ένα σχέδιο μπορεί να είναι σε πολλά sets).
    Σήμερα: παραγγελία + fulfil φτιάχνει ΝΕΕΣ κάρτες χωρίς RFID. Η κάρτα δεν ξέρει
    από ποιο set ήρθε.
    Θέλουμε: set από είδη του καταλόγου, "Give set" από την αποθήκη (με κουτί αν θέλουμε),
    "Take back set", και η κάρτα να ξέρει το set της.
    → POST / PUT /sets {items: [{designId, quantity}]}, POST /sets/{id}/give,
    POST /given-sets/{id}/take-back, setId στην κάρτα
    ❓ Τι κάνουμε με το σημερινό order + fulfil;

14. Όλα τα σύνολα του Overview σε μία κλήση
    → GET /platform/summary

🔵 ΦΑΣΗ 4: Όσα δεν έγιναν λόγω Catalogue

Το Catalogue είναι δικό μας, οπότε τα κενά του τα διορθώνουμε εμείς, στο Catalogue.

Άτομα και ρόλοι (Catalogue)

15. Email προσκλήσεων
    Σήμερα: δεν στέλνεται email. Το Portal δείχνει ένα link που πρέπει να αντιγραφεί με το χέρι.
    → αποστολή email από το Catalogue όταν φτιάχνεται πρόσκληση (θέλει SMTP).

16. Αφαίρεση curator
    Σήμερα: τίποτα δεν διαγράφει ένα ProjectMembership. Αφαιρούνται μόνο οι managers.
    → Catalogue: DELETE για μέλος project. Μετά, passthrough σε εμάς.

17. Ακύρωση πρόσκλησης
    Σήμερα: το status REVOKED υπάρχει, αλλά τίποτα δεν το ορίζει.
    → Catalogue: endpoint που βάζει REVOKED. Μετά, passthrough σε εμάς.

18. Προσθήκη manager που δεν έχει μπει ακόμα
    Σήμερα: το Catalogue απαντά 404 μέχρι το άτομο να συνδεθεί μία φορά.
    → Catalogue: πρόσκληση manager με email, όπως για τους curators.

19. platformAdmin στο GET /users
    Σήμερα: πάντα null. Το Catalogue το λέει μόνο για τον χρήστη που κάνει την κλήση.
    → Catalogue: να το δίνει στη λίστα χρηστών. Ή σε εμάς: το κρατάμε στον πίνακα users
    σε κάθε κλήση (όπως το lastSeenAt), σωστό για όσους έχουν χρησιμοποιήσει το Museotek Box.

20. Ταχύτητα της λίστας μελών (#3)
    Σήμερα: δεν υπάρχει endpoint για τα μέλη ενός project. Τα μαζεύουμε από τις προσκλήσεις
    κάθε project, με έως 8 παράλληλες κλήσεις.
    → Catalogue: endpoint με τα μέλη όλων των projects ενός οργανισμού, σε μία κλήση.

Οργανισμοί

21. Το slug δεν αλλάζει μετά τη δημιουργία του οργανισμού.
    Είναι επιλογή του Catalogue, μένει όπως είναι.

22. Λάθος slug επιστρέφει 502 UPSTREAM_INVALID_RESPONSE αντί για σφάλμα επικύρωσης.
    Το Catalogue απαντά 400, αλλά εμείς δεν διαβάζουμε την απάντηση.
    → σε εμάς: ίδιος έλεγχος slug πριν την κλήση ([a-z0-9][a-z0-9-]{1,62}), ή να περνάμε το 400 του Catalogue.

23. Managers και πλήθη φαίνονται μόνο σε managers και platform admins (για τους άλλους null).
    Είναι αποδεκτό όπως είναι.

Projects

24. Projects που διαγράφονται εκτός του εργαλείου μας
    Σήμερα: δεν μπορούμε να φτιάξουμε την περιοδική εργασία που θα τα εντόπιζε.
    → Catalogue: GET /tools/{slug}/projects. Μετά, περιοδική εργασία σε εμάς.

Τα 15–18 μπλοκάρουν πραγματική χρήση. Τα 19, 20 και 24 αφορούν πληροφορίες που λείπουν ή ταχύτητα.
Τα 21–23 είναι ιδιαιτερότητες.
