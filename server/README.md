# PocketGuard Seeker Backend

PocketGuard is a Solana Seeker mobile app that monitors on-chain pool liquidity drain, whale sell pressure, and token authority risks for Solana long-tail tokens, then builds unsigned Jupiter emergency-exit transactions to USDC for Mobile Wallet Adapter (MWA) signing.

This directory contains the production backend proxy deployed at https://pocketguard.thecode.blog. Keeping the CoinGecko Analyst API key on this server prevents any key exposure inside the compiled Android APK.

The native Kotlin Jetpack Compose + MWA Android client lives in its own Gradle workspace (`D:\myStudy\AndroidProjects\pocketguard-seeker`), generated from `npx solana-mobile@latest create` (`kotlin-compose-minimal`) and connected to this backend.

Data by CoinGecko API.

## How CoinGecko API is used

All CoinGecko Pro endpoints run server-side through `lib/coingecko.mjs` with `x-cg-pro-api-key` loaded from `.env` and cached in memory to stay comfortably within rate limits.

- `GET /onchain/pools/megafilter` and `/onchain/networks/solana/tokens/{mint}/pools` power the live Seeker watchlist led by `$SKR` (`SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`), with homoglyph spoof and inflated-reserve filtering.
- `GET /onchain/networks/solana/tokens/{mint}/info`, `/pools`, `/top_holders`, and `/onchain/networks/solana/pools/{pool}/trades` power token risk audits, whale-sell monitoring, and Top-10 holder concentration checks.
- `GET /onchain/networks/solana/pools/{pool}/ohlcv/{timeframe}` supplies short-window candlestick data for mobile charts.
- `GET /onchain/search/pools` backs token search by symbol or mint address.

## How Solana is used

- Solana mainnet JSON-RPC (`lib/solana.mjs`) calls `getBalance`, `getTokenAccountsByOwner` (`encoding: "jsonParsed"`), and batched `getMultipleAccounts` to read live SOL, USDC, and `$SKR` holdings and verify Token-2022 Seeker Genesis Token (SGT) membership strictly via `tokenGroupMember.group == GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te`.
- Solana RPC `getAccountInfo` (`encoding: "jsonParsed"`) checks live mint authority and freeze authority directly on-chain for every audited SPL token.
- `POST /api/v1/wallet/challenge` and `POST /api/v1/wallet/verify-ownership` verify MWA Ed25519 signatures before granting verified SGT/SKR polling priority.
- `POST /api/v1/swap/emergency-exit/tx` calls Jupiter to build an unsigned Versioned Swap transaction from the target token to USDC, and always builds an independent sign-only Solana Memo preview transaction (`SOLANA_MEMO_PREVIEW_ONLY` fallback) so MWA signing works safely on empty test wallets or unroutable micro-caps.

## Endpoints

- `GET /api/health` returns proxy status, auth contract, and monitor metrics.
- `GET /api/v1/openapi.json` returns the OpenAPI 3.1 schema.
- `POST /api/v1/device/register` issues an HMAC-signed `deviceId` and `deviceToken` (`X-Device-Token`).
- `POST /api/v1/wallet/challenge` and `POST /api/v1/wallet/verify-ownership` verify MWA Ed25519 wallet ownership for an authenticated device.
- `GET /api/v1/watchlist/featured` returns live Solana pools led by `$SKR`.
- `GET /api/v1/search?q=<query>` searches Solana pools and mints.
- `GET /api/v1/token/:mint/audit` returns combined CoinGecko on-chain data, holder concentration, recent trades, and Solana RPC authority status (degrading to `DEGRADED`/`UNKNOWN` when feeds are missing).
- `GET /api/v1/token/:mint/ohlcv?timeframe=minute&aggregate=5` returns OHLCV candles for the token's primary pool.
- `GET /api/v1/widget/summary` returns compact payload fields for Android Glance home-screen widgets (binds private alerts when a valid `X-Device-Token` is sent).
- `GET /api/v1/wallet/:pubkey/seeker-profile` verifies SGT ownership and `$SKR` balances on Solana mainnet.
- `GET / POST /api/v1/guard/rules` and `DELETE /api/v1/guard/rules/:mint` manage authenticated per-device pool-drain, 5m drawdown, and whale-sell alert rules.
- `GET /api/v1/guard/alerts` and `GET /api/v1/guard/stream` deliver authenticated alerts via polling and Server-Sent Events (SSE).
- `POST /api/v1/guard/test-drill` triggers a live-quoted `TEST DRILL` event for an authenticated device to verify Android lock-screen vibration and notification actions.
- `POST /api/v1/swap/emergency-exit/quote` and `POST /api/v1/swap/emergency-exit/tx` quote and construct unsigned MWA transactions with explicit `txMode`, `canBroadcastSwap`, and `recommendedSignAction`.

## Local setup

Requirements: Node.js 22+ and a CoinGecko Pro/Analyst API key.

```bash
cp .env.example .env
# Set COINGECKO_API_KEY in .env
npm install
npm test
npm start
```

The server listens on `http://127.0.0.1:8441` by default.
