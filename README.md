# PocketGuard

PocketGuard is a native Android app for Solana Seeker built with Kotlin, Jetpack Compose, and Mobile Wallet Adapter (MWA 2.2.1). It watches Solana long-tail pools and `$SKR` for sudden liquidity drains, whale sell spikes, and token authority changes, then sends a high-priority lock-screen notification with a direct button to sign a Jupiter swap back to USDC.

Live backend gateway: https://pocketguard.thecode.blog
Download APK: https://github.com/ByKite/pocketguard-seeker/releases/tag/v1.0.0
Privacy policy: https://pocketguard.thecode.blog/privacy

Data by CoinGecko API (https://www.coingecko.com/en/api).

## Why mobile

Browser tabs close when you lock your phone. PocketGuard runs as a persistent Android foreground service over Server-Sent Events (SSE) so pool-drain alerts wake the lock screen with haptic vibration, puts a live 4x2 Glance widget on your home screen, lets you scan QR codes or Android Share Sheet links before buying a token, and opens MWA directly from the notification action to sign an exit transaction without leaving your wallet's key custody.

## Screenshots

| Shield home ($SKR + live pools) | Lock-screen drain alert | Verified MWA exit receipt | 4x2 Glance home widget |
| :---: | :---: | :---: | :---: |
| ![Shield home](android/publishing/screenshots/01-shield-home.png) | ![Lock-screen alert](android/publishing/screenshots/05-lockscreen-alert.png) | ![MWA exit receipt](android/publishing/screenshots/07-mwa-exit-receipt.png) | ![Glance widget](android/publishing/screenshots/09-glance-widget.png) |

## Install and test the APK

1. Download `PocketGuard-v1.0.0-debug.apk` from [Releases](https://github.com/ByKite/pocketguard-seeker/releases/tag/v1.0.0) and install it on a Solana Seeker phone or an Android emulator (`adb install PocketGuard-v1.0.0-debug.apk`).
2. Make sure an MWA-compatible wallet is installed on the same device (Seed Vault / Phantom / Solflare on hardware, or the Solana Mobile Fake Wallet on an emulator).
3. Open PocketGuard and tap `Connect MWA` in the top bar. The app connects on `solana:mainnet` and checks your wallet's SOL, USDC, `$SKR`, and Token-2022 Seeker Genesis Token (SGT) holdings via the backend proxy.
4. Tap `Run Lock-Screen Drain Drill` on the Shield tab. The backend quotes a real CoinGecko + Jupiter exit route for `$SKR`, pushes a `TEST DRILL` event over SSE, and raises an Android high-priority alert notification with vibration.
5. Tap `Emergency Exit to USDC` from the notification or Alerts tab. On funded wallets with a live Jupiter route you can choose `Sign & Send Swap (Mainnet)`. On empty test wallets or Fake Wallet, Safe Sign Mode signs the unsigned transaction via MWA without broadcasting and displays the Base58 transaction signature receipt.
6. Open the `Scan` tab to scan a mint QR code, paste a Solana mint address, or share a token URL from another app. Add the 4x2 PocketGuard Shield widget from the Android widget picker to keep `$SKR`, `SOL`, `JUP`, and `BONK` visible on your home screen.

## How CoinGecko API is used

No CoinGecko API key is bundled in the Android APK. All market and on-chain queries go through `server/lib/coingecko.mjs` with `x-cg-pro-api-key` kept on the server, rate limiting per IP, and short TTL response caching.

- `GET /onchain/pools/megafilter` and `/onchain/networks/solana/tokens/{mint}/pools` feed the Shield watchlist led by `$SKR` (`SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`), resolving the target token's exact base or quote side price and filtering homoglyph spoof tokens and inflated reserve outliers.
- `GET /onchain/networks/solana/tokens/{mint}/info`, `/pools`, `/top_holders`, and `/onchain/networks/solana/pools/{pool}/trades` compute the 4-point risk audit (pool liquidity depth, Top-10 holder concentration, mint and freeze authorities, and whale sell share) and feed the live proof drawer.
- `GET /onchain/networks/solana/pools/{pool}/ohlcv/{timeframe}?token=base|quote` supplies target-side short-window candles for token detail charts.
- `GET /onchain/search/pools` backs search by symbol or mint address.

When an upstream feed is missing or times out, both the server and Android client degrade the grade to `DEGRADED` or `UNKNOWN` and render missing holder, trade-flow, or authority tiles as `Unavailable` / `Unverified` instead of green `SAFE`.

## How Solana is used

- Mobile Wallet Adapter (`com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.2.1`) handles wallet connection (`solana:mainnet`), Ed25519 ownership challenge verification (`/api/v1/wallet/challenge` and `/api/v1/wallet/verify-ownership`), and transaction signing. Private keys stay inside Seed Vault or the user's wallet app.
- Solana mainnet JSON-RPC (`server/lib/solana.mjs`) queries `getBalance`, `getTokenAccountsByOwner` (`encoding: "jsonParsed"`), and batched `getMultipleAccounts` to read SOL, USDC, and `$SKR` balances and verify Seeker Genesis Token (SGT) membership strictly via `tokenGroupMember.group == GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te`.
- Solana RPC `getAccountInfo` (`encoding: "jsonParsed"`) verifies live SPL mint authority and freeze authority directly on-chain for every audited token.
- Jupiter Swap API (`lite-api.jup.ag/swap/v1/quote` and `/swap`) builds unsigned Versioned Swap transactions to exit into USDC (`EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v`). If a micro-cap has no route or the quote fails, the server returns an independent sign-only Solana Memo preview (`SOLANA_MEMO_PREVIEW_ONLY`) with `canBroadcastSwap: false` so the wallet UI never mistakes a dry run for a mainnet swap.

## Security and device isolation

- Each Android install registers via `POST /api/v1/device/register` and receives an HMAC-SHA256 `X-Device-Token` used to isolate watch rules, alerts, SSE streams, drills, and widget alert counts.
- Devices that verify wallet ownership via Ed25519 MWA challenge and hold a Seeker Genesis Token (SGT) or `$SKR` are promoted to the server's 10-second priority polling loop (standard devices poll every 30 seconds).
- Scanning the compiled `app-debug.apk` (SHA-256 `f0198cdc7e648ce94f8cb99cd6afce27b5338f717f75dbc5478a50a075e7ce7f`) confirms zero CoinGecko key material (`CG-`, `x-cg-pro-api-key`, `x-cg-demo-api-key`) inside the package.
- Solana dApp Store publishing metadata, 512x512 icon, and release signing instructions are ready in `android/publishing/config.yaml`.

## Repository layout

- `android/`: Native Kotlin Jetpack Compose app scaffolded from `npx solana-mobile@latest create` (`kotlin-compose-minimal`), including MWA wallet integration, Foreground SSE service, Glance widget, CameraX + ZXing QR scanner, unit tests, and `publishing/` dApp Store manifest.
- `server/`: Hono + Node.js 22 backend proxy deployed to https://pocketguard.thecode.blog with Docker Compose healthcheck, OpenAPI 3.1 schema, and automated tests.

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

Requires JDK 21 and Android SDK (API 35).

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. By default it connects to `https://pocketguard.thecode.blog`; you can point `PocketGuardConstants.BASE_URL` in `app/src/main/java/com/pocketguard_seeker/data/Models.kt` to a local proxy if needed.

## License

MIT. See [LICENSE](LICENSE).
