# PocketGuard Android design system

- Surface mode: `Operate`
- Platform: native Android (Kotlin, Jetpack Compose, Material 3, Jetpack Glance 4x2 widget)
- Visual direction: dark-mode financial safety terminal using neutral charcoal layers, `1dp` hairlines, tabular numerals, and restrained semantic color so risk signals stand out immediately.

## 1. 90 / 9 / 1 color discipline

| Role | Token | Hex / Alpha | Usage |
| :--- | :--- | :--- | :--- |
| Canvas (90%) | `PgColors.BgCanvas` | `#090B0E` | Primary app canvas, window background, system bars |
| Surface layer 1 | `PgColors.Surface` | `#111419` | Primary cards, grouped list containers, bottom sheets, widget tiles |
| Surface layer 2 | `PgColors.SurfaceElevated` | `#181C23` | Active filter pills, secondary buttons, pressed highlights, nav indicator |
| Recessed input | `PgColors.SurfaceSubtle` | `#0D1014` | Text fields, signature copy blocks, inset rows |
| Hairline border (9%) | `PgColors.Border` | `#21262F` | Default `1dp` border for non-alert cards, sheets, and chips |
| Focused border | `PgColors.BorderStrong` | `#303744` | Active filter selection and primary outline buttons |
| Hairline divider | `PgColors.Divider` | `#1A1E26` | `1dp` internal row dividers inside flat cards |
| Primary text | `PgColors.TextPrimary` | `#F3F5F7` | Titles, prices, active navigation labels |
| Secondary text | `PgColors.TextSecondary` | `#949EA9` | Healthy pool readings (`92 · Healthy`), metadata, subtitles (WCAG AA >= 6.5:1) |
| Muted text | `PgColors.TextMuted` | `#626C78` | Section headers, timestamps, inactive icons |
| Accent / priority (<=1%) | `PgColors.SeekerMint` | `#10B981` | Live SSE active dot, verified ownership check icon, QR reticle |
| Positive delta | `PgColors.SafeGreen` | `#22C55E` | Positive price deltas and verified receipt signatures |
| Warning | `PgColors.WatchAmber` | `#F59E0B` | `WATCH` / `DEGRADED` pool warnings and `TEST DRILL` tags |
| Critical / emergency | `PgColors.CriticalRed` | `#EF4444` | `CRITICAL` alerts and the single emergency CTA per screen |

Color rules:

- Non-alert cards, healthy pool rows, and inactive chips use neutral `1dp` borders (`PgColors.Border`).
- Healthy pool rows display muted neutral readings (`92 · Healthy` in `TextSecondary`). Only `WATCH` (amber) and `CRITICAL` or `THIN` (red) use semantic color.
- Every CoinGecko-backed screen docks a slim `PinnedAttributionFooter` (`Data by CoinGecko API` and `Live Proof · N`) directly above the navigation or action bar so attribution stays visible without scrolling.
- Each viewport keeps one main focal element and one high-contrast primary action button.

## 2. Information density and screen layout

- Shield home:
  - Top bar holds the app mark and a compact `WalletCapsule` (status dot, truncated address, and tier label).
  - The background guard control is a single-line status strip (`Drain Guard · Live SSE · N armed` with a compact switch and hairline divider) instead of a tall boxed card.
  - The Seeker (`$SKR`) card displays top-aligned price, pool depth, and 24h metrics with formatted DEX names and two understated outline actions (`Set Guard` and `Exit to USDC`).
  - `Lock-Screen Drain Drill` sits in one compact row with the screen's only solid red button (`Run Drill`), leaving vertical room for five live pool rows above the fold on `1080x2400`.
- Token detail:
  - The recommended verdict integrates into the bottom of the hero card behind a `1dp` divider.
  - Four audit dimensions render inside one `2x2` hairline grid. Safe and unavailable cells use neutral text, while amber and red tags appear only on warnings or critical checks.
  - `Risk Checklist` keeps passing checks in neutral typography without nested card boxes.
  - `PinnedAttributionFooter` sits right above the sticky `Add Guard` and `Swap via MWA` footer bar.
- Alerts timeline:
  - Each alert card displays one semantic tag (`LIVE RULE` or `TEST DRILL`) alongside neutral inline symbol and timestamp metadata.
  - Duplicate pool prefixes are omitted from the provenance ID line when the alert body already names the pool.
  - Metrics sit below a `1dp` divider without inner boxed cards. Only the newest alert receives a solid crimson `Emergency Exit to USDC` button; older alerts use outline buttons.
- Scan and bottom sheets:
  - The mint input field, `Audit Token Risk` action, and quick-pick chips (`SKR`, `JUP`, `BONK`, `SOL`) sit directly on `BgCanvas` to avoid nested border stacks.
  - All bottom sheets share `20dp` top corners, a centered `SheetDragHandle`, `20dp` horizontal padding, and `14dp` vertical rhythm.
  - `LiveProofSheet` uses plain monochrome log rows; only non-2xx HTTP statuses tint red.
  - `EmergencyExitSheet` renders the verified receipt in a flat container with a two-line unwrapped `Memo` block and tap-to-copy Base58 signature.

## 3. Typography and spacing scale

- UI sans-serif (`FontFamily.SansSerif`) handles titles, labels, and body copy. Monospace (`FontFamily.Monospace`) is limited to mint addresses, endpoints, timestamps, and signatures.
- Prices, percentages, liquidity amounts, and scores enable `fontFeatureSettings = "tnum"` for tabular alignment.
- Spacing follows a `4dp` base grid: `4dp` micro, `8dp` tight, `12dp` inner, `16dp` section spacing, and `20dp` sheet horizontal margin.

## 4. Native interaction and motion

- `Modifier.pressScale(interactionSource, targetScale = 0.97f)` runs on `graphicsLayer` using `spring(stiffness = 600f, dampingRatio = 0.8f)` so press feedback stays GPU-composited without relayout.
- `Modifier.pgClickable(...)` pairs `pressScale` with `LocalHapticFeedback` light confirmation on primary buttons, filter pills, pool rows, and interactive strips.
- Expandable sections use `animateContentSize(tween(200, easing = PgEaseOut))` with `CubicBezierEasing(0.23f, 1f, 0.32f, 1f)`.
- UI transitions avoid `ease-in` curves and `scale(0)` entrances, staying at or under `220ms` (`RiskScoreRing` sweep capped at `260ms`).

## 5. Glance 4x2 home-screen widget

- Uses `#090B0E` canvas, `#111419` token tiles, and `#21262F` `1dp` borders to match the main app.
- Displays live `$SKR`, `SOL`, `JUP`, and `BONK` prices, 24h changes, `Liq $...` pool depth readouts, an active alert banner with `EXIT ->`, and a `Data by CoinGecko API` footer.
- Healthy scores stay neutral gray (`TextSecondary`); amber and red appear only for warnings or active alerts.
