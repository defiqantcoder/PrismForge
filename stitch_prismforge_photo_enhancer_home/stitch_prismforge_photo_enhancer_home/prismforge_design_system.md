---
name: "PrismForge"
description: "Utility-first, dark-mode Material 3 design system for an offline-first Android RAW and photo enhancement studio."
---

# PrismForge Design System

## Overview

PrismForge is an offline, on-device Android photo enhancement tool built for photographers who value precision, speed, and complete local privacy. The visual language follows strict Google Material 3 standards adapted to a calibrated dark-room studio palette: deep obsidian-gray grounds prevent glare and halation around high-dynamic-range photography, neutral-gray containers organize tools without competing with image tones, and a restrained deep violet accent marks primary actions. No neon gradients, decorative glows, or ornamental graphics—every pixel serves utility-first photography tooling.

## Colors

The palette pairs a calibrated obsidian-gray ground (`#0D0E12`) and neutral-gray card surfaces (`#171921`) with a deep violet accent (`#7C3AED`) for primary actions and subtle `#2D313E` hairline borders for structural separation. Semantic green (`#22C55E` / `#4AE176`) is reserved strictly for the on-device offline status indicator.

```yaml
colors:
  obsidian-bg: "#0D0E12"
  sheet-surface: "#14161F"
  card-surface: "#171921"
  violet-accent: "#7C3AED"
  card-border: "#2D313E"
  offline-dot: "#22C55E"
  primary: "#D2BBFF"
  on-primary: "#3F008E"
  primary-container: "#7C3AED"
  on-primary-container: "#EDE0FF"
  secondary: "#D2BBFF"
  on-secondary: "#3B1E6F"
  secondary-container: "#523787"
  on-secondary-container: "#C3A6FF"
  surface: "#0D0E12"
  surface-container-lowest: "#0C0E16"
  surface-container-low: "#14161D"
  surface-container: "#171921"
  surface-container-high: "#222530"
  surface-container-highest: "#2D313E"
  on-surface: "#E1E1ED"
  on-surface-variant: "#A8AAB8"
  outline: "#6E7282"
  outline-variant: "#2D313E"
  status-offline: "#4AE176"
  on-status-offline: "#003915"
  status-offline-container: "#005321"
  on-status-offline-container: "#6BFF8F"
  error: "#FFB4AB"
  on-error: "#690005"
  shadow: "#000000"
  scrim: "#000000"
```

## Typography

PrismForge uses a clean, technical sans-serif pairing with a precision monospace for file identifiers, resolutions, and timestamps: **Wix Madefor Display** for brand and section headlines, **Instrument Sans** for UI labels and body copy, and **Spline Sans Mono** for RAW filenames, EXIF badges, and tabular timestamps.

```yaml
typography:
  display-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 36px
    fontWeight: 700
    lineHeight: 44px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Wix Madefor Display"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.4px
  headline-md:
    fontFamily: "Wix Madefor Display"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.25px
  title-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 20px
    fontWeight: 700
    lineHeight: 26px
    letterSpacing: -0.2px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  title-sm:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.15px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.2px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.3px
  label-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.3px
  mono-sm:
    fontFamily: "Spline Sans Mono"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile-first Android layout (390px viewport) built on a strict 4px/8px grid. Outer screen horizontal margins are `16px` (`gutter-md`), vertical section rhythm is `24px` (`gutter-lg`), and internal card padding ranges from `12px` to `24px`.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  card-pad-sm: 12px
  card-pad-md: 16px
  card-pad-lg: 24px
```

## Elevation & Depth

Hierarchy relies on tonal surface stepping (`#0D0E12` obsidian ground → `#171921` neutral-gray card → `#222530` elevated container) paired with crisp `1px` hairline borders (`#2D313E`) rather than drop shadows or frosted blurs. No `backdrop-blur`, no neon glow, and no heavy shadows.

## Shapes

Material 3 rounded geometry: `16px` (`lg`) and `24px` (`xl`) for primary hero containers and photo cards, `12px` (`md`) for media thumbnails, and `9999px` (`full`) for status chips and icon buttons.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is crisp and immediate, matching hardware camera controls. Tap feedback settles in `100ms`, while surface transitions decelerate smoothly in `200ms`. No continuous loops or decorative animations.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

Concise, technical, and reassuring. Use sentence case for descriptions and title case for section headers and button actions. File identifiers use uppercase camera nomenclature (`IMG_2026_1102.RAW`), paired with compact resolution and relative time metadata (`4K • 2d ago`). Privacy copy is direct and unambiguous.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
