# ADR 0001: Continuity across devices keeps the "now playing" state in Jellyfin's DisplayPreferences

- Status: accepted
- Date: 2026-12-12
- Decided by: the project owner, on the architect's investigation of 2026-12-12
- Scope: Jellyfin. Android (phone and Android Auto) and Windows.

## Context

People listen in the car, on the phone and on the Windows app, and want one listening that follows
them: open Sillon on another device and find the same track, queue and position.

Today the playback state is local only. `PlaybackStateStore` (module `shared`) saves the queue on
each device. The server only receives the `/Sessions/Playing`, `/Playing/Progress` and
`/Playing/Stopped` reports (`ItemId`, `PositionTicks`, `IsPaused`), and nothing reads them back.

The phone and the car already share one `PlaybackService`. The real gap is between Android and
Windows, and between a device that is switched off and the one in hand.

## Decision

Each device publishes its "now playing" state to the user's own Jellyfin server, in the user's
**DisplayPreferences**, as a single **CustomPrefs** entry:

```
GET  /DisplayPreferences/sillon-nowplaying?client=sillon
POST /DisplayPreferences/sillon-nowplaying?client=sillon
     {"Id": "sillon-nowplaying", "Client": "sillon", "CustomPrefs": {"nowPlaying": "<json>"}}
```

The value is the JSON of `RemotePlaybackState` (`shared/.../data/continuity/RemotePlaybackState.kt`):

| Field | Meaning |
|---|---|
| `schema` | Schema version, `1`. Always written. A reader ignores any other version. |
| `deviceId`, `deviceName` | The writer: its Jellyfin `DeviceId` and the name shown in "Repris depuis …". |
| `updatedAt` | Time of the write in epoch ms, **on the server's clock** (local clock plus the offset from `GET /GetUtcTime`). |
| `rev` | Revision: the revision read before the write, plus one. |
| `trackId`, `keys`, `index` | The current track id, the queue window as Jellyfin item ids, and the index of the current track in it. `keys[index] == trackId`. |
| `positionMs`, `playing` | Position in the current track and whether it was playing. |
| `title`, `artist` | Optional, for a banner before the items are loaded. |
| `mystery` | The mystery sleeve (`SavedMystery`), so a hidden album stays hidden on the other device. Never sent as an offline one. |

The plan of the sides (A/B, `SideSession`) does **not** travel: the receiving device rebuilds it
from the album, as it does after a local restore.

### Choices made by the owner

- **Resume only.** No remote control and no "transfer here" (ticket 8 of the report is out).
- When Sillon opens on another device, it **resumes automatically, paused**, with a banner
  « Repris depuis *PC Bureau* · Annuler ». « Annuler » goes back to the local state.
- **Jellyfin only.** Plex is out of scope: on Plex, resume stays local, as today.

### Conflict rule: the latest writer wins

`ContinuityMerge.decide(local, remote, myDeviceId, now)` is a pure function. It runs when the app
opens, when it comes back to the foreground, and when Android Auto connects.

1. No remote state, or one that is unreadable, inconsistent or from another schema: **keep local**.
2. Written by this device (`deviceId` is mine): **keep local**.
3. Already seen (`rev` and `deviceId` equal the revision and writer this device last read or wrote):
   **keep local**. This is also what keeps a cancelled resume from coming back. Two devices can write
   the same `rev` after a race, so the writer is part of the check.
4. Not newer than the local state (`updatedAt` not after the local change, both on the server's
   clock): **keep local**. An empty local player always counts as older.
5. Newer, and this device is **not playing**: **adopt the remote state, paused**, with the banner.
6. Newer, and this device **is playing**: never touch it. If the remote state is still live (playing,
   written in the last 3 minutes), show « Aussi en cours sur *PC Bureau* ». Otherwise keep local.

Clock skew: `updatedAt` is on the server's clock, so devices agree within the round trip. A stamp
more than 5 minutes in the future comes from a broken clock. It is compared as if written now, so it
cannot win forever against later local changes.

Writes: on a track change, on pause or stop, and every 60 s while playing. A failed write is retried
on reconnection **only if** the state on the server did not change in between
(`ContinuityMerge.canRetryWrite`). The race between two writers is not locked. The server keeps the
latest write, and the loser sees it at its next read.

### Offline behaviour

The local `PlaybackStateStore` stays the truth offline. A device with no network plays and resumes
from it as today. In the car, the remote read has a short deadline (about 1.5 s, phase 2). Past
that, the local state is used. Writes are best effort. When the device reconnects, it reads the
remote state first and applies the rule above. Items missing on the receiving device (deleted, or not
downloaded while offline) are dropped by `ContinuityMerge.resolve`. If the current track is missing,
playback moves to the next one from its start. If no track is left, the remote state is ignored.

## Spike: CustomPrefs limits and permissions on Jellyfin 10.9 to 10.11

Read from the server source. The files are identical on the points below in
[v10.9.11](https://github.com/jellyfin/jellyfin/blob/v10.9.11/Jellyfin.Api/Controllers/DisplayPreferencesController.cs),
[v10.10.7](https://github.com/jellyfin/jellyfin/blob/v10.10.7/Jellyfin.Api/Controllers/DisplayPreferencesController.cs)
and [v10.11.11](https://github.com/jellyfin/jellyfin/blob/v10.11.11/Jellyfin.Api/Controllers/DisplayPreferencesController.cs),
and still hold in v12.4.

| Question | Finding | Source |
|---|---|---|
| Size of one value | **No limit in the code.** `CustomItemDisplayPreferences.Value` is a `string?` with no `[MaxLength]`, stored as SQLite `TEXT`. Only `Client` is capped (32 chars). The controller does not validate length. | [entity, 10.11](https://github.com/jellyfin/jellyfin/blob/v10.11.11/src/Jellyfin.Database/Jellyfin.Database.Implementations/Entities/CustomItemDisplayPreferences.cs), [entity, 10.9](https://github.com/jellyfin/jellyfin/blob/v10.9.11/Jellyfin.Data/Entities/CustomItemDisplayPreferences.cs), [migration](https://github.com/jellyfin/jellyfin/blob/v10.9.11/Jellyfin.Server.Implementations/Migrations/20201204223655_AddCustomDisplayPreferences.cs) |
| Request size | Jellyfin does not set `MaxRequestBodySize`, so ASP.NET Core's default applies: about 30 MB per request. SQLite's default string limit is 1 GB. | [WebHostBuilderExtensions](https://github.com/jellyfin/jellyfin/blob/v10.11.11/Jellyfin.Server/Extensions/WebHostBuilderExtensions.cs) (no limit set) |
| Who may read and write | Any signed-in user, for **their own** preferences: the controller is `[Authorize]` and `userId` falls back to the token's user. Another user's preferences need an administrator. The `EnableUserPreferenceAccess` policy is not checked here. Sillon does not send `userId`. | [RequestHelpers.GetUserId](https://github.com/jellyfin/jellyfin/blob/v10.11.11/Jellyfin.Api/Helpers/RequestHelpers.cs) |
| What `client=` does | It is part of the key: rows are unique on `(UserId, ItemId, Client, Key)`. A non-GUID id (`sillon-nowplaying`) becomes the MD5 of the string. jellyfin-web uses `client=emby`, so `client=sillon` never mixes with it. | [CustomItemDisplayPreferencesConfiguration](https://github.com/jellyfin/jellyfin/blob/v10.11.11/src/Jellyfin.Database/Jellyfin.Database.Implementations/ModelConfiguration/CustomItemDisplayPreferencesConfiguration.cs) |
| Write semantics | A POST **replaces** every custom pref of that id and client. That is why the state is one key under an id of its own. Keys starting with `homesection` or `landing-`, and `chromecastVersion`, `skipForwardLength`, `skipBackLength`, `enableNextVideoInfoOverlay`, `dashboardTheme` and `tvhome`, are taken by the server and must not be used. A GET adds those built-in keys back into `CustomPrefs`, and the reader ignores them. | [DisplayPreferencesManager, 10.11](https://github.com/jellyfin/jellyfin/blob/v10.11.11/Jellyfin.Server.Implementations/Users/DisplayPreferencesManager.cs) |
| Atomicity | 10.9 and 10.10: the delete and the insert happen in one `SaveChanges`, so they are atomic. **10.11**: `ExecuteDelete` runs before `SaveChanges`, outside a transaction. A concurrent GET can briefly see no state. Two concurrent POSTs can fail on the unique index (HTTP 500). v12 wraps both in a transaction and retries. So a missing key reads as "no state" (never as "cleared"), and a failed write is retried with the rule above. | [10.9 manager](https://github.com/jellyfin/jellyfin/blob/v10.9.11/Jellyfin.Server.Implementations/Users/DisplayPreferencesManager.cs), [10.11 manager](https://github.com/jellyfin/jellyfin/blob/v10.11.11/Jellyfin.Server.Implementations/Users/DisplayPreferencesManager.cs), [v12.4 manager](https://github.com/jellyfin/jellyfin/blob/v12.4/Jellyfin.Server.Implementations/Users/DisplayPreferencesManager.cs) |
| Versions | `CustomPrefs` storage dates from 10.7 (migration `20201204223655_AddCustomDisplayPreferences`). | as above |

**Verdict.** The full queue would fit: the code sets no limit below about 30 MB. The state still
travels as a **compact window** to keep every write small on mobile data and in the car:

- item ids only (32 hex characters each), no metadata except an optional title and artist;
- at most **200 ids** (`RemotePlayback.MAX_KEYS`), the current track plus up to **20 before it**
  (`KEYS_BEFORE`), with the window shifted at the start and end of the queue;
- about 7 KB for 200 ids (checked by a unit test).

**Not verified.** No write and read of 200 keys has been run against a live server. No server was
available here, and the sources leave no doubt on the size. A reverse proxy in front of the server
(nginx `client_max_body_size` defaults to 1 MB) stays far above 7 KB. The first phase 2 build must
check the round trip on the owner's server.

## Options rejected

| Option | Why not |
|---|---|
| **Jellyfin Sessions API and remote control** (`NowPlayingQueue`, `/Sessions/Capabilities`, `/Sessions/{id}/Playing/…`) | A session disappears after inactivity or a server restart, and `NowPlayingItem` is cleared on `Stopped`. It cannot resume from a device that is switched off, which is the main case (the car). Remote control needs a permanent WebSocket on Android (battery) and on Windows. Remote control is out of scope by the owner's choice. A read-only "playing elsewhere" may come later from `ServerActivity`. |
| **SyncPlay** | It makes every device play the same thing **at the same time**. That is "Écouter ensemble", not a transfer. A group dies with its last member, and a member is dropped after 60 s without keep-alive, which does not suit the car. |
| **A relay of our own** | Against the "no third-party service" rule (`docs/listen-together.md`), and it has to be hosted. |
| **A hidden Jellyfin playlist** | Heavier (one item per track, several calls per write), and visible in other clients. Only useful if `CustomPrefs` were too small, which it is not. |
| **Plex** | No direct equivalent of `CustomPrefs`. Plex stays local only. |

## Consequences

- The model, the Jellyfin calls and the merge rule live in `shared`, so Android and Windows use
  the same code (`ovh.battistella.sillon.data.continuity`, plus `JellyfinApi.nowPlaying`,
  `putNowPlaying` and `serverClockOffsetMs`). Their unit tests are in `app/src/test`, like the other
  tests of `shared`.
- Phase 2 (Android) and phase 3 (Windows) wire them in: publish from `PlaybackService` and
  `Playback`, decide on open and on foreground, and show the banner. Each device keeps, next to its
  saved queue, the time of its last local change and the last revision it read or wrote, with its
  writer (`LocalPlayback.syncedRev`, `syncedDeviceId`).
- A schema change bumps `schema`. Older apps then ignore the state and keep resuming locally.
- Anyone with the user's token can read the user's recent queue. That is the same data the server
  already holds in its playback reports.
