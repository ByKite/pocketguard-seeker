# PocketGuard Android design system (v1.4.0)

- Surface mode: `Operate`
- Platform: native Android (Kotlin, Jetpack Compose, Material 3, Coil 3, Jetpack Glance 4x2 widget)
- Visual direction: dark-mode Solana safety terminal using neutral charcoal layers, `1dp` hairlines, tabular numerals, subscript-zero micro-pricing, and 90/9/1 semantic color restraint.

## 1. 90 / 9 / 1 color discipline

| Role | Token | Hex / Alpha | Usage |
| :--- | :--- | :--- | :--- |
| Canvas (90%) | `PgColors.BgCanvas` | `#090B0E` | Primary app canvas, window background, system bars |
| Surface layer 1 | `PgColors.Surface` | `#111419` | Primary cards, grouped list containers, bottom sheets, widget tiles |
| Surface layer 2 | `PgColors.SurfaceElevated` | `#181C23` | Active filter pills, secondary buttons, pressed highlights, nav indicator |
| Recessed input | `PgColors.SurfaceSubtle` | `#0D1014` | Text fields, signature copy blocks, inset rows |
| Hairline border (9%) | `PgColors.Border` | `#21262F` | Default `1dp` border for non-alert cards, sheets, and chips |
| Focused border | `PgColors.BorderStrong` | `#303744` | Active filter selection, specular top highlight, primary outline buttons |
| Hairline divider | `PgColors.Divider` | `#1A1E26` | `1dp` internal row dividers inside flat containers |
| Primary text | `PgColors.TextPrimary` | `#F3F5F7` | Titles, prices, active navigation labels |
| Secondary text | `PgColors.TextSecondary` | `#949EA9` | Healthy pool readings (`92 · Healthy`), metadata, subtitles (WCAG AA >= 6.5:1) |
| Muted text | `PgColors.TextMuted` | `#626C78` | Section headers, timestamps, inactive icons |
| Accent / priority (<=1%) | `PgColors.SeekerMint` | `#10B981` | Live SSE active dot, verified ownership check, `$SKR` subtle ring highlight, QR reticle |
| Positive delta | `PgColors.SafeGreen` | `#22C55E` | Positive price deltas and verified receipt signatures |
| Warning | `PgColors.WatchAmber` | `#F59E0B` | `WATCH` / `DEGRADED` pool warnings and `TEST DRILL` tags |
| Critical / emergency | `PgColors.CriticalRed` | `#EF4444` | `CRITICAL` alerts and the single emergency CTA per screen |

Color rules:

- Non-alert cards, healthy pool rows, and inactive chips use neutral `1dp` borders (`PgColors.Border`).
- Healthy pool rows display muted neutral readings (`92 · Healthy` in `TextSecondary`). Only `WATCH` (amber) and `CRITICAL` / `THIN` (red) use semantic color.
- Every CoinGecko-backed screen docks a slim `PinnedAttributionFooter` (`Data by CoinGecko API` and `Live Proof · N`) directly above the navigation or action bar so attribution stays visible without competing with list rows.
- Each viewport keeps one main focal element and at most one solid crimson emergency action.

## 2. v1.3.0 interface updates

### 2.1 Coil 3 token avatars and fallback rings
- `TokenAvatar` uses Coil 3 (`coil-compose` + `coil-network-okhttp`) backed by a shared application `ImageLoader` with memory cache (20% heap), `32 MiB` disk cache, `180ms` crossfade, and a standard Android browser `User-Agent` header so both CoinGecko and GeckoTerminal CDN icons load reliably.
- While loading, avatars render a dark animated shimmer circle (`#151921` to `#222834`) to prevent white flashes or layout pops.
- Both server and client strip placeholder icon URLs (`missing.png`, `missing_*`, `/missing`, blank or non-HTTP URLs) to `null`.
- Unlisted long-tail tokens without icons render a deterministic mint-hashed low-saturation gradient ring with a centered monogram instead of flat gray.
- Seeker native `$SKR` carries a subtle `1.4dp` emerald/specular ring accent without bright neon bleed.
- Tapping any pool row passes known `symbol`, `name`, `priceUsd`, `change24hPct`, `imageUrl`, and `poolHealthScore` into `TokenDetailScreen` for immediate first-frame rendering while the 4-point audit loads.

### 2.2 Subscript-zero micro-pricing
- Prices `0 < usd < 0.001` format with standard Unicode subscript zero counts (for example, `$0.00000001` -> `$0.0₇10`, `$0.00000177` -> `$0.0₅177`, `$0.00045` -> `$0.0₃45`).
- Prices `>= $0.001` keep fixed decimal formatting (`$0.007640`, `$59.0655`, `$43,885.66`), keeping right-aligned columns clean across both the app and the 4x2 widget.

### 2.3 Shield vertical budget and `$SKR` card
- The top bar holds the brand mark, a compact search toggle button (expanding an inline search input on demand without permanently spending vertical space), and `WalletCapsule`.
- Background `Drain Guard` status, toggle switch, and the crimson `Drain Drill` trigger share one unified protection control strip, reclaiming space so `$SKR` and 7 full pool rows sit cleanly above the fold on a 1080x2400 screen with zero subtitle truncation.
- `SeekerNativeShieldCard` uses a `1dp` top specular gradient edge, `25sp` tabular price paired with an inline 24h delta capsule, a compact pool depth / 24h volume / pool age strip, explicit `Pool 92 · Healthy` labeling, and `Set Guard` / `Exit to USDC` actions.
- The pool list supports Material 3 `PullToRefreshBox` and renders structured shimmer skeleton rows during cold start or live search.

### 2.4 Score clarity and interactive OHLCV (`TokenDetailScreen`)
- Score labels separate pool liquidity health (`Pool Health`) from the deeper audit (`4-Point Audit`), showing `Pool Health 92` directly beneath the `4-Point Audit` ring when both are available.
- `OhlcvChartCanvas` adds `5m / 15m / 1h` period switching wired to `/api/v1/token/{mint}/ohlcv`, draws a Fritsch-Carlson monotone cubic Bezier price curve (zero overshoot) over a subdued dashed open-price baseline, supports both tap-to-pin and drag-to-scrub crosshair inspection with live price/time/volume readout, and fires light `TextHandleMove` haptic ticks as the inspected candle changes.
- `RISK CHECKLIST` sits as a flat single-layer list separated by `1dp` dividers instead of nested cards.

### 2.5 Scan and Alerts cleanup
- `ScanScreen` combines the Solana mint input, clipboard paste trigger, and `Audit` button in one compact bar. The empty state lists the three audit entry points (`CameraX QR Scanner`, `Paste from Clipboard`, `Android System Share Sheet`), and once an audit loads, the top bar compresses so the verdict leads the screen.
- `AlertsScreen` adds top filter pills (`All / Live Rules / Drills`), displays real `TokenAvatar` icons, a `3dp` left severity stripe, and a structured 2-line metrics summary. Only the newest alert renders a full-width crimson `Emergency Exit to USDC` button; older entries collapse to compact `Exit USDC` outline pills.

### 2.6 Micro-interactions, sheets, and transitions
- Bottom tab switches and detail screen navigation use `180-190ms` fade and subtle slide transitions with `PgEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)`.
- `ThresholdConfigSheet` provides 1-tap relative pool depth presets (`-15%`, `-30%`, `-50%` of live liquidity).
- Copy controls for mint addresses, wallet pubkeys, and MWA transaction signatures switch inline to `Copied` for `2.2s` with light haptic feedback.

### 2.7 Glance 4x2 home-screen widget
- Downloads, center-crops into circular `72x72px` PNGs with a subtle border ring, and caches token icons (`SKR / SOL / JUP / BONK`) under `filesDir/widget_icons/` during background refreshes so icons stay crisp offline (with deterministic circular monogram bitmap fallback when no remote icon exists).
## 3. v1.4.0 upgrades

### 3.1 Human-readable exit sizing and My Bags
- Removed raw atomic-unit inputs from `ThresholdConfigSheet` and `EmergencyExitSheet`. Both sheets accept human-readable token amounts alongside quick presets (`25% / 50% / MAX` when wallet balance is positive, or `$10 / $50 / $100` dry-run sizes on empty test wallets) and display a live `Jupiter vs CoinGecko` price spread readout.
- Added a `My Bags` filter pill to `ShieldScreen` backed by CoinGecko-enriched Solana RPC holdings (`amountUi`, USD value, tiered pool score) with a 1-tap `Arm All Bags` control and an informative zero-balance prompt linking directly into the Read-Only SGT Inspector.

### 3.2 Lock-screen alerts and overnight reliability
- Upgraded `GuardNotifications` with circular token bitmap `LargeIcon`s (via shared `TokenAvatarBitmapCache`), concise non-truncating titles, and two direct actions (`Emergency Exit` and `Audit Pool`).
- Added 15-minute `GuardKeepAliveWorker` WorkManager fallback, Android 15 `onTimeout` foreground-service handoff, `GuardBootReceiver` reboot recovery, a `DrainGuardTileService` Quick Settings tile, and static launcher shortcuts (`shortcuts.xml`) for `Scan QR Audit`, `Drain Drill`, and `Exit $SKR`.

### 3.3 Pool reverse lookup, order flow tape, and dynamic Glance widget
- `TokenDetailScreen` and `ScanScreen` display a `Resolved from pool` provenance line when auditing a Solana DEX pool URL or pool address, and `TokenDetailScreen` adds a two-tone buy/sell volume bar with a newest-first 5-row whale trade tape.
- The 4x2 Glance widget marks armed tokens with an inline `ARM` indicator and wires its active alert banner (`EXIT`) directly to `pocketguard://exit` using `latestAlert`.
- `WalletProfileSheet` adds a collapsible `Inspect any pubkey (Read-Only SGT Check)` panel for zero-balance reviewers without granting priority polling without an MWA Ed25519 signature, and `EmergencyExitSheet` receipts include `Open on Solscan` (mainnet) and `Share Receipt`.
