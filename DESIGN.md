# Sillon — design

*Sillon* is French for the groove of a record. The identity is the record and
its sleeve: one continuous groove, a vinyl-black disc, a cream sleeve and the
amber of the label.

![Brand board](docs/brand/board.png)

## Idea

> **Ta musique, ton serveur, un seul sillon.**
> *Your music, your server, one groove.*

Sillon plays the music people keep on their own server. The design stays out
of the way of the covers (the colour on screen should come from the music),
and keeps a little warmth of the physical record: a serif on the titles, warm
blacks instead of grey, amber instead of a tech blue.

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

| Name | Hex | Role |
|---|---|---|
| **Vinyl** | `#15120F` | Dark background; text on light |
| **Groove** | `#2A241E` | Dark surfaces, cards, the icon's background family |
| **Sleeve** | `#F6EFE4` | Light background family; text on dark |
| **Label** | `#E8A33D` | Accent: primary in dark, the logo's label |
| **Rust** | `#C2552B` | Second accent (secondary) |

The Material 3 schemes in `ui/theme/Theme.kt` derive from these. In light, the
amber is darkened to `#8A5100` to stay readable on cream (WCAG AA).

Settings → Appearance → **Theme** lets people make it their own, with a live
preview: light, dark or following the system; *pure black* instead of vinyl
black in dark (for OLED screens); an accent colour in place of the amber; and
Material You (wallpaper colours, Android 12+), which overrides the accent. The
accents are Amber (the default), Rust, Olive, Teal, Indigo and Plum
(`ThemeAccent` in `shared/.../data/settings/ThemeChoices.kt`); each has a light
and a dark tone that reads at WCAG AA on cream, vinyl and pure black. The accent takes
the primary role only; the rust secondary, the warm surfaces, the neutral
containers and the logo's amber label stay. Everything is off by default: the brand's colours come first.
The Windows app has the same choices in its Settings → Appearance.

Surfaces are neutral: cards, tiles, selected items and unplayed progress tracks
are warm greys of the vinyl or the sleeve, never a tint of the accent. The
accent is for what plays and for the main thing to touch: the play and shuffle
buttons, the elapsed part of a track, the current track, the icon of the current
page. A genre keeps its own colour on its small disc only.

The player borrows its colour from the cover: the cover's average colour washes
down from the top of the screen.

## Type

| Family | Weights | Use |
|---|---|---|
| **Fraunces** | SemiBold | Display, headlines and large titles: screen titles, album and track titles in the player |
| **DM Sans** | Regular, Medium, Bold | Everything else: lists, labels, buttons, body |

Both are SIL Open Font License fonts, bundled in `res/font/` (≈ 260 KB), with
their licences in [`docs/fonts/`](docs/fonts).

## Layout

- **One action first.** *Listen* opens on Shuffle, the largest card; the other
  mixes follow in an even grid of equal tiles, then the radios.
- **Labels rather than mute icons.** The phone's player keeps the output and the
  queue in its header; the track radio, the share card and *Listen together* are
  named entries of the *More options* menu. An icon alone has a content
  description, and a tooltip on a computer.
- **Controls never leave the screen.** In the player the cover gives way: it
  shrinks on a small phone, and in landscape it sits beside the controls.
- **Settings are rows.** A choice between several values is one row showing the
  current one, which opens a dialog on the phone and a menu on a computer.
- **Browse from Search.** On the phone, *Artists* and *Albums* open from the top
  of the Search page; the bottom bar keeps its three tabs.
- **Edges line up.** Titles, cards and covers share the same left edge.

## Shape and motion

- Corners: 6 / 10 / 16 / 24 / 32 dp (extra small → extra large). Covers use 8–16 dp, circles for artists.
- An album's page shows the record peeking out of its sleeve. While the album plays, the record slides
  further out and turns at 33⅓ rpm; with *Remove animations* on, it moves out without turning.
- The player's tint animates over 600 ms when the track changes.
- Splash screen: the spiral on vinyl black, then the app.
- End of a side (*Listen by side*): the spiral as a record, the tonearm swings
  up and away in 900 ms. With *Remove animations* on, the screen fades in with
  the arm already lifted.

## On a computer

The Windows app keeps the same identity: the same palette, Fraunces and
DM Sans, the spiral on the sign-in screen and behind covers that are still
loading. The layout is a desktop one: on the left, *Listen* and *Search*, then the
library as a named group, and the settings at the bottom; the page in the
middle, the player along the bottom, the queue as a panel on the right. The
cover still tints the full-size player. Corners, type scale and colour roles
come from the same tables as above (`desktop/.../ui/theme/Theme.kt`).

## Voice

Short, warm, direct, in the second person (*tu* in French). Say what happens
("Lecture aléatoire de mes 5 étoiles"), not how it works.
