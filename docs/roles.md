# Roles and permissions

What each role can do in MuseotekBox and in Catalogue, which MuseotekBox asks for every permission check.

## Where roles come from

- Keycloak only handles login. It proves who the caller is and gives a subject (the JWT `sub`). The realm defines no
  app roles and no groups.
- All roles are stored in Catalogue's database, keyed by that subject:

| Role | Catalogue table |
|---|---|
| Platform admin | `users.is_platform_admin` |
| Manager (of an organisation) | `manager_assignments` (user ↔ organisation) |
| Curator (member of a project) | `project_memberships` (user ↔ project), created when someone accepts an invitation |

- A manager counts as a curator on every project of their organisation. Catalogue works this out in code; it doesn't
  store extra membership rows.
- MuseotekBox never reads roles from the token. It asks Catalogue:
  - `GET /me/authorization` for admin and manager status. The answer is cached per caller and refreshed with ETag/304.
  - Catalogue's per-caller endpoints for access to an organisation or project. A 403 or 404 from Catalogue is the
    access boundary.
- In MuseotekBox the checks are `OrgAccessGuard.requireAccess` (any role that can reach the organisation),
  `OrgAccessGuard.requireManager` (manager of the organisation, or platform admin) and
  `ProjectAccessGuard.requireAccess` (any role that can reach the project).

### Platform admins

- The first admin is created by the Catalogue seed changeset `099-seed-first-admin.yaml`, which runs only if no admin
  exists yet. In the shared realm that account is `admin@uniche.test`.
- There is no API to make someone an admin or remove them. It's done with SQL on `users.is_platform_admin`. Logging in
  never changes the flag.
- Admin status belongs to the subject, not the email. If the Keycloak user is deleted and created again, the new
  account has a new subject and is no longer an admin.

## What each role can do

The table columns are:

- **Admin:** platform admin, allowed in every organisation.
- **Manager:** manager of the organisation.
- **Curator:** member of at least one project in the organisation. That is enough to pass every organisation-level check.

In the table cells, ✅ means allowed and ❌ means refused. "Own" means a curator can do it only on projects they belong to.

### Organisations and projects (Catalogue rules; MuseotekBox passes most of these through)

| Action | Admin | Manager | Curator |
|---|---|---|---|
| Create, rename or delete an organisation; list and restore deleted organisations | ✅ | ❌ | ❌ |
| See all organisations and projects on the platform | ✅ | ❌ | ❌ |
| See the organisation | ✅ | ✅ | ✅ |
| List the organisation's projects | all | all | own |
| Open a project | ✅ | ✅ | own |
| Create, rename or delete a project; set its image | ✅ | ✅ | ❌ |
| List and restore a single organisation's deleted projects | ✅ | ❌ | ❌ |
| Add or remove managers | ✅ | ✅ | ❌ |
| Invite curators; list a project's invitations and members | ✅ | ✅ | ❌ |
| List organisation members (`GET /organisations/{orgId}/members`) | ✅ | ✅ | ❌ |
| Accept invitations; see your own inbox | ✅ | ✅ | ✅ |

### Experiences

| Action | Admin | Manager | Curator |
|---|---|---|---|
| Read and save the experience draft | ✅ | ✅ | own |
| See publish status | ✅ | ✅ | own |
| Publish | ✅ | ✅ | ❌ |
| Comments: list, add, reply, resolve | ✅ | ✅ | own |
| Delete a comment | any | any | own projects, only comments they wrote |
| Count open comments for the organisation | ✅ | ✅ | ✅ |

### Organisation content

| Action | Admin | Manager | Curator |
|---|---|---|---|
| Media: upload, list, view, rename, delete | ✅ | ✅ | ✅ |
| Draft cards: create, edit, delete | ✅ | ✅ | ✅ |
| Real cards (coloured cards, printed images, 3D-printed objects, action roles): create, edit, delete | platform admins only; they arrive through orders | ❌ | ❌ |
| Card types: create, edit, delete | ✅ | ✅ | ✅ |
| Templates: list and view | ✅ | ✅ | ✅ |
| Templates: create, edit, delete | ✅ | ✅ | ❌ |

### Boxes and displays

| Action | Admin | Manager | Curator |
|---|---|---|---|
| List and view Boxes | ✅ | ✅ | ✅ |
| List a Box's experiences | all | all | own |
| Create, edit or delete a Box | ✅ | ✅ | ❌ |
| Create or remove a Box key | ✅ | ✅ | ❌ |
| Assign or unassign an experience to a Box | ✅ | ✅ | ❌ |
| List displays | ✅ | ✅ | ✅ |
| Open or revoke a display | ✅ | ✅ | ❌ |

### What only a platform admin can do

- Create, rename, delete and restore organisations.
- See every organisation and project on the platform, including ones they have no link to.
- List and restore deleted projects.

Everything else an admin can do, a manager can also do, but only in their own organisation. Creating an organisation
doesn't make the admin its manager. They can still act as one, because the admin check passes everywhere, but they
won't appear in the manager list unless they add themselves.

## Devices

Devices don't log in through Keycloak, and Catalogue doesn't know about them. Each has a hashed token in MuseotekBox's
own database, made by a manager in the CMS.

| Login | Can do |
|---|---|
| Box key (16 characters, typeable by hand) | `GET /box/sync`, `GET /box/media/{id}/content` (only media its own experiences play on the Box), `/ws/box` |
| Display token ("Open display") | `GET /display/idle`, media through signed links, the display socket (only for its own Box) |

Museum visitors never log in. They only use the Box and its display.

## Open points

- **Curators can delete shared organisation media.** Media only needs organisation access, so a curator on any one
  project can rename or delete files for the whole organisation (a file still in use can't be deleted). Cards are
  settled: managers and curators handle drafts only (2026-12-09).
- **Restoring deleted projects only works for admins.** MuseotekBox offers
  `GET /organisations/{orgId}/projects/deleted` and `POST /projects/{id}/restore` to every caller, but Catalogue
  allows them only for platform admins. Managers get a 403, so the frontend should show these only to admins.
