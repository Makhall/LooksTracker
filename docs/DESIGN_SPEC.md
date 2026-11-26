# Looks UI reconstruction — Material 3 design spec (draft for approval)

**Version 0.2 · 2026-11-26**

Scope: visual reconstruction plus the agreed sharing, ringing, place-alert and
history consent model. The forced sharing/ringing/place-alert/history decisions
require repository, tracking, notification and rules changes; this spec defines
the UI, consent copy and limits. No implementation starts until the revised
mockups are approved.

Status: the visual gate is approved. Phase 1 (Inter, theme, tokens, components
and Compose previews), Phase 2 (bottom-nav shell, appearance setting, theme
plumbing), Phase 3a (Auth, Circles, History, Map overlays, Settings) and Phase
4a (forced auto-share on create/join, immediate place alerts, ring without
opt-in, full-screen ring, DND/background permission rows, removal of
history/stop controls) are implemented. Phase 4b is implemented and QA'd on
Android 16: Permissions onboarding, Alerts feed, Member detail (address,
last alert, recent activity), Place add/edit/delete, collapsible Circle
places, member rows opening Member detail, and the History address timeline.
The Worker is deployed to
`https://looks-worker.siddiqmakhalli17.workers.dev`. The 200% font-scale pass
fixed responsive Settings, status rows, permission rows, navigation labels,
and map overlays. Version 1.3 adds the full-screen ring permission gate, an
interactive Add Place map with member-location snapshots, a live PIN countdown,
a theme-aware recenter control, inline Member map expansion, and ⓘ-only
attribution. Version 1.4 removes SOS (including Worker/rules/data), adds the
Alerts Add Place FAB with circle picker, removes the Map Sharing card in favor
of a compact Live pill, and replaces the separate Permissions screen with a
blocking post-sign-in permission gate. Remaining external gates: Play
background-location declaration and Android 14 full-screen-intent review.

## 1. Decisions taken

| Area | Decision |
|---|---|
| Direction | **Premium dark-first** |
| Typeface | **Inter**, bundled offline (OFL) |
| Color | **Material You dynamic color**, brand fallback; **default follows system** |
| Surfaces | **Filled tonal cards, 20 dp, no shadows** |
| Motion | **Subtle Material** |
| Hover | **Phones first**; hover only when a pointer is present |
| Navigation | **Bottom nav: Map, Circles, Alerts, Settings** |
| Map | **OpenFreeMap vector**, light/dark follows app theme, no key/billing |
| Sharing | **Always on after joining**; blocking join consent; no per-circle toggle |
| Ringing | **Always on**; DND access requested; alarm stream; best effort |
| Ring UI | **Full-screen incoming ring**; notification fallback |
| Place alerts | **Always on, immediate**; no dwell or per-place toggles |
| Permissions | **Explicit system prompts**; no silent grant |
| History | **Always shared in circles**; no user delete controls; 7-day auto-expiry |
| Addresses | **Device Geocoder** when online; place names/coordinates fallback |
| Process | **Spec + visual mockups first**, then implementation |

## 2. Principles

1. Calm, private, glanceable. The map and sharing state are the hero.
2. Depth comes from tonal surfaces and hairline borders, not shadows.
3. One luminous accent; color is used for state, not decoration.
4. Large touch targets and clear hierarchy at a glance.
5. Motion explains state changes and never loops for decoration.
6. Consent is explicit: joining a circle discloses always-on location, history
   and ringing; current state and platform limits stay visible.

## 3. Theme, dark-first and dynamic color

Modes (Settings → Appearance):

- **System** (default) — brand palette follows the OS light/dark setting.
- **Dark** — fixed premium brand dark palette.
- **Light** — fixed light fallback palette.
- **Dynamic** — Material You on Android 12+; follows system light/dark;
  falls back to the brand palette when unavailable.

Dynamic color is never forced; the brand palette is the default identity.
Appearance is stored on-device (SharedPreferences), not synced to Firestore.

### Brand dark scheme (M3 roles)

| Role | Value |
|---|---|
| primary | `#A8C7FA` |
| onPrimary | `#00315B` |
| primaryContainer | `#0E4A8A` |
| onPrimaryContainer | `#D6E3FF` |
| secondary | `#BFC6DC` |
| onSecondary | `#293042` |
| secondaryContainer | `#3F4759` |
| tertiary | `#D0BCFF` |
| onTertiary | `#3C0091` |
| background | `#0B0F14` |
| onBackground | `#E6EAF0` |
| surface | `#0F141A` |
| onSurface | `#E6EAF0` |
| surfaceVariant | `#2A313B` |
| onSurfaceVariant | `#AEB6C4` |
| surfaceContainerLowest | `#080B0F` |
| surfaceContainerLow | `#121820` |
| surfaceContainer | `#161D26` |
| surfaceContainerHigh | `#1C2530` |
| surfaceContainerHighest | `#222C38` |
| outline | `#6E7887` |
| outlineVariant | `#3A4350` |
| error | `#FFB4AB` |
| onError | `#690005` |
| errorContainer | `#93000A` |
| onErrorContainer | `#FFDAD6` |

Light fallback: primary `#0B57D0`, background `#F8F9FC`, surface `#FFFFFF`,
surfaceContainer `#F0F3F8`, onSurface `#171C22`, outline `#717784`,
error `#BA1A1A`, with matching M3 roles.

Contrast: body text ≥ 4.5:1, large text/UI ≥ 3:1. Verify every pair.

## 4. Typography — Inter

Bundle static Inter 400/500/600/700 with the OFL license; no downloadable fonts
(works offline). Use tabular figures (`tnum`) for distances, battery, accuracy,
counts and timestamps.

| M3 role | Size / line | Weight | Tracking |
|---|---|---|---|
| displayLarge | 57 / 64 | 400 | -0.25 |
| displayMedium | 45 / 52 | 400 | 0 |
| displaySmall | 36 / 44 | 400 | 0 |
| headlineLarge | 32 / 40 | 600 | -0.2 |
| headlineMedium | 28 / 36 | 600 | -0.2 |
| headlineSmall | 24 / 32 | 600 | 0 |
| titleLarge | 22 / 28 | 600 | 0 |
| titleMedium | 16 / 24 | 500 | 0.15 |
| titleSmall | 14 / 20 | 500 | 0.1 |
| bodyLarge | 16 / 24 | 400 | 0.5 |
| bodyMedium | 14 / 20 | 400 | 0.25 |
| bodySmall | 12 / 16 | 400 | 0.4 |
| labelLarge | 14 / 20 | 500 | 0.1 |
| labelMedium | 12 / 16 | 500 | 0.5 |
| labelSmall | 11 / 16 | 500 | 0.5 |

Dynamic type: sp throughout; tested at 200%.

## 5. Shape, elevation, spacing

- Shape scale: extraSmall 6, small 10, medium 14, large **20**, extraLarge 28,
  full 50%.
- Cards 20 dp; dialogs 28 dp; bottom sheets 28 dp top; text fields 16 dp;
  buttons 16 dp.
- No shadows. Floating surfaces use `surfaceContainerHigh` plus a 1 dp
  `outlineVariant` border at 60%.
- Spacing on a 4 dp grid: screen 20, section 24, card 20, gaps 8/12/16,
  touch target 48 dp minimum.

## 6. Components

- **Top app bar**: 56 dp, transparent over map, tonal elsewhere; titleLarge;
  back/action icons 24 dp; large title on scroll where useful.
- **Cards**: filled tonal `surfaceContainer`; 20 dp; 20 dp padding; titleMedium
  + bodyMedium; interactive cards press-scale 0.985, hover tonal overlay 6%,
  focus 2 dp primary ring.
- **Buttons**: filled 52 dp/16 dp; tonal; outlined; text. labelLarge 600;
  loading spinner replaces the label; disabled 38%.
- **Text fields**: filled `surfaceContainerHigh`; 16 dp; 1 dp primary border on
  focus; error + supporting text; password show/hide.
- **Chips**: 32 dp, 12 dp radius; selected primaryContainer.
- **Dialogs**: 28 dp, `surfaceContainerHigh`; titleLarge; bodyMedium; text
  actions; scrim 40%. Join consent is blocking and scrolls at 200% font scale.
- **Bottom sheets**: 28 dp top, drag handle, `surfaceContainerHigh`.
- **Switch**: M3; only for reversible preferences. Never used for location,
  history visibility or ringing, which are fixed by circle membership.
- **Status row**: title + supporting text + non-interactive status pill; used
  for forced sharing, ringing/DND access and retention.
- **Status grid**: 2×2 tonal cells with hairline dividers; labelSmall uppercase,
  titleMedium tabular values; used for battery, accuracy, motion and age.
- **Expandable section**: header with label, count and chevron; 48 dp target;
  expanded by default; 250 ms height/fade, chevron rotates; state persists for
  the session. Used for Member detail recent activity and Circle detail places.
- **Permission row**: icon, title, supporting text and a Granted/Allow state;
  60 dp row, 48 dp target; status is never color-only.
- **Snackbar**: inverseSurface, 16 dp, labelLarge.
- **Skeleton**: `surfaceContainerHigh` shimmer 1200 ms for lists and map cards.
- **Empty state**: tonal icon circle, titleMedium, bodySmall, one action.
- **Avatars**: 40/32/24 dp initials on primaryContainer; optional online dot.
- **Badges**: 12 dp pill, labelSmall; low battery uses errorContainer.
- **Map overlays**: floating cards 20 dp + hairline border, 12 dp margins;
  compact live status pill, member carousel and recenter FAB.
- **Bottom navigation**: 80 dp, `surfaceContainer`, 3–4 items, active
  pill primaryContainer, animated indicator, labels labelMedium.
- **Alert rows**: event icon, title, relative time, unread dot.

## 7. Motion — subtle

- Durations: short 150 ms, medium 250 ms, long 350 ms; emphasized easing.
- Screen transitions: fade-through 220 ms; detail push shared-axis X 300 ms.
- Cards: press scale 0.985 spring; hover overlay 80 ms; focus ring 120 ms.
- `AnimatedContent` for sharing status, auth mode, member cards.
- `AnimatedVisibility` for banners/dialogs (fade + 0.96 scale).
- Expandable sections: 250 ms height + fade; chevron rotates 200 ms; reduced
  motion fades only.
- First-load lists: 30 ms stagger, fade + 8 dp slide, once.
- Incoming ring: two pulse cycles, then static; reduced motion stays static.
- Reduced motion: respect animator scale/accessibility; fades only.

## 8. Hover, press, focus

- Phones: ripple + press scale + focus ring; no hover.
- Pointer (tablet/Chromebook/DeX): `Modifier.hoverable`, tonal overlay 6%,
  hand pointer on clickable, focus ring 2 dp primary.
- Map: hover only on map controls/markers; map gestures unchanged.

## 9. Screens

### Shell (Phase 2, implemented)

Signed-in root uses an 80 dp bottom NavigationBar: Map, Circles, Alerts,
Settings. The Map tab embeds the live map with a circle picker and no second
top bar. The Circles tab keeps the existing list/detail flow and hides the bar
while a circle detail is open. History, Permissions, Member detail and the Place
editor push full-screen; Permissions opens after the first create/join and from
Settings. Alerts loads the live circle events feed. Settings contains account
actions, the device-local appearance selector, forced-ringing status with DND
access, background-location status and sign out. System back closes these pushed
screens before leaving the shell.

### Auth

```
┌────────────────────────────┐
│  Looks                     │
│  Private family location   │
│                            │
│  ┌──────────────────────┐  │
│  │ Sign in              │  │
│  │ [Email             ] │  │
│  │ [Password        👁] │  │
│  │ [ Sign in          ] │  │
│  │ New here? Create     │  │
│  └──────────────────────┘  │
│  [ Continue with Google  ] │
│  Not an emergency service  │
└────────────────────────────┘
```

Footer discloses that joining a circle turns on location and history sharing,
and that the app is not an emergency service.

### Map (home for the selected circle)

```
┌────────────────────────────┐
│ [Circle ▾]     [● Live 30s]│
│ ● Sharing always on         │
│   Location + history        │
│                            │
│         MAP + markers      │
│         + accuracy         │
│         + places           │
│                     [◎]    │
│  ┌ member carousel ─────┐  │
│  │ [A 12s ±10m 55%] ... │  │
│  └──────────────────────┘  │
│  Map   Circles  Alerts  ⚙  │
└────────────────────────────┘
```

No sharing toggle. Joining a circle is the consent action. The old Sharing card
is removed; a compact Live/Off status pill remains. Add Place now lives in the
Alerts tab. Tapping a member card opens Member detail; the card itself has no
Ring action, because Ring lives in Member detail. The recenter control is a
white Google-Maps-style circle with a blue crosshair.

The basemap is OpenFreeMap's free vector service: Liberty in light mode and
Dark in dark mode, following the app theme. No API key or billing account is
used. The wide attribution text is hidden; MapLibre's ⓘ attribution control
retains the required credits.

### Circles

Circle cards with name, role, member avatars and an always-sharing status line;
create and join actions; a persistent consent note explains that joining turns
on live location and history and allows ringing. Join opens a blocking consent
dialog before the PIN is submitted. Detail keeps members, places, invite PIN,
live map and history; tapping a member opens Member detail.

### Circle detail

Back bar “Circle”; hero with circle name, owner/member role and member/place/
invite counts; Live map and History actions; member list with role, live age and
chevron to Member detail; collapsible places list (default expanded) with count
and chevron, radius and address, Add opens Place add/edit; invite PIN card with
Copy, a live mm:ss countdown, Expired state and single use; owner-only Leave
circle with the remove-members-first rule. No bottom navigation on this pushed
screen.

### Place add/edit

Full-screen form with an interactive vector map fixed above the form, center pin
and radius circle; long-press the map to move the pin; address from the device
Geocoder plus coordinates; a member picker captures a currently-sharing member's
location once; name field; radius slider (50 m–1 km); arrive/leave alerts always
on and sent immediately; no dwell or alert toggles; Save. Add opens from the live
map at the current location; edit opens from the Circle detail places list. The
Worker upsert and delete endpoints are wired; delete is available in edit mode.
Alerts are forced, not reversible.

### Member detail

```
┌────────────────────────────┐
│ ‹  Family                   │
│  ┌ [B] Budi        Member ┐ │
│  │     ● Live · 40 s ago  │ │
│  └────────────────────────┘ │
│  ┌ map + accuracy ────────┐ │
│  │        [B]             │ │
│  │ ⌂ At Home              │ │
│  │ Jl. Karya Barat No. 12 │ │
│  │ −6.1754, 106.8272 [Map]│ │
│  └────────────────────────┘ │
│  Battery 95%  │ Accuracy   │
│  Motion        │ Updated    │
│  Last alert · Arrived Home  │
│  RECENT ACTIVITY  2 events ⌃│
│  Arrived at Home    2 min   │
│  Left Work           1 h    │
│  [ Ring phone ] [ History ] │
│  Remove from circle         │
└────────────────────────────┘
```

Implemented from the map member carousel and Circle detail member rows: avatar,
name, role and live age; map preview with accuracy circle and a diagonal
double-arrow button that expands the inline preview; Geocoder address and
coordinates; `Open in Maps` uses a `geo:` intent; 2×2 status grid
(battery/charging, accuracy, motion, updated); last alert and collapsible
recent activity read from RTDB events; Ring phone and History actions;
owner-only Remove from circle with confirmation. If the member stops reporting,
show “Not sharing” and their last known details. Member detail subscribes to the
member’s live node directly, so a Circle-detail row does not need map data.

Incoming ring is implemented as `RingActivity` with a full-screen intent:
“Incoming ring”, family context, avatar, sender name, “is ringing your phone”,
chips for Up to 20 s / Alarm stream / DND access, primary Stop ring, secondary
Open map. No call UI. Stops automatically after 20 s. On Android 14+ the
blocking permission gate and Settings status rows set up the system Full-screen
alerts permission; with it granted, the activity wakes and shows over the lock screen.
Android may still downgrade to a notification when the permission is revoked or
OEM policy blocks it.

### Consent & permissions

Target: post-sign-in setup before the main shell. A blocking `PermissionGate`
auto-requests Location and Notifications on first entry and sends background
location, Full-screen alerts and DND access to their system settings pages. It
shows a warning, progress and an Open app settings action; the main UI is only
composed when all four are granted. The separate Permissions screen and its
Settings shortcut are removed. Settings keeps read-only status rows and system
settings shortcuts. Permissions are rechecked on every app open/resume.
Location requires both foreground and background/all-the-time access;
Full-screen alerts is always granted before Android 14.

### Alerts

```
┌────────────────────────────┐
│ Alerts                     │
│ Today                      │
│ ● p2.phone.b arrived Home   │
│   2 min ago                │
│ Yesterday                  │
│ ● p2.phone.a left Work     │
│                            │
│  Map  Circles  Alerts  ⚙  │
└────────────────────────────┘
```

Read-only events from RTDB (member-readable); the implemented feed loads all
member circles, maps actor UIDs to member names, filters All/Places, groups
by day and hides expired events. Ring events are not in this feed yet; tap
actions are pending. A floating **Add place** action opens a circle picker and
then the Place add/edit screen.

### History

Member chips, 7-day rail, stats, rounded polyline map, then an address timeline:
time, place label, resolved street address, and stop/drive meta. Addresses come
from the device Geocoder when online; fall back to saved place names and
coordinates. No delete-day control; samples expire after 7 days. Disclose that
the line is a straight-line GPS trace, not road distance. Implemented: samples
are grouped into stops and drives, the nearest saved place names each entry,
and Geocoder addresses resolve off the main thread.

### Settings

Account, ringing (always on, DND access status, alarm stream), appearance
(System/Dark/Light/Dynamic), background-location status, read-only privacy
status (sharing in circles, 7-day retention), sign out. No ringing opt-in
toggle, no per-circle history toggle and no clear-history action. DND and
Full-screen alerts have status rows and system settings actions; the blocking
startup gate is the only permission onboarding. If access is declined or later
revoked, the startup gate blocks the app and the rows show Action needed.

### Dialogs

Join consent (blocking; live location, history, ringing, limits), ring
confirmation. The old sharing-options dialog (15 min / 1 hour / Stop; record
history; show history) is removed.

## 10. Map appearance

Implemented with **OpenFreeMap** public vector styles: Liberty in light mode
and Dark in dark mode, following the app theme. No API key, registration,
billing account or paid tiles. MapLibre's ⓘ control keeps the required attribution; the wide text label is hidden. If the public service is unavailable, the map chrome, member and place
overlays remain, but base tiles need network access.

The recenter button is a white circle with a blue crosshair and no follow mode.

## 11. Accessibility

Contrast AA; 48 dp targets; content descriptions; TalkBack labels; font scale
200%; focus order; reduced motion; never color-only status (icon + text);
expand/collapse state and item count announced; permission state and incoming
ring sender announced; full-screen ring has a notification fallback.

## 12. Implementation phases

1. **Design system** (implemented): Inter assets + license, Color/Type/Shape/
   Theme, tokens, core components, previews for Auth, Map overlay, Circle card,
   Member detail and the remaining screens.
2. **Shell** (implemented): bottom navigation, appearance setting, theme
   plumbing.
3. **Screens** (implemented): Auth, Map, Circles/detail, Member detail,
   Place add/edit, Incoming ring, Consent & permissions, History, Settings,
   dialogs.
4. **Consent behavior** (implemented and Worker deployed): forced self-sharing,
   permission setup (background location, notifications, DND access),
   full-screen incoming ring, forced immediate place alerts, always-on circle
   history, 7-day retention. Verified end-to-end on Android 16.
5. **Polish/QA**: motion, hover/focus, dark/light/dynamic, large font,
   screenshots and both-phone review.

Phases 1–3 are UI/visual work. Phase 4 is behavior and must be deployed and
reviewed separately; the Worker policy changes are not live yet.

## 13. Resolved decisions

1. **Navigation shell**: Map / Circles / Alerts / Settings bottom navigation;
   Map tab embeds the live map with a circle picker; appearance is device-local.
2. **Alerts screen**: in-app events feed included.
3. **Map appearance**: dark-filtered OSM raster (option A).
4. **Theme default**: follows the system with the brand palette; Dark, Light and
   Dynamic are explicit overrides.
5. **Inter weights**: 400/500/600/700 static.
6. **Circles**: each member auto-shares their own location and history after a
   blocking join consent; no per-circle toggle. Owners cannot force another
   phone to report.
7. **Ringing**: always on after join; request Do Not Disturb access and use the
   alarm stream. Best effort only.
8. **History**: always shared with circle members; no user delete controls;
   automatic 7-day expiry.
9. **Addresses**: device Geocoder when online; fall back to saved place names
   and coordinates.
10. **Member detail**: live status, address/coordinates, device-map action,
    2×2 health grid, last alert, collapsible recent activity, Ring phone,
    History and owner-only remove. Dark/light and expanded/collapsed shown.
11. **Circle detail**: members, collapsible places, invite code, live
    map/history and the owner remove-members-before-leaving rule.
12. **Place add/edit**: map pin/radius, name, forced immediate arrive/leave
    alerts, save; edit mode adds delete. No dwell or alert toggles.
13. **Incoming ring**: full-screen ring with Stop ring and Open map; 20 s
    maximum; best effort under DND/alarm-volume limits.
14. **Consent & permissions**: explicit setup for location, background
    location, notifications and DND access with Continue gated on required
    grants. The dedicated onboarding screen opens after the first create/join
    and is reusable from Settings.
15. **Next gate**: review `auth-dark.png`, `map-dark.png`, `circles-light.png`,
    `circles-consent-light.png`, `circle-detail-light.png`,
    `circle-detail-light-collapsed.png`, `history-dark.png`, `settings-light.png`,
    `member-dark.png`, `member-light.png`, `member-dark-collapsed.png`,
    `member-light-collapsed.png`, `place-edit-dark.png`,
    `ring-incoming-dark.png`, `permissions-dark.png` and `alerts-dark.png` before
    implementation.

## 14. Consent and platform limits

- **Sharing is self-owned.** Joining turns on the member's own live location and
  history. A phone that revokes location permission, is force-stopped or is off
  cannot be made to report; the map and member detail show the last known state
  and age.
- **Ringing is best effort.** DND access lets the ring use the alarm stream, but
  the user can revoke access, set alarm volume to zero or block alarms. The join
  consent and Settings copy must say this.
- **Background location is a separate grant.** `ACCESS_BACKGROUND_LOCATION` is
  in the manifest, Settings exposes its status, and the first-join Permissions
  screen requires it. Google Play’s background-location policy declaration still
  needs external review. Always-on sharing and place alerts need this grant.
- **Full-screen ring may be downgraded.** `RingActivity` and
  `USE_FULL_SCREEN_INTENT` are implemented, but Android may still show a
  notification when full-screen intents are restricted. The notification keeps
  Stop and opens the ring screen.
- **Worker policy is deployed.** Auto-share on create/join, forced place alerts
  and ring-without-opt-in are live at
  `https://looks-worker.siddiqmakhalli17.workers.dev` (version
  `a63df0ee-9aa5-42cc-8fa2-fef7d584ce4f`). Fresh QA data confirmed the forced
  prefs and event fan-out.
- **Place alerts are forced.** Arrive/leave alerts cannot be disabled and fire
  immediately; `alertOnEnter`, `alertOnExit` and `dwellSeconds` are forced in the
  Worker. This needs privacy review.
- **Permissions are system-controlled.** Location, notifications, background
  location and DND access cannot be granted silently; the current Settings rows
  only open the relevant system screens.
- **History has no user delete control.** Circle members can see it; leaving the
  circle revokes access to new circle data. Samples still expire through the
  7-day retention sweep. Account deletion remains a separate legal/store
  requirement and is not removed by this decision.
- **Forced sharing needs a privacy review.** Always-on location/history, forced
  place alerts and best-effort DND bypass are sensitive. Store policy, privacy
  policy and in-app disclosure must be reviewed before release.
- **Addresses are not guaranteed.** The device Geocoder needs network and may
  return no result; the timeline and member detail must degrade to place labels
  and coordinates. `Open in Maps` uses a `geo:` intent; if no map app is
  installed, hide the action or show the system chooser.
- **Timeline needs stop detection.** Raw GPS samples must be clustered into
  visits/segments before rendering the address timeline; this is new behavior,
  not just styling.
