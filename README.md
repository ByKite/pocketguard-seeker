# PocketGuard

PocketGuard is a native Android app for Solana Seeker built with Kotlin, Jetpack Compose, and Mobile Wallet Adapter (MWA 2.2.1). It monitors Solana long-tail pools and `$SKR` for sudden liquidity drains, whale sell spikes, and token authority risks, then sends a high-priority lock-screen notification with a direct button to sign a Jupiter swap back to USDC.

- Live backend gateway (`v1.4.0`): https://pocketguard.thecode.blog
- Signed Release APK (`v1.4.0`, `4.30 MiB`): https://github.com/ByKite/pocketguard-seeker/releases/download/v1.4.0/PocketGuard-v1.4.0-release.apk
- Release page, SHA-256, and signing certificate: https://github.com/ByKite/pocketguard-seeker/releases/tag/v1.4.0
- Demo video (`2:54`, recorded on `v1.3.0`; live backend and signed APK are `v1.4.0`): https://youtu.be/T2lQF2fdulQ
- Privacy policy: https://pocketguard.thecode.blog/privacy

Data by CoinGecko API (https://www.coingecko.com/en/api).

## Why mobile

When a long-tail pool drains while you are away from a computer, opening a mobile browser, reloading a portfolio tab, and assembling a swap route takes too long. PocketGuard keeps an Android foreground service connected over Server-Sent Events (SSE), backed by a 15-minute `WorkManager` keep-alive worker, a `RECEIVE_BOOT_COMPLETED` reboot receiver, an Android Quick Settings Tile (`Drain Guard`), and launcher app shortcuts so active guard sessions stay alive overnight. It also pins a 4x2 Glance widget with live token icons, guarded indicators, and an active alert exit banner to the home screen, scans QR codes or Android Share Sheet links (including GeckoTerminal pool URLs) before a trade, and launches MWA straight from the notification action while private keys stay inside the wallet app.

## What changed in v1.4.0

1. Signed R8 Release APK (`4.30 MiB`): switched from a `24.55 MiB` debug APK to a release-signed (`4096`-bit RSA, APK Signature Scheme v2 + v3) R8-shrunk APK (`4,512,089` bytes, 82.5% smaller) with `cert_fingerprint` populated in `android/publishing/config.yaml`.
2. Portfolio-aware Shield (`My Bags`, `Long-Tail`, `Guarded`): connected wallet SPL and Token-2022 holdings are valued via CoinGecko on the server and surfaced directly on Shield alongside live pool health tiers and quick guard controls.
3. Overnight Android reliability: added `GuardKeepAliveWorker` (`WorkManager` 15-minute periodic watchdog), `GuardBootReceiver` (auto-restarts active monitoring after reboot), `DrainGuardTileService` (Android Quick Settings Tile), and launcher shortcuts (`Scan QR Audit` and `Drain Drill`).
4. Trading and inspection depth: added automatic pool-address reverse lookup for pasted GeckoTerminal Solana pool URLs, a live Order Flow and Whale Tape panel on token detail screens, human-readable token input with `$10 / $50 / $100` dry-run presets in threshold and exit sheets, live `Jupiter vs CoinGecko` exit spread telemetry, and an Android `Share Receipt` action on MWA exit receipts.
5. Lock-screen and widget polish: lock-screen notifications now render circular token avatars (`LargeIcon`) alongside `Emergency Exit` and `Audit Pool` actions, and the 4x2 Glance widget highlights armed tokens and renders a direct `EXIT ->` alert banner when an alert is active.

## Screenshots (`v1.4.0` signed Release APK on Pixel 8 API 35 + Fake Wallet)

| Shield home (`$SKR` + `My Bags` + tiered scores) | Verified MWA ownership | Lock-screen alert with token icon |
| :---: | :---: | :---: |
| ![Shield home](android/publishing/screenshots/01-shield-home.png) | ![MWA ownership verified](android/publishing/screenshots/10-wallet-mwa-verified.png) | ![Lock-screen alert](android/publishing/screenshots/05-lockscreen-alert.png) |

| Token 4-point audit + OHLCV + Whale Tape | Real SSE alert timeline | Verified MWA exit receipt + Share |
| :---: | :---: | :---: |
| ![Token detail](android/publishing/screenshots/03-token-detail.png) | ![Alerts timeline](android/publishing/screenshots/08-alerts-timeline.png) | ![MWA exit receipt](android/publishing/screenshots/07-mwa-exit-receipt.png) |

| Pool URL reverse lookup scan | Live API provenance log | 4x2 Glance widget with alert banner |
| :---: | :---: | :---: |
| ![Scan audit](android/publishing/screenshots/04-scan-audit.png) | ![Live proof](android/publishing/screenshots/02-live-proof.png) | ![Glance widget](android/publishing/screenshots/09-glance-widget.png) |

## Install and test the APK

1. Download [`PocketGuard-v1.4.0-release.apk`](https://github.com/ByKite/pocketguard-seeker/releases/download/v1.4.0/PocketGuard-v1.4.0-release.apk) and install it on a Solana Seeker phone or an Android API 35 emulator (`adb install -r PocketGuard-v1.4.0-release.apk`). Grant notification permission (`POST_NOTIFICATIONS`) when prompted so foreground alerts can appear.
2. Install an MWA-compatible wallet on the same device (Seed Vault, Phantom, or Solflare on hardware, or the Solana Mobile Fake Wallet on an emulator).
3. Open PocketGuard and tap `Connect MWA` in the top bar. The app connects on `solana:mainnet`, loads your wallet's SOL, USDC, `$SKR`, and SPL / Token-2022 holdings valued via CoinGecko, and checks Token-2022 Seeker Genesis Token (SGT) membership through the backend proxy.
4. Tap the connected wallet badge in the top bar and run `Verify Ownership via MWA`. Signing the server challenge via MWA `signMessages` completes Ed25519 verification on the backend and moves verified SGT or `$SKR` holders from the 30-second standard polling loop to the 10-second priority loop.
5. Test alerts in two ways:
   - Instant drill: tap `Drain Drill` inside the Drain Guard control strip on the Shield tab (or long-press the app icon and tap `Drain Drill`) to push a live-quoted `TEST DRILL` alert over SSE with Android lock-screen vibration and a circular token `LargeIcon`.
   - Real threshold trigger: tap `Set Guard` on the Seeker (`$SKR`) card to pick a one-tap relative floor preset (`-15% / -30% / -50%`), adjust the human-readable exit size (or tap `$10 / $50 / $100 Dry-Run`), or enter a liquidity floor above the current pool depth and save. Within one polling cycle the backend detects the live CoinGecko depth breach and pushes a `LIVE RULE` notification over SSE with the pool address, floor value, alert ID, and live Jupiter USDC estimate.
6. Tap `Emergency Exit` from the notification, widget banner, or Alerts tab. The quote sheet shows live `Jupiter vs CoinGecko` spread alongside estimated USDC output. Funded wallets with a live Jupiter route can choose `Sign & Send Swap (Mainnet)`. Empty test wallets or Fake Wallet use Safe Sign Mode (`JUPITER_V0_SAFE_SIGN`), signing the unsigned transaction via MWA without broadcasting and displaying a Base58 signature receipt labeled `Not Broadcast` with a `Share Receipt` action.
7. Tap any pool row to open its `4-Point Audit`, inspect `Live Order Flow & Whale Tape`, switch OHLCV periods (`5m / 15m / 1h`), and drag the curve for exact candle price, timestamp, and volume. Open `Scan` to scan a QR code or paste a GeckoTerminal Solana pool URL (for example `https://www.geckoterminal.com/solana/pools/VY1ZQXjqBwvuWgVfTfhqanJe96GGoQrX7xZZDrWPGiT`) to see automatic pool-to-token reverse lookup, and pin the 4x2 PocketGuard Shield widget to track guarded tokens and active alerts on the home screen.

## How CoinGecko API is used

No CoinGecko API key is compiled into the Android APK. All market and on-chain queries go through `server/lib/coingecko.mjs` with `x-cg-pro-api-key` stored only on the server, paired with per-IP rate limiting and short-TTL response caching.

- `GET /onchain/pools/megafilter` and `GET /onchain/search/pools` request `include=base_token,quote_token` so every pool row includes token metadata and `imageUrl`, backed by a single batched `GET /onchain/networks/solana/tokens/multi/{addresses}` lookup whenever an icon is absent from `included`. CoinGecko `missing.png` placeholders normalize to `null`, and the Android app loads icons with Coil 3 disk caching and mint-hashed monogram fallbacks.
- `GET /onchain/networks/solana/tokens/{mint}/pools` powers the Shield watchlist led by `$SKR` (`SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`), resolving the target token's base or quote side price, scoring pools into tiered `Pool Health` bands based on liquidity depth and 24-hour volume, formatting sub-`$0.001` prices in subscript-zero notation (for example `$0.0₅188`), and filtering homoglyph spoof tokens and inflated reserve outliers.
- `GET /onchain/networks/solana/pools/{pool}` resolves pasted Solana pool addresses and GeckoTerminal pool URLs back to the underlying token mint so users can audit a pool link directly without hunting for a mint address.
- `GET /onchain/networks/solana/tokens/{mint}/info`, `/pools`, `/top_holders`, and `/onchain/networks/solana/pools/{pool}/trades` compute the `4-Point Audit` on the token detail screen (pool liquidity depth, Top-10 holder share, mint and freeze authorities, and sell-side trade flow), render the `Live Order Flow & Whale Tape`, and populate the `Live Proof` drawer.
- `GET /onchain/networks/solana/pools/{pool}/ohlcv/{timeframe}?token=base|quote` supplies target-side `5m`, `15m`, and `1h` candles for interactive token charts.
- `GET /onchain/networks/solana/tokens/multi/{addresses}` values connected SPL and Token-2022 holdings for `My Bags` and provides the reference CoinGecko price for `Jupiter vs CoinGecko` exit spread calculations.

When an upstream feed is unavailable or times out, both the backend and Android client downgrade the grade to `DEGRADED` or `UNKNOWN` and render missing holder, trade-flow, or authority tiles as `Unavailable` or `Unverified` instead of green `SAFE`. Every CoinGecko-backed screen docks a slim `Data by CoinGecko API` bar with a `Live Proof` drawer trigger above the bottom navigation or action footer.

## How Solana is used

- Mobile Wallet Adapter (`com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.2.1` + `seeker-connect:0.2.0`) handles wallet authorization (`solana:mainnet`), off-chain Ed25519 ownership proofs (`signMessages`), Safe Sign dry runs (`signTransactions`), and funded mainnet swaps (`signAndSendTransactions`). Private keys stay inside Seed Vault or the user's wallet app.
- Solana mainnet JSON-RPC (`server/lib/solana.mjs`) calls `getBalance`, `getTokenAccountsByOwner` (`encoding: "jsonParsed"`), and batched `getMultipleAccounts` to read SOL, USDC, `$SKR`, and SPL / Token-2022 holdings and verify Seeker Genesis Token (SGT) membership via `tokenGroupMember.group == GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te`.
- Solana RPC `getAccountInfo` (`encoding: "jsonParsed"`) inspects live SPL mint authority and freeze authority directly on-chain for every audited token.
- Jupiter Swap API (`lite-api.jup.ag/swap/v1/quote` and `/swap`) quotes human-readable or atomic exit sizes and builds unsigned Versioned Swap transactions into USDC (`EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v`) while reporting live `Jupiter vs CoinGecko` price spread. If a micro-cap has no live route or quoting fails, the server returns an independent sign-only Solana Memo preview (`SOLANA_MEMO_PREVIEW_ONLY`, `canBroadcastSwap: false`) so the UI never presents a dry run as a mainnet swap.

## Security, release signing, and device isolation

- Each Android install registers via `POST /api/v1/device/register` and receives an HMAC-SHA256 `X-Device-Token` that isolates watch rules, alert feeds, SSE streams, drills, and widget alert state.
- Guard rules, recent alert history, and verified Ed25519 wallet ownership bindings write atomically to disk on the server (`guard-state.json` and `verified-wallets.json`, mode `0600`) so active monitors survive restarts.
- `PocketGuard-v1.4.0-release.apk` (`4,512,089` bytes / `4.30 MiB`, `versionCode: 5`, SHA-256 `f58719115da4cc4e00222bb1a644bb0e798af0b54ecd56663ab85cd0d2b3c064`) is built with R8 code and resource shrinking and signed with a dedicated 4096-bit RSA release keystore (APK Signature Scheme v2 + v3, certificate SHA-256 `ad1f156647b084302fcad5ee330b02b4414ee45161bba3af9b53d3783391b988`).
- Scanning all `1,130` entries inside `PocketGuard-v1.4.0-release.apk` confirms zero CoinGecko key material (`CG-`, `x-cg-pro-api-key`, `x-cg-demo-api-key`) or private keys in the package.
- Solana dApp Store listing metadata (`version_code: 5`, `version: 1.4.0`, release `cert_fingerprint`), 512x512 icon, and store screenshots live in `android/publishing/config.yaml`.

## Repository layout

- `android/`: Native Kotlin Jetpack Compose app scaffolded from `npx solana-mobile@latest create` (`kotlin-compose-minimal`), including Coil 3 disk-cached avatars, MWA 2.2.1 integration, Foreground SSE service + `WorkManager` watchdog + `BootReceiver` + Quick Settings Tile + App Shortcuts, 4x2 Glance widget with cached circular icons and alert exit banner, CameraX + ZXing QR scanner, `DESIGN.md`, 22 JVM unit tests, and `publishing/` dApp Store metadata.
- `server/`: Hono + Node.js 22 backend proxy (`v1.4.0`) deployed at https://pocketguard.thecode.blog with Docker Compose healthcheck, disk persistence, OpenAPI 3.1 schema, and 18 automated tests.

## Local development

### Run the backend proxy

Requires Node.js 22+ and a CoinGecko Pro or Analyst API key.

```bash
cd server
cp .env.example .env
# Add COINGECKO_API_KEY in .env
npm install
npm test
npm start
```

The proxy listens on `http://127.0.0.1:8441` (`GET /api/health`, `GET /api/v1/openapi.json`, `GET /privacy`).

### Build and test the Android app

Requires JDK 21 and Android SDK (`compileSdk 37`; verified on an API 35 emulator with Solana Mobile Fake Wallet).

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

This runs the 22 JVM unit tests (`testDebugUnitTest`) and builds the R8 release APK (`android/app/build/outputs/apk/release/app-release.apk`). Supply `POCKETGUARD_STORE_FILE`, `POCKETGUARD_STORE_PASSWORD`, `POCKETGUARD_KEY_ALIAS`, and `POCKETGUARD_KEY_PASSWORD` (with `REQUIRE_RELEASE_SIGNING=1`) to sign with your release keystore. By default the app talks to `https://pocketguard.thecode.blog`; change `PocketGuardConstants.BASE_URL` in `app/src/main/java/com/pocketguard_seeker/data/Models.kt` to target a local backend.

## License

MIT. See [LICENSE](LICENSE).
