# PocketGuard

PocketGuard is a native Android app for Solana Seeker built with Kotlin, Jetpack Compose, and Mobile Wallet Adapter (MWA 2.2.1). It monitors Solana long-tail pools and `$SKR` for sudden liquidity drains, whale sell spikes, and token authority risks, then sends a high-priority lock-screen notification with a direct button to sign a Jupiter swap back to USDC.

- Live backend gateway: https://pocketguard.thecode.blog
- Direct APK download (`v1.3.0`): https://github.com/ByKite/pocketguard-seeker/releases/download/v1.3.0/PocketGuard-v1.3.0-debug.apk
- Release page and SHA-256: https://github.com/ByKite/pocketguard-seeker/releases/tag/v1.3.0
- Privacy policy: https://pocketguard.thecode.blog/privacy

Data by CoinGecko API (https://www.coingecko.com/en/api).

## Why mobile

When a long-tail pool drains while you are away from a computer, opening a mobile browser, reloading a portfolio tab, and assembling a swap route takes too long. PocketGuard keeps an Android foreground service connected over Server-Sent Events (SSE) during active guard sessions so alerts wake the lock screen with vibration. It also pins a 4x2 Glance widget with live token icons and pool depth to the home screen, scans QR codes or Android Share Sheet links before a trade, and launches MWA straight from the notification action while private keys stay inside the wallet app.

## Screenshots

| Shield home (`$SKR` + live pools) | Verified MWA ownership | Lock-screen alert action |
| :---: | :---: | :---: |
| ![Shield home](android/publishing/screenshots/01-shield-home.png) | ![MWA ownership verified](android/publishing/screenshots/10-wallet-mwa-verified.png) | ![Lock-screen alert](android/publishing/screenshots/05-lockscreen-alert.png) |

| Token 4-point audit + OHLCV crosshair | Real SSE alert timeline | Verified MWA exit receipt |
| :---: | :---: | :---: |
| ![Token detail](android/publishing/screenshots/03-token-detail.png) | ![Alerts timeline](android/publishing/screenshots/08-alerts-timeline.png) | ![MWA exit receipt](android/publishing/screenshots/07-mwa-exit-receipt.png) |

| Scan before you buy | Live API provenance log | 4x2 Glance home widget |
| :---: | :---: | :---: |
| ![Scan audit](android/publishing/screenshots/04-scan-audit.png) | ![Live proof](android/publishing/screenshots/02-live-proof.png) | ![Glance widget](android/publishing/screenshots/09-glance-widget.png) |

## Install and test the APK

1. Download [`PocketGuard-v1.3.0-debug.apk`](https://github.com/ByKite/pocketguard-seeker/releases/download/v1.3.0/PocketGuard-v1.3.0-debug.apk) and install it on a Solana Seeker phone or an Android API 35 emulator (`adb install -r PocketGuard-v1.3.0-debug.apk`). Grant notification permission (`POST_NOTIFICATIONS`) when prompted so foreground alerts can appear.
2. Install an MWA-compatible wallet on the same device (Seed Vault, Phantom, or Solflare on hardware, or the Solana Mobile Fake Wallet on an emulator).
3. Open PocketGuard and tap `Connect MWA` in the top bar. The app connects on `solana:mainnet` and checks your wallet's SOL, USDC, `$SKR`, and Token-2022 Seeker Genesis Token (SGT) holdings through the backend proxy.
4. Tap the connected wallet badge in the top bar and run `Verify Ownership via MWA`. Signing the server challenge via MWA `signMessages` completes Ed25519 verification on the backend and moves verified SGT or `$SKR` holders from the 30-second standard polling loop to the 10-second priority loop.
5. Test alerts in two ways:
   - Instant drill: tap `Drain Drill` inside the Drain Guard control strip on the Shield tab to push a live-quoted `TEST DRILL` alert over SSE with Android lock-screen vibration.
   - Real threshold trigger: tap `Set Guard` on the Seeker (`$SKR`) card to pick a one-tap relative floor preset (`-15% / -30% / -50%`), or enter a liquidity floor above the current pool depth and save. Within one polling cycle the backend detects the live CoinGecko depth breach and pushes a `LIVE RULE` notification over SSE with the pool address, floor value, alert ID, and live Jupiter USDC estimate.
6. Tap `Emergency Exit to USDC` from the notification or Alerts tab. Funded wallets with a live Jupiter route can choose `Sign & Send Swap (Mainnet)`. Empty test wallets or Fake Wallet use Safe Sign Mode (`JUPITER_V0_SAFE_SIGN`), signing the unsigned transaction via MWA without broadcasting and displaying a Base58 signature receipt labeled `Not Broadcast`.
7. Tap any pool row to open its `4-Point Audit`, switch OHLCV periods (`5m / 15m / 1h`), and tap or drag the curve to inspect exact candle price, timestamp, and volume. Open the `Scan` tab for CameraX QR scans, clipboard auto-extraction, or Android Share Sheet links, and pin the 4x2 PocketGuard Shield widget to track `$SKR`, `SOL`, `JUP`, and `BONK` with cached circular avatars on the home screen.

## How CoinGecko API is used

No CoinGecko API key is compiled into the Android APK. All market and on-chain queries go through `server/lib/coingecko.mjs` with `x-cg-pro-api-key` stored only on the server, paired with per-IP rate limiting and short-TTL response caching.

- `GET /onchain/pools/megafilter` and `GET /onchain/search/pools` request `include=base_token,quote_token` so every pool row includes token metadata and `imageUrl`, backed by a single batched `GET /onchain/networks/solana/tokens/multi/{addresses}` lookup whenever an icon is absent from `included`. CoinGecko `missing.png` placeholders normalize to `null`, and the Android app loads icons with Coil 3 disk caching and mint-hashed monogram fallbacks.
- `GET /onchain/networks/solana/tokens/{mint}/pools` powers the Shield watchlist led by `$SKR` (`SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`), resolving the target token's base or quote side price, computing the `Pool Health` tier (`Healthy`, `Watch`, or `Thin`), formatting sub-`$0.001` prices in subscript-zero notation (for example `$0.0₅177`), and filtering homoglyph spoof tokens and inflated reserve outliers.
- `GET /onchain/networks/solana/tokens/{mint}/info`, `/pools`, `/top_holders`, and `/onchain/networks/solana/pools/{pool}/trades` compute the `4-Point Audit` on the token detail screen (pool liquidity depth, Top-10 holder share, mint and freeze authorities, and sell-side trade flow) and populate the `Live Proof` drawer.
- `GET /onchain/networks/solana/pools/{pool}/ohlcv/{timeframe}?token=base|quote` supplies target-side `5m`, `15m`, and `1h` candles for interactive token charts.

When an upstream feed is unavailable or times out, both the backend and Android client downgrade the grade to `DEGRADED` or `UNKNOWN` and render missing holder, trade-flow, or authority tiles as `Unavailable` or `Unverified` instead of green `SAFE`. Every CoinGecko-backed screen docks a slim `Data by CoinGecko API` bar with a `Live Proof` drawer trigger above the bottom navigation or action footer.

## How Solana is used

- Mobile Wallet Adapter (`com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.2.1` + `seeker-connect:0.2.0`) handles wallet authorization (`solana:mainnet`), off-chain Ed25519 ownership proofs (`signMessages`), Safe Sign dry runs (`signTransactions`), and funded mainnet swaps (`signAndSendTransactions`). Private keys stay inside Seed Vault or the user's wallet app.
- Solana mainnet JSON-RPC (`server/lib/solana.mjs`) calls `getBalance`, `getTokenAccountsByOwner` (`encoding: "jsonParsed"`), and batched `getMultipleAccounts` to read SOL, USDC, and `$SKR` balances and verify Seeker Genesis Token (SGT) membership via `tokenGroupMember.group == GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te`.
- Solana RPC `getAccountInfo` (`encoding: "jsonParsed"`) inspects live SPL mint authority and freeze authority directly on-chain for every audited token.
- Jupiter Swap API (`lite-api.jup.ag/swap/v1/quote` and `/swap`) builds unsigned Versioned Swap transactions into USDC (`EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v`). If a micro-cap has no live route or quoting fails, the server returns an independent sign-only Solana Memo preview (`SOLANA_MEMO_PREVIEW_ONLY`, `canBroadcastSwap: false`) so the UI never presents a dry run as a mainnet swap.

## Security, persistence, and device isolation

- Each Android install registers via `POST /api/v1/device/register` and receives an HMAC-SHA256 `X-Device-Token` that isolates watch rules, alert feeds, SSE streams, drills, and widget alert counts.
- Guard rules, recent alert history, and verified Ed25519 wallet ownership bindings write atomically to disk on the server (`guard-state.json` and `verified-wallets.json`, mode `0600`) so active monitors survive restarts.
- Scanning all 1,477 entries inside the compiled `PocketGuard-v1.3.0-debug.apk` (25,740,669 bytes / 24.55 MiB, SHA-256 `d532f0267c30718777c5473ec1bbcfc2f84a2d3e12840180225decec09ba0736`) confirms zero CoinGecko key material (`CG-`, `x-cg-pro-api-key`, `x-cg-demo-api-key`) or private keys in the package.
- Solana dApp Store listing metadata (`version_code: 4`, `version: 1.3.0`), 512x512 icon, and store screenshots live in `android/publishing/config.yaml` (production dApp Store publication requires signing a release APK with a dedicated release keystore).

## Repository layout

- `android/`: Native Kotlin Jetpack Compose app scaffolded from `npx solana-mobile@latest create` (`kotlin-compose-minimal`), including Coil 3 disk-cached avatars, MWA 2.2.1 integration, Foreground SSE service, 4x2 Glance widget with cached circular icons, CameraX + ZXing QR scanner, `DESIGN.md`, 19 JVM unit tests, and `publishing/` dApp Store metadata.
- `server/`: Hono + Node.js 22 backend proxy (`v1.3.0`) deployed at https://pocketguard.thecode.blog with Docker Compose healthcheck, disk persistence, OpenAPI 3.1 schema, and 11 automated tests.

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
./gradlew testDebugUnitTest assembleDebug
```

This runs the 19 JVM unit tests (`testDebugUnitTest`) and builds `android/app/build/outputs/apk/debug/app-debug.apk`. By default it talks to `https://pocketguard.thecode.blog`; change `PocketGuardConstants.BASE_URL` in `app/src/main/java/com/pocketguard_seeker/data/Models.kt` to target a local backend.

## License

MIT. See [LICENSE](LICENSE).
