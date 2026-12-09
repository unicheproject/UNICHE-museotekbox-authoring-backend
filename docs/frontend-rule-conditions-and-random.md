# Rules: several conditions, and a random next scene

As of 2026-10-27. All paths start with `/api/v1`. Both changes are in the rules of the experience
document, saved with `PUT /projects/{id}/experience` and read with `GET /projects/{id}/experience`.

## Several conditions (AND)

A rule's `condition` (one object) is now `conditions` (a list). The rule runs only when **every**
condition in the list holds.

```json
{ "ruleKey": "7", "position": 0,
  "trigger": { "type": "SCENE_ENTERED" },
  "conditions": [
    { "type": "FLAG_IS", "variable": "played_t4", "value": "true" },
    { "type": "FLAG_IS", "variable": "played_t6", "value": "true" }
  ],
  "effects": [ { "type": "REPLY", "color": "green", "text": "You found the hidden link!" } ],
  "destination": { "type": "STAY" } }
```

- No condition: send `"conditions": []`, or leave the field out. The rule then always runs.
- One condition: a list with one item.
- OR: write two rules, one per condition.
- Each item works as before: `VAR_CMP` (a NUMBER variable, `op`, an integer `value`) or `FLAG_IS`
  (a FLAG variable, `value` `true`/`false`).
- `GET` always returns `conditions` as a list, `[]` when there are none.

**Stop sending `condition`.** The backend no longer reads it and ignores it without an error, so
a rule saved with `condition` loses its condition and runs every time.

## Random next scene (`GO_TO_RANDOM`)

A new destination: the Box goes to one of the listed scenes, picked at random each time the rule
runs. Example: the sixth face of the dice.

```json
"destination": { "type": "GO_TO_RANDOM", "targetSceneKeys": ["12", "13", "14", "15", "16"] }
```

- `targetSceneKeys`: at least 2 different scenes of this experience.
- `GO_TO_RANDOM` has no `targetSceneKey`; `GO_TO` keeps its single `targetSceneKey` and has no
  `targetSceneKeys`. `STAY` and `END` have neither.
- `GET` returns `targetSceneKeys` on every destination, `null` unless it is `GO_TO_RANDOM`.

## Errors

A broken rule refuses the whole save with `400` and the problems in `details`:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Invalid experience document",
  "details": [
    "rule '7' condition 2 op 'ABOUT' is not valid (expected one of [GTE, LTE, GT, LT, EQ, NEQ])",
    "rule '9' destination GO_TO_RANDOM needs at least 2 target_scene_keys"
  ],
  "requestId": "..."
}
```

Conditions are counted from 1, in list order. The messages you can get:

| Message | Cause |
|---|---|
| `rule 'X' condition N is empty` | a `null` item in `conditions` |
| `rule 'X' condition N type '...' is not valid` | type is not `VAR_CMP` or `FLAG_IS` |
| `rule 'X' condition N op '...' is not valid` | `VAR_CMP` with an unknown `op` |
| `rule 'X' condition N value '...' is not an integer` / `is not true or false` | wrong value for the variable's kind |
| `rule 'X' condition N uses variable 'v', which is not declared` | unknown variable |
| `rule 'X' condition N needs a NUMBER variable, but 'v' is a FLAG` (or the reverse) | the wrong kind of variable |
| `rule 'X' destination GO_TO_RANDOM needs at least 2 target_scene_keys` | list missing or shorter than 2 |
| `rule 'X' target_scene_keys 'K' does not resolve to any scene in this document` | a key that is not a scene of this experience |
| `rule 'X' target_scene_keys 'K' is listed more than once` | the same scene twice |
| `rule 'X' destination GO_TO_RANDOM can't have a target scene (only GO_TO)` | `targetSceneKey` sent with `GO_TO_RANDOM` |
| `rule 'X' destination GO_TO can't have target scenes (only GO_TO_RANDOM)` | `targetSceneKeys` sent with another destination |
