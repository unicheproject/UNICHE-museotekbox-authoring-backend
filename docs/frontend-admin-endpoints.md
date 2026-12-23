# Admin pages: users, organisations, managers, logo

As of 2026-12-22. All paths start with `/api/v1` and need the bearer token. Errors use the usual body
(`code`, `message`, `details`, `requestId`), see `error-codes.md`.

Who may call what:

- **platform admins**: every call here.
- **managers**: the calls marked "managers", for the organisations they manage.
- **members**: anyone who can see the organisation: a manager, a member (the `MEMBER` role), or a curator on one of
  its projects.

## Roles and permissions

`GET /me/authorization` tells the frontend who the signed-in person is:

- `managedOrganisations`: organisation ids they manage. They see and manage every project there.
- `memberOrganisations`: organisation ids where they have the `MEMBER` role. They may create projects there, and
  see and edit the ones they created.
- `createdProjects`: `[{ "projectId": "…", "orgId": "…" }]`, projects they created and still manage as creator.
- `projectMemberships`: `[{ "projectId": "…", "orgId": "…", "role": "CURATOR" }]`, projects they are a curator of.

Projects and organisations also carry `permissions`, worked out by the platform for the signed-in person. Use them
to show or hide buttons; every call is still checked.

- On a project: `{ "edit": true, "delete": false, "inviteCurators": true }`.
- On an organisation: `{ "createProject": true, "manageMembers": false }`.

`permissions` can be `null` while the platform runs an older version. Fall back to the roles above then.

## Users

### `GET /users`

Platform admins only. Every person who has used Museotek Box or belongs to an organisation, one entry per email.

- `status`: `ACTIVE` (has signed in, or has accepted a place in an organisation) or `INVITED` (only pending
  invitations so far).
- `lastSignInAt`: when the person last used Museotek Box. `null` if never.
- `name`: `null` for people who have never signed in.
- `platformAdmin`: always `null`. The backend has no way to know it yet; don't show it.
- `organisations[].role`: `MANAGER`, `MEMBER` or `CURATOR`. `organisations[].status`: `ACTIVE` or `INVITED`.
- `userId`: what changing a role or removing someone takes. Set for anyone who is a manager or member somewhere;
  `null` for someone who is only a curator or only invited.
- `organisations[].invitationId`: for an `INVITED` entry, the invitation's id, for cancelling it. `null` otherwise.

## Organisations

### `GET /organisations` and `GET /organisations/{id}`

Members. The list holds the organisations the caller can see (all of them for a platform admin).

- `managers`, `experiences`, `boxes` and `pieces` are filled in only for an organisation the caller manages
  (every organisation for a platform admin). For the others they are `null`: show nothing, not 0.
- `experiences`: Museotek Box projects. `pieces`: cards and objects, drafts not counted.
- `hasImage`: the organisation has a logo, see [Logo](#logo).

### `POST /organisations`

Platform admins only. Body:

```json
{ "name": "Benaki Museum", "slug": "benaki-museum" }
```

- `slug`: required. Lowercase latin letters, digits and dashes, 2–63 characters, starting with a letter or digit.
  It must not be used by another organisation, and it can't be changed later.
- Fill the slug in from the name as the admin types, and let them edit it. A Greek name needs turning into latin
  letters first ("Μουσείο Μπενάκη" → `mouseio-mpenaki`), or the slug comes out empty.
- The admin who creates it is **not** made a manager. Add managers afterwards.
- `201` with the organisation. `409 CONFLICT` if the slug is taken.
- Check the slug rule (and a name of at most 200 characters) before sending. For now a slug that breaks the rule
  comes back as `502 UPSTREAM_INVALID_RESPONSE`, not as a validation error.

### `PATCH /organisations/{id}`

Platform admins only. Body `{ "name": "New name" }`, at most 200 characters. Only the name can change. `200` with the
organisation.

### `DELETE /organisations/{id}`

Platform admins only. The organisation can be restored afterwards. `204`.

- `409 ORGANISATION_HAS_BOXES`: it still has Boxes. Delete them first.
- `409 CONFLICT`: it still has projects that are not deleted.

### `GET /organisations/deleted` and `POST /organisations/{id}/restore`

Platform admins only. The deleted organisations, and bringing one back (`200` with the organisation).
Restoring gives `409 CONFLICT` if another organisation took its slug in the meantime.

### `GET /organisations/{id}/members`

Managers. Everyone in the organisation's Museotek Box work, one entry per email.

- `role`: `MANAGER` or `MEMBER` of the organisation, or `CURATOR` of one of its projects. A person with several is
  listed once, with the strongest: `MANAGER`, then `MEMBER`, then `CURATOR`. A pending invitation shows the role it
  would give (`MANAGER`, `MEMBER` or `CURATOR`) with `status` `INVITED`.
- `status`: `ACTIVE`, or `INVITED` for an invitation not accepted yet. For an invited person `userId`,
  `displayName` and `lastSeenAt` are `null`, and `invitationId` is the invitation's id, for cancelling it. It is
  `null` for everyone else.
- Only Museotek Box projects count: a curator of another tool's projects is not listed.

### `GET /organisations/{id}/projects`

Members. Only Museotek Box projects. Each project has, besides the usual fields:

- `published`: it has been published at least once.
- `boxes`: `[{ "id": 3, "name": "Hall A" }]`, the Boxes it is assigned to. Empty if none.

`GET /organisations/{id}/projects/deleted` is also limited to Museotek Box projects.

## Managers

### `POST /organisations/{id}/managers`

Managers. Body `{ "email": "maria@example.org" }`. Makes that person a manager.

- The person must have signed in to the platform at least once. Otherwise `404 NOT_FOUND`: invite them instead
  (`POST /organisations/{id}/invitations` with role `MANAGER`).
- Works for a curator too: they become a manager and keep their curator places.
- `409 CONFLICT`: they already manage this organisation.
- `201` with the new manager.

### `DELETE /organisations/{id}/managers/{userId}`

Managers. `userId` from the organisation's `managers` list. `204`.

- `409 CONFLICT`: they are the last manager. An organisation must keep at least one.
- If the person was also a curator, they stay a curator.

## Inviting, roles and removing people

All of these are checked by the platform as well. An invitation's `token` comes back only once: the link to send is
the Portal's `/invitations/accept?token=…`. The person signs in with the invited email and accepts there.

### `POST /organisations/{id}/invitations`

Managers. Body `{ "email": "maria@example.org", "role": "MANAGER" }`, role `MANAGER` or `MEMBER`. Works for someone
who has never signed in. `201` with `{ id, orgId, projectId: null, email, role, status: "PENDING", expiresAt, token }`.

### `POST /projects/{id}/invitations`

Managers, and the member who created the project. Body `{ "email": "eleni@example.org" }`. Invites them as curator
of that project. `201`, same shape, with `projectId` set and role `CURATOR`.

### `PUT /organisations/{id}/members/{userId}`

Managers. Body `{ "role": "MEMBER" }` or `"MANAGER"`: promotes a member or demotes a manager. `userId` from the
members list. `200` with `{ userId, email, displayName, role, since }`.

- `404 NOT_FOUND`: they are not a manager or member of this organisation. Curators can't be changed here.
- `409 CONFLICT`: they are the last manager.

### `DELETE /organisations/{id}/members/{userId}`

Managers. Removes a manager or member from the organisation. `204`. `409 CONFLICT` for the last manager. Their
curator places on projects stay.

### `POST /invitations/{id}/revoke`

Cancels a pending invitation; it can't be accepted any more. Managers, and for a curator invitation also the member
who created the project. `200` with the invitation, `status` `REVOKED`. `409 CONFLICT` if it was already accepted,
cancelled or expired. The id is the `invitationId` of an `INVITED` person in the members list.

## Logo

An organisation has at most one logo. It has no id of its own: you reach it through the organisation's id.

### `GET /organisations/{id}/image`

Members. The image itself (`image/png`, `image/jpeg` or `image/webp`).

- It needs the bearer token, so `<img src="/api/v1/…/image">` won't work. Fetch it, then show it with
  `URL.createObjectURL(blob)` (and revoke the URL when the image goes away).
- Call it only when `hasImage` is `true`. Otherwise it answers `404 NOT_FOUND`.

### `POST /organisations/{id}/image`

Managers. Multipart, the file in a field named `file`. PNG, JPEG or WebP, at most 2 MB. Replaces the current logo.
`200` with the organisation (`hasImage: true`).

- `400 INVALID_UPLOAD`: no file, an empty file, or another file type.
- `413 MEDIA_TOO_LARGE`: over 2 MB.

### `DELETE /organisations/{id}/image`

Managers. Removes the logo. `204`.

## Boxes

Every Box response (list, get, create, change) now also has:

- `hasDisplay`: a display is paired with the Box.
- `displayConnected`: a display is connected right now.
- `currentProject`: `{ "id": "…", "name": "…" }`, the experience the Box is playing, with its current name.
  `null` if none. `currentProjectId` is still there, with the same id.

## Not available yet

- Removing a curator from a project, and stopping the same email being invited twice. Asked of the platform team.

- Creating user accounts, and deactivating a user. Accounts are made in the platform's login service, which the
  backend can't change yet.
