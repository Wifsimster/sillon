# Sillon — design

*Sillon* is French for the groove of a record. The identity is the record and
its sleeve: one continuous groove, a vinyl-black disc, a cream sleeve and the
amber of the label.

![Brand board](docs/brand/board.png)

## Idea

> **Ta musique, ton serveur, un seul sillon.**
> *Your music, your server, one groove.*

Sillon plays the music people keep on their own server. The design stays out
of the way of the covers: the colour on screen should come from the music. The
interface itself is modern and sober, neutral surfaces, thin borders, one
typeface. The warmth of the physical record stays where it says something: the
logo, the turning disc, the sleeve.

## Logo

One continuous groove — an Archimedean spiral of 2¾ turns, from the rim to the
label — spiralling to the amber label with its spindle hole.

| File | Use |
|---|---|
| [`docs/brand/logo.svg`](docs/brand/logo.svg) | Dark: cream groove on vinyl black (default) |
| [`docs/brand/logo-light.svg`](docs/brand/logo-light.svg) | Light: vinyl groove on sleeve cream |
| `res/drawable/ic_launcher_foreground.xml` | Launcher and splash icon (fits the 66 dp safe zone) |
| `res/drawable/ic_launcher_monochrome.xml` | Themed icons (Android 13+) |
| `ui/components/SillonMark.kt` | The same spiral in Compose: sign-in screen, cover placeholder |

**Animated logo** — [`docs/brand/logo-animation.gif`](docs/brand/logo-animation.gif),
[`logo-wordmark.mp4`](docs/brand/logo-wordmark.mp4) (1920 × 1080) and
[`logo-square.mp4`](docs/brand/logo-square.mp4) (1080 × 1080): the label
springs in, the groove is drawn from the rim to the label like a needle drop
while the record turns, then the name and the tagline arrive. Source in
[`brand/animation`](brand/animation) (Remotion): `npm install && npm run render`.

**On a tile** (Windows, store icon, SVGs) the spiral fills about 84 % of the
width. The Android launcher files keep their own scale: the system crops them.
Below 64 px, 2¾ turns blur into grey, so the Windows icon has two drawings of
its own: 1¾ turns up to 48 px, and just over one thick turn, without the spindle
hole, up to 24 px. `python3 scripts/brand-icons.py` (needs Pillow) redraws the
`.ico`, the PNGs, the SVGs, the store icon and the installer images.

Apart from those small sizes, don't stretch the spiral or change its number of turns; don't put the label in
another colour than amber except in monochrome uses.

## Colour

**The brand** keeps its five colours, for the logo, the record, the mystery
sleeve and the share cards:

| Name | Hex | Role |
|---|---|---|
| **Vinyl** | `#15120F` | The disc; the logo's dark background |
| **Groove** | `#2A241E` | The disc's grooves |
| **Sleeve** | `#F6EFE4` | The logo's groove, its light background |
| **Label** | `#E8A33D` | The logo's label |
| **Rust** | `#C2552B` | Share cards |

**The interface** follows [shadcn/ui](https://ui.shadcn.com)'s tokens on its
*stone* scale, a warm grey. They are carried by the Material 3 colour roles, so
every component reads them from `MaterialTheme` (`ui-kit/.../ui/theme/Tokens.kt`):

| Token | Role in code | Use |
|---|---|---|
| background / foreground | `background`, `onSurface` | The page and its text |
| card, popover | `surfaceContainer` | Cards, menus, dialogs, sheets |
| sidebar | `surfaceContainerLow` | The computer's sidebar |
| muted | `surfaceContainerHigh` | Cover placeholders, secondary buttons |
| accent | `surfaceContainerHighest` | Selected items, the unplayed part of a track |
| muted-foreground | `onSurfaceVariant` | Secondary text and icons |
| border / input | `outlineVariant` / `outline` | Edges of cards / of fields |
| primary | `primary` | The main button, what is on, the elapsed part of a track |
| destructive | `error` | Errors |

Settings → Appearance → **Theme** lets people make it their own, with a live
preview: light, dark or following the system; *pure black* in dark (for OLED
screens); an accent colour; and Material You (wallpaper colours, Android 12+),
which overrides the accent. The accents are Graphite (neutral, the default),
Amber, Rust, Olive, Teal, Indigo and Plum (`ThemeAccent` in
`shared/.../data/settings/ThemeChoices.kt`); each has a light and a dark tone
that reads at WCAG AA. The accent takes the primary role only. The Windows app
has the same choices in its Settings → Appearance.

Since the default accent is close to the colour of the text, **a state is never
told by colour alone**: the playing track has a sound-wave icon, a pressed
toggle has a background, a choice has a check.

The player borrows its colour from the cover: the cover's average colour washes
down from the top of the screen.

## Type

| Family | Weights | Use |
|---|---|---|
| **DM Sans** | Regular, Medium, SemiBold, Bold | The whole interface |
| **Fraunces** | SemiBold | The name *Sillon*, the mystery sleeve's "?", share cards |

Both are SIL Open Font License fonts, bundled in `res/font/` (≈ 260 KB), with
their licences in [`docs/fonts/`](docs/fonts).

## Icons

[Lucide](https://lucide.dev) (ISC licence, in [`docs/icons/`](docs/icons)),
24 dp, 2 dp strokes. `ui-kit/.../ui/kit/Lucide.kt` is generated: to add an icon,
add its name to `scripts/lucide-icons.py` and run it.

## Components

shadcn/ui is made for React; `ui-kit/` is its look and behaviour written in
Compose, compiled into both apps: `Button` (primary, secondary, outline, ghost,
destructive), `IconButton`, `Card`, `Item`, `Input`, `Switch`, `Checkbox`,
`RadioItem`, `Toggle`, `Select`, `Tabs`, `Chip`, `Slider`, `Progress`, `Spinner`,
`Alert`, `Dialog`, `DropdownMenu`, `Separator`. Use these rather than the Material 3
ones. A press or a hover is a flat veil, without ripple or shadow. Controls are
smaller on a computer (`LocalCompact`), and keep 48 dp touch targets on a phone.

## Layout

- **One action first.** *Listen* opens on Shuffle, the largest card; the other
  mixes follow in an even grid of equal tiles, then the radios. Between the two, the
  albums played lately bring their covers to the page.
- **Labels rather than mute icons.** The phone's player keeps the lyrics (when
  there are some), the output and the queue in its header; *Add to playlist*, the
  track radio, the share card and *Listen together* are named entries of the *More options* menu. An icon alone has a content
  description, and a tooltip on a computer.
- **Names lead somewhere.** The artist and the album, in the player and on an album's
  page, open their own page.
- **A gesture is a shortcut, never the only way.** Swipe the cover or the mini player
  sideways to change track, the mini player up to open the player, the player down to
  close it; a long press on a track opens its menu. Each has a visible button too.
- **Ask before taking away.** Removing a download, deleting a playlist and signing out
  are confirmed.
- **Loading keeps its shape.** Grids and track lists show their outline while they load.
  A server that gives no answer is said in plain words, never as a network error.
- **Controls never leave the screen.** In the player the cover gives way: it
  shrinks on a small phone, and in landscape it sits beside the controls. Lyrics
  take the cover's place, never the controls'.
- **Settings are rows.** A choice between several values is one row showing the
  current one, which opens a dialog on the phone and a menu on a computer.
- **Browse from Search.** On the phone, *Artists* and *Albums* open from the top
  of the Search page; the bottom bar keeps its three tabs.
- **Search answers as you type.** The library the app already knows answers at
  once, whatever the accents, the word order or a small typo; the server's
  results then join in. The best match comes first, then artists, albums, tracks,
  playlists and genres, with a filter for each. Recent searches stay on the
  device. Offline, a phone searches its downloads.
- **A new version is a card, not an interruption.** On the phone it sits at the top
  of *Listen*, with one main button and a cross that hides that version.
- **Edges line up.** Titles, cards and covers share the same left edge.

## Shape and motion

- Corners: 6 / 8 / 10 / 12 / 16 dp (extra small → extra large). Circles for artists.
- Cards have a 1 dp border and no shadow.
- An album's page shows the record peeking out of its sleeve. While the album plays, the record slides
  further out and turns at 33⅓ rpm; with *Remove animations* on, it moves out without turning.
- The player rises over the page and drops back; a page opened from another slides in a
  little from the side; tabs only fade. With *Remove animations* on, all are instant.
- The player's tint animates over 600 ms when the track changes.
- Opening the app: the label, the groove cut around it from the rim in 900 ms, the
  name, then the app, which has been loading underneath. A press skips it. With
  *Remove animations* on (or Windows' animation effects off), or when the app
  opens from a notification, it goes straight to the app.
- End of a side (*Listen by side*): the spiral as a record, the tonearm swings
  up and away in 900 ms. With *Remove animations* on, the screen fades in with
  the arm already lifted.

## On a computer

The Windows app keeps the same identity: the same tokens, components and
icons, the spiral on the sign-in screen and behind covers that are still
loading. The layout is a desktop one: on the left, *Listen* and *Search*, then the
library as a named group, and the settings at the bottom; the page in the
middle, the player along the bottom, the queue as a panel on the right. The
cover still tints the full-size player. `Ctrl` + `K` opens the search; the arrows
and `Enter` walk its results.

**Updates stay out of the way**: a small card at the bottom of the sidebar says
what is happening (downloading, ready, failed, installed), with one main button.
*Restart now* draws a calm full-window "Updating…" page, then Sillon closes and
opens again by itself. Ignored, the update installs at the next start.

## Voice

Short, warm, direct, in the second person (*tu* in French). Say what happens
("Lecture aléatoire de mes 5 étoiles"), not how it works.
