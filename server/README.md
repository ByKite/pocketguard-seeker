# PocketGuard Seeker Backend

This directory contains the Hono and Node.js 22 backend proxy deployed at https://pocketguard.thecode.blog (`v1.3.0`). Keeping the CoinGecko API key on the server keeps credentials out of the Android APK, applies per-IP rate limiting and short-TTL caching, and runs the per-device background monitor loop.

The native Kotlin Jetpack Compose and MWA 2.2.1 Android app lives in `android/` in the public repository (local Gradle workspace `D:\myStudy\AndroidProjects\pocketguard-seeker`), scaffolded from `npx solana-mobile@latest create` (`kotlin-compose-minimal`).

Data by CoinGecko API (https://www.coingecko.com/en/api).

## How CoinGecko API is used

All CoinGecko Pro queries run server-side in `lib/coingecko.mjs` with `x-cg-pro-api-key` loaded from `.env` and short-TTL in-memory caching.

- `GET /onchain/pools/megafilter` and `GET /onchain/search/pools` pass `include=base_token,quote_token` so pool rows include verified token metadata and `imageUrl` from JSON:API `included` entries. When a pool is still missing an avatar URL, a single batched `GET /onchain/networks/solana/tokens/multi/{addresses}` request fills the remaining mints and records its proof entry. Placeholder URLs containing `missing.png` or `/missing` normalize to `null`.
- `GET /onchain/networks/solana/tokens/{mint}/pools` powers the featured watchlist led by `$SKR` (`SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`), resolving the target token's exact base or quote side price and filtering homoglyph spoof tokens and reserve outliers.
- `GET /onchain/networks/solana/tokens/{mint}/info`, `/pools`, `/top_holders`, and `/onchain/networks/solana/pools/{pool}/trades` feed the 4-point risk audit (pool liquidity depth, Top-10 holder concentration, mint/freeze authorities, and sell-side flow) and the background monitor.
- `GET /onchain/networks/solana/pools/{pool}/ohlcv/{timeframe}?token=base|quote` returns target-side candles across `5m`, `15m`, and `1h` intervals for mobile charts.

## How Solana is used

- `lib/solana.mjs` calls Solana mainnet JSON-RPC `getBalance`, `getTokenAccountsByOwner` (`encoding: "jsonParsed"`), and batched `getMultipleAccounts` to read SOL, USDC, and `$SKR` balances and verify Token-2022 Seeker Genesis Token (SGT) membership via `tokenGroupMember.group == GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te`.
- `getAccountInfo` (`encoding: "jsonParsed"`) inspects live SPL mint and freeze authorities on-chain for every audited token.
- `POST /api/v1/wallet/challenge` and `POST /api/v1/wallet/verify-ownership` verify MWA Ed25519 signatures before binding a wallet to a device and moving verified SGT or `$SKR` holders from the 30-second standard polling loop to the 10-second priority loop.
- `POST /api/v1/swap/emergency-exit/tx` requests an unsigned Versioned Swap transaction from Jupiter to USDC (`EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v`). When a micro-cap has no route or the quote fails, the server returns an independent sign-only Solana Memo preview (`SOLANA_MEMO_PREVIEW_ONLY`, `canBroadcastSwap: false`) so the Android app never presents a dry run as a broadcastable swap.

## Persistence and alert payloads

- Guard rules, recent alert history, and verified wallet ownership bindings write atomically to disk via `STATE_FILE` (default `/app/data/guard-state.json` and sibling `verified-wallets.json`, mode `0600`) so active monitors survive container restarts.
- Live threshold alerts (`LIQUIDITY_THRESHOLD_BREACH`, `RAPID_POOL_DRAIN`, `WHALE_SELL_SPIKE`) and `TEST DRILL` events carry `poolAddress`, token `imageUrl`, rule thresholds, and a live Jupiter USDC output estimate when available.

## Endpoints

- `GET /api/health` returns proxy status, version (`1.3.0`), CoinGecko telemetry, monitor stats, and persistence status.
- `GET /api/v1/openapi.json` serves the OpenAPI 3.1 schema.
- `GET /privacy` serves the public privacy policy page.
- `POST /api/v1/device/register` issues an HMAC-SHA256 `deviceId` and `deviceToken` (`X-Device-Token`).
- `POST /api/v1/wallet/challenge` and `POST /api/v1/wallet/verify-ownership` verify MWA Ed25519 wallet ownership for the authenticated device.
- `GET /api/v1/watchlist/featured` returns live Solana pools led by `$SKR` with token avatars.
- `GET /api/v1/search?q=<query>` searches Solana pools and mints with token avatars.
- `GET /api/v1/token/:mint/audit` returns the 4-point CoinGecko and Solana RPC risk audit (degrading to `DEGRADED` or `UNKNOWN` when upstream feeds are missing).
- `GET /api/v1/token/:mint/ohlcv?timeframe=minute&aggregate=5` returns target-side OHLCV candles (`5m`, `15m`, `1h`).
- `GET /api/v1/widget/summary` returns compact `SKR`, `SOL`, `JUP`, and `BONK` data with real token `imageUrl`s for Android Glance home-screen widgets, plus device alert counts when a valid `X-Device-Token` is sent.
- `GET /api/v1/wallet/:pubkey/seeker-profile` checks SGT and `$SKR` balances on Solana mainnet and reports ownership verification status when authenticated.
- `GET / POST /api/v1/guard/rules` and `DELETE /api/v1/guard/rules/:mint` manage authenticated per-device pool floor, 5-minute drawdown, and whale-sell rules.
- `GET /api/v1/guard/alerts` and `GET /api/v1/guard/stream` deliver authenticated alerts via polling and Server-Sent Events (SSE).
- `POST /api/v1/guard/test-drill` fires a live-quoted `TEST DRILL` event to test Android lock-screen vibration and notification actions.
- `POST /api/v1/swap/emergency-exit/quote` and `POST /api/v1/swap/emergency-exit/tx` quote and construct unsigned MWA exit transactions with explicit `txMode`, `canBroadcastSwap`, and `recommendedSignAction`.

## Local setup

Requires Node.js 22+ and a CoinGecko Pro or Analyst API key.

```bash
cp .env.example .env
# Set COINGECKO_API_KEY in .env
npm install
npm test
npm start
```

The server listens on `http://127.0.0.1:8441` by default (`npm test` runs 11 automated tests covering auth, token avatar backfill and placeholder filtering, risk degradation, whale sells, threshold alerts, and disk persistence).
