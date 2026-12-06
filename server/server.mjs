// PocketGuard Seeker Backend Proxy (Hono + Node 22 ESM)
// Keeps CoinGecko Analyst API key strictly server-side; serves Kotlin Android MWA client.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Hono } from 'hono';
import { cors } from 'hono/cors';
import { streamSSE } from 'hono/streaming';
import { serve } from '@hono/node-server';
import { z } from 'zod';
import packageInfo from './package.json' with { type: 'json' };
import {
  ATTRIBUTION,
  ATTRIBUTION_URL,
  KNOWN_MINTS,
  backfillPoolRowsTokenMeta,
  computeQuickPoolRiskScore,
  computeTokenRiskAudit,
  extractIncludedTokenMap,
  extractMintFromRelId,
  fetchFeaturedWatchlist,
  fetchMultiTokensMeta,
  fetchPoolByAddress,
  fetchPoolOhlcv,
  fetchPoolTrades,
  fetchTokenInfo,
  fetchTokenPools,
  fetchTokenTopHolders,
  getCoinGeckoStats,
  isCoinGeckoConfigured,
  normalizePoolRow,
  resolveMintFromPoolPayload,
  resolveTargetTokenPriceUsd,
  searchSolanaPools,
  selectBestPoolForMint,
  toNum,
} from './lib/coingecko.mjs';
import {
  SGT_GROUP_ADDRESS,
  buildEmergencyExitTransaction,
  computeEmergencyExitQuoteMetrics,
  fetchEmergencyExitQuoteContext,
  fetchJupiterQuote,
  fetchMintAuthorityInfo,
  fetchSeekerWalletProfile,
  isValidSolanaAddress,
} from './lib/solana.mjs';
import {
  alertBus,
  deleteRule,
  getAlerts,
  getMonitorStats,
  getRules,
  loadMonitorStateFromDisk,
  setDevicePriority,
  startMonitorLoop,
  triggerTestDrill,
  upsertRule,
} from './lib/monitor.mjs';
import {
  completeWalletChallenge,
  createWalletChallenge,
  extractRawTokenFromContext,
  isWalletVerifiedForDevice,
  issueDeviceCredentials,
  loadAuthStateFromDisk,
  verifyDeviceToken,
} from './lib/auth.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const { version } = packageInfo;

function loadLocalEnv() {
  const envPath = path.join(__dirname, '.env');
  if (!fs.existsSync(envPath)) return;
  for (const raw of fs.readFileSync(envPath, 'utf8').split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith('#')) continue;
    const eq = line.indexOf('=');
    if (eq <= 0) continue;
    const k = line.slice(0, eq).trim();
    const v = line.slice(eq + 1).trim().replace(/^['"]|['"]$/g, '');
    if (!(k in process.env)) process.env[k] = v;
  }
}

loadLocalEnv();

const startedAt = Date.now();
const rateWindow = new Map();
const DEFAULT_WIDGET_MINTS = [KNOWN_MINTS.SKR, KNOWN_MINTS.SOL, KNOWN_MINTS.JUP, KNOWN_MINTS.BONK];

const FAVICON_SVG =
  '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32"><rect width="32" height="32" rx="6" fill="#080b0f"/><path d="M16 5l9 4v7c0 5.5-3.8 9.8-9 11-5.2-1.2-9-5.5-9-11V9l9-4z" fill="none" stroke="#10b981" stroke-width="2.2"/><path d="M12.5 16.2l2.3 2.3 4.7-5" fill="none" stroke="#10b981" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>';

function checkRateLimit(ip, limitPerMin = 120) {
  const now = Date.now();
  const entry = rateWindow.get(ip);
  if (!entry || entry.resetAt <= now) {
    if (rateWindow.size > 2000) rateWindow.clear();
    rateWindow.set(ip, { count: 1, resetAt: now + 60_000 });
    return true;
  }
  entry.count += 1;
  return entry.count <= limitPerMin;
}

function authenticateDevice(c, { required = true, allowQuery = false } = {}) {
  const rawToken = extractRawTokenFromContext(c, { allowQuery });
  if (!rawToken) {
    if (!required) return { ok: true, authenticated: false, deviceId: null };
    return {
      ok: false,
      status: /** @type {const} */ (401),
      error: 'Valid device token required. Call POST /api/v1/device/register and send X-Device-Token.',
    };
  }
  const verified = verifyDeviceToken(rawToken);
  if (!verified.valid) {
    return {
      ok: false,
      status: /** @type {const} */ (401),
      error: 'Invalid or tampered device token.',
    };
  }
  return { ok: true, authenticated: true, deviceId: verified.deviceId };
}

async function tryResolvePoolMint(inputAddr, proofs) {
  try {
    const { data, proof } = await fetchPoolByAddress(inputAddr);
    const mint = resolveMintFromPoolPayload(data);
    if (mint !== inputAddr && isValidSolanaAddress(mint)) {
      proofs.push(proof);
      return mint;
    }
  } catch {
    // Keep the direct lookup's result if the pool index is unavailable.
  }
  return null;
}

async function fetchAuditSources(mint, proofs) {
  const [infoRes, poolsRes, holdersRes, rpcRes] = await Promise.allSettled([
    fetchTokenInfo(mint),
    fetchTokenPools(mint),
    fetchTokenTopHolders(mint, 10),
    fetchMintAuthorityInfo(mint),
  ]);
  const rpcMintInfo = rpcRes.status === 'fulfilled' ? rpcRes.value : null;
  for (const res of [infoRes, poolsRes, holdersRes]) {
    if (res.status === 'fulfilled') proofs.push(res.value.proof);
  }
  if (rpcMintInfo?.rpcProof) proofs.push(rpcMintInfo.rpcProof);
  return {
    tokenInfo: infoRes.status === 'fulfilled' ? infoRes.value.data : null,
    pools: poolsRes.status === 'fulfilled' ? poolsRes.value.data : null,
    topHolders: holdersRes.status === 'fulfilled' ? holdersRes.value.data : null,
    rpcMintInfo,
  };
}

const solanaAddressSchema = z
  .string()
  .trim()
  .refine(isValidSolanaAddress, { message: 'Invalid Solana Base58 address' });

const ruleSchema = z.object({
  tokenMint: solanaAddressSchema,
  symbol: z.string().trim().min(1).max(20).optional(),
  minLiquidityUsd: z.number().min(0).max(1_000_000_000).default(25_000),
  maxDrop5mPct: z.number().min(0.5).max(99).default(8),
  maxWhaleSellUsd: z.number().min(0).max(100_000_000).default(10_000),
  emergencyAmountAtomic: z.string().regex(/^\d+$/).default('100000000'),
  enabled: z.boolean().default(true),
});

const drillSchema = z.object({
  tokenMint: solanaAddressSchema.default(KNOWN_MINTS.SKR),
  symbol: z.string().trim().min(1).max(20).default('SKR'),
  amountAtomic: z.string().regex(/^\d+$/).default('100000000'),
});

const walletChallengeSchema = z.object({
  pubkey: solanaAddressSchema,
});

const walletVerifySchema = z.object({
  challengeId: z.string().trim().min(6).max(64),
  signatureBase64: z.string().trim().min(60).max(200),
});

const quoteSchema = z.object({
  inputMint: solanaAddressSchema,
  outputMint: solanaAddressSchema.default(KNOWN_MINTS.USDC),
  amountAtomic: z.string().regex(/^\d+$/),
  slippageBps: z.number().int().min(10).max(2500).default(150),
});

const swapTxSchema = quoteSchema.extend({
  userPublicKey: solanaAddressSchema,
  symbol: z.string().trim().min(1).max(20).optional(),
});

export function createApp() {
  const app = new Hono();

  app.use(
    '*',
    cors({
      origin: '*',
      allowMethods: ['GET', 'POST', 'DELETE', 'OPTIONS'],
      allowHeaders: ['Content-Type', 'Authorization', 'X-Device-Token', 'X-Device-Id'],
    }),
  );

  app.use('/api/*', async (c, next) => {
    const ip =
      c.req.header('x-forwarded-for')?.split(',')[0]?.trim() ||
      c.req.header('x-real-ip') ||
      'local';
    if (!checkRateLimit(ip)) {
      return c.json({ error: 'Rate limit exceeded. Retry shortly.' }, 429);
    }
    await next();
  });

  app.get('/favicon.ico', (c) => {
    c.header('Content-Type', 'image/svg+xml');
    c.header('Cache-Control', 'public, max-age=86400');
    return c.body(FAVICON_SVG, 200);
  });

  const indexHtmlPath = path.join(__dirname, 'public', 'index.html');
  app.get('/', (c) => {
    if (fs.existsSync(indexHtmlPath)) {
      return c.html(fs.readFileSync(indexHtmlPath, 'utf8'));
    }
    return c.json({ service: 'pocketguard-seeker-server', attribution: ATTRIBUTION });
  });

  app.get('/privacy', (c) => {
    return c.html(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>PocketGuard Privacy Policy</title>
  <style>
    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #080b0f; color: #e2e8f0; line-height: 1.65; }
    main { max-width: 680px; margin: 48px auto; padding: 0 20px; }
    h1 { font-size: 24px; color: #f8fafc; margin-bottom: 8px; }
    h2 { font-size: 16px; color: #10b981; margin-top: 28px; }
    p, li { color: #cbd5e1; font-size: 14px; }
    a { color: #10b981; }
  </style>
</head>
<body>
  <main>
    <h1>PocketGuard Privacy Policy</h1>
    <p>Effective date: December 2026</p>
    <h2>1. Non-Custodial Wallet Interaction</h2>
    <p>PocketGuard connects to Solana wallets exclusively through Solana Mobile Wallet Adapter (MWA). Private keys and seed phrases never leave your wallet or Seed Vault hardware. PocketGuard cannot sign or broadcast transactions without explicit wallet confirmation.</p>
    <h2>2. Data Processed by the Proxy Server</h2>
    <ul>
      <li><strong>Anonymous Device Credentials:</strong> The app registers a random <code>deviceId</code> and HMAC-signed <code>X-Device-Token</code> so watch rules and SSE alerts stay isolated per device.</li>
      <li><strong>Public On-Chain Addresses:</strong> When you connect a wallet or scan a token mint, PocketGuard queries public Solana RPC state (balances, Token-2022 SGT membership, mint authorities) and market data through our server-side proxy.</li>
      <li><strong>Camera Access:</strong> Camera permission is used solely on-device to decode Solana mint QR codes; frames are never uploaded.</li>
    </ul>
    <h2>3. Third-Party Market Telemetry</h2>
    <p>Token prices, pool depth, holder concentration, and trade flows are sourced via CoinGecko API (<a href="https://www.coingecko.com/en/api">Data by CoinGecko API</a>) and swap quotes via Jupiter Swap API.</p>
    <h2>4. Contact</h2>
    <p>Questions or removal requests: <a href="mailto:security@pocketguard.thecode.blog">security@pocketguard.thecode.blog</a> · <a href="/">Back to PocketGuard Gateway</a></p>
  </main>
</body>
</html>`);
  });

  app.get('/api/health', (c) => {
    return c.json({
      ok: true,
      service: 'pocketguard-seeker-server',
      version,
      uptimeSec: Math.round((Date.now() - startedAt) / 1000),
      coingecko: getCoinGeckoStats(),
      monitor: getMonitorStats(),
      auth: {
        mode: 'hmac-device-token',
        registerEndpoint: '/api/v1/device/register',
        header: 'X-Device-Token',
      },
      seeker: {
        skrMint: KNOWN_MINTS.SKR,
        sgtGroupAddress: SGT_GROUP_ADDRESS,
      },
      attribution: ATTRIBUTION,
      attributionUrl: ATTRIBUTION_URL,
      timestamp: new Date().toISOString(),
    });
  });

  app.get('/api/v1/openapi.json', (c) => {
    return c.json({
      openapi: '3.1.0',
      info: {
        title: 'PocketGuard Seeker Proxy API',
        version,
        description:
          'Server-side CoinGecko Analyst Pro proxy, Solana on-chain authority & SGT/SKR verifier, authenticated guard monitor, and Jupiter emergency-exit transaction builder for the PocketGuard Seeker Android app.',
      },
      servers: [{ url: process.env.PUBLIC_BASE_URL || 'https://pocketguard.thecode.blog' }],
      paths: {
        '/api/health': { get: { summary: 'Proxy & CoinGecko health status' } },
        '/api/v1/device/register': { post: { summary: 'Issue signed deviceId & X-Device-Token credentials' } },
        '/api/v1/wallet/challenge': { post: { summary: 'Issue Ed25519 ownership challenge (requires device token)' } },
        '/api/v1/wallet/verify-ownership': { post: { summary: 'Verify MWA Ed25519 signature to unlock SGT/SKR priority entitlements' } },
        '/api/v1/watchlist/featured': { get: { summary: 'Featured SKR + active & long-tail Solana pools with tiered pool risk scores' } },
        '/api/v1/search': { get: { summary: 'Search Solana pools/tokens by symbol or mint (?q=...), with tiered pool risk scores' } },
        '/api/v1/token/{mint}/audit': {
          get: {
            summary: 'Full CoinGecko + Solana RPC risk verdict with degraded-data guards',
            description: 'Accepts a token mint or pool address. audit.resolvedFromPool is the input pool address or null; a successful reverse lookup is recorded in meta.proofs. audit.flow.recentTrades is a newest-first list of up to 8 target-token buys and sells: side (BUY or SELL), txHash, fromAddress, volumeUsd, priceUsd and timestamp.',
          },
        },
        '/api/v1/token/{mint}/ohlcv': {
          get: {
            summary: 'Recent OHLCV sparkline candles',
            description: 'Accepts a token mint or pool address. mint echoes the input; tokenMint identifies the token plotted. resolvedFromPool is the input pool address or null. A successful reverse lookup is recorded in meta.proofs.',
          },
        },
        '/api/v1/widget/summary': {
          get: {
            summary: 'Compact Android Glance Home-Screen Widget payload',
            description: 'Public by default. With X-Device-Token and no mints query, selects SKR, enabled rule mints, and SOL/JUP/BONK as needed. tokens[].isGuarded indicates an enabled rule on the authenticated device. latestAlert is null or the newest alert within 24 hours, with alertId, symbol, tokenMint, amountAtomic, slippageBps, title, severity, isTestDrill and triggeredAt.',
          },
        },
        '/api/v1/wallet/{pubkey}/seeker-profile': {
          get: {
            summary: 'Verify SGT Token-2022, SKR, SOL & SPL balances via standard Solana RPC',
            description: 'profile adds nullable sgtExplorerUrl, solValueUsd and portfolioTotalUsd. Up to 15 holdings are ordered by SKR first, then USD value (unknown last), then token amount. Each holding has mint, symbol, name, imageUrl, amountUi and its alias uiAmount, amountAtomic, decimals, priceUsd, valueUsd, liquidityUsd, volume24hUsd, riskScore, riskGrade, program and isSeekerNative. Missing market data yields null values and riskGrade UNKNOWN when liquidity is unavailable.',
          },
        },
        '/api/v1/guard/rules': { get: { summary: 'List device watch rules (auth)' }, post: { summary: 'Upsert device watch rule (auth)' } },
        '/api/v1/guard/rules/{mint}': { delete: { summary: 'Delete device watch rule (auth)' } },
        '/api/v1/guard/alerts': { get: { summary: 'Poll device alert feed (auth)' } },
        '/api/v1/guard/stream': { get: { summary: 'Real-time SSE alert stream (auth via header or ?deviceToken=...)' } },
        '/api/v1/guard/test-drill': { post: { summary: 'Trigger live-quoted TEST DRILL drain alert (auth)' } },
        '/api/v1/swap/emergency-exit/quote': {
          post: {
            summary: 'Jupiter quote + target-side CoinGecko cross-check',
            description: 'quoteSummary and the existing quote key contain the same fields, including inputDecimals, inAmountUi, effectiveExitPriceUsd (USDC outputs only), coingeckoPriceUsd and coingeckoSpreadPct. Unavailable price comparisons are null.',
          },
        },
        '/api/v1/swap/emergency-exit/tx': {
          post: {
            summary: 'Unsigned Jupiter swap tx + sign-only Memo preview tx for MWA',
            description: 'quoteSummary includes inputDecimals, inAmountUi, effectiveExitPriceUsd (USDC outputs only), coingeckoPriceUsd and coingeckoSpreadPct. Unavailable quotes or price comparisons produce null for the affected fields.',
          },
        },
      },
    });
  });

  app.post('/api/v1/device/register', (c) => {
    const creds = issueDeviceCredentials();
    return c.json(creds, 201);
  });

  app.post('/api/v1/wallet/challenge', async (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const body = await c.req.json().catch(() => null);
    const parsed = walletChallengeSchema.safeParse(body);
    if (!parsed.success) {
      return c.json({ error: 'Invalid wallet challenge payload', issues: parsed.error.issues }, 400);
    }

    const challenge = createWalletChallenge(auth.deviceId, parsed.data.pubkey);
    return c.json({ ok: true, ...challenge }, 201);
  });

  app.post('/api/v1/wallet/verify-ownership', async (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const body = await c.req.json().catch(() => null);
    const parsed = walletVerifySchema.safeParse(body);
    if (!parsed.success) {
      return c.json({ error: 'Invalid wallet verification payload', issues: parsed.error.issues }, 400);
    }

    const result = completeWalletChallenge({
      deviceId: auth.deviceId,
      challengeId: parsed.data.challengeId,
      signatureBase64: parsed.data.signatureBase64,
    });
    if (!result.ok) {
      return c.json({ error: result.error }, 401);
    }

    return c.json({
      ok: true,
      deviceId: auth.deviceId,
      verifiedWallet: result.binding,
    });
  });

  app.get('/api/v1/watchlist/featured', async (c) => {
    if (!isCoinGeckoConfigured()) {
      return c.json({ error: 'Server CoinGecko API key is not configured' }, 503);
    }
    try {
      const { items, proofs } = await fetchFeaturedWatchlist();
      return c.json({
        items,
        meta: {
          count: items.length,
          attribution: ATTRIBUTION,
          attributionUrl: ATTRIBUTION_URL,
          proofs,
          generatedAt: new Date().toISOString(),
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'Failed to load featured watchlist' }, 502);
    }
  });

  app.get('/api/v1/search', async (c) => {
    const q = (c.req.query('q') || '').trim();
    if (q.length < 2 || q.length > 64) {
      return c.json({ error: 'Query parameter q must be between 2 and 64 characters' }, 400);
    }
    try {
      const { data, proof } = await searchSolanaPools(q);
      const proofs = [proof];
      const includedMap = extractIncludedTokenMap(data);
      const queryIsMint = isValidSolanaAddress(q);
      const seen = new Set();
      const items = [];
      for (const pool of data?.data || []) {
        const baseMint = extractMintFromRelId(pool?.relationships?.base_token?.data?.id);
        const targetMint = queryIsMint ? q : baseMint;
        const tokenMeta = includedMap.get(targetMint);
        const row = normalizePoolRow(pool, {
          ...(queryIsMint ? { mint: q } : {}),
          tokenName: tokenMeta?.name || undefined,
          imageUrl: tokenMeta?.imageUrl || null,
        });
        if (!row.tokenMint || seen.has(row.tokenMint)) continue;
        seen.add(row.tokenMint);
        items.push(row);
        if (items.length >= 12) break;
      }
      await backfillPoolRowsTokenMeta(items, { proofs });
      return c.json({
        query: q,
        items,
        meta: {
          count: items.length,
          attribution: ATTRIBUTION,
          attributionUrl: ATTRIBUTION_URL,
          proofs,
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'Search failed' }, 502);
    }
  });

  app.get('/api/v1/token/:mint/audit', async (c) => {
    const inputAddr = c.req.param('mint');
    if (!isValidSolanaAddress(inputAddr)) {
      return c.json({ error: 'Invalid Solana token mint address' }, 400);
    }
    try {
      const proofs = [];
      let mint = inputAddr;
      let sources = await fetchAuditSources(inputAddr, proofs);
      if (!sources.tokenInfo?.data && !selectBestPoolForMint(sources.pools, inputAddr)) {
        const resolvedMint = await tryResolvePoolMint(inputAddr, proofs);
        if (resolvedMint) {
          mint = resolvedMint;
          sources = await fetchAuditSources(mint, proofs);
        }
      }
      if (!sources.tokenInfo && !sources.pools) {
        return c.json({ error: 'Token not found on Solana on-chain index' }, 404);
      }

      let trades = null;
      const bestPool = selectBestPoolForMint(sources.pools, mint);
      const topPoolAddress = bestPool?.attributes?.address;
      if (topPoolAddress) {
        try {
          const tradesRes = await fetchPoolTrades(topPoolAddress);
          trades = tradesRes.data;
          proofs.push(tradesRes.proof);
        } catch {
          // Recorded as missingDataSources: ['trades'] inside computeTokenRiskAudit
        }
      }

      const audit = computeTokenRiskAudit({
        mint,
        ...sources,
        trades,
      });

      return c.json({
        audit: { ...audit, resolvedFromPool: mint === inputAddr ? null : inputAddr },
        meta: {
          attribution: ATTRIBUTION,
          attributionUrl: ATTRIBUTION_URL,
          proofs,
          generatedAt: new Date().toISOString(),
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'Token audit failed' }, 502);
    }
  });

  app.get('/api/v1/token/:mint/ohlcv', async (c) => {
    const inputAddr = c.req.param('mint');
    if (!isValidSolanaAddress(inputAddr)) {
      return c.json({ error: 'Invalid Solana token mint address' }, 400);
    }
    const timeframe = c.req.query('timeframe') || 'minute';
    const aggregate = Number(c.req.query('aggregate') || 5);
    const limit = Number(c.req.query('limit') || 36);

    try {
      const proofs = [];
      let mint = inputAddr;
      let directError;
      const directPools = await fetchTokenPools(inputAddr).catch((err) => {
        directError = err;
        return null;
      });
      if (directPools) proofs.push(directPools.proof);
      let topPool = selectBestPoolForMint(directPools?.data, inputAddr);
      if (!topPool?.attributes?.address) {
        const resolvedMint = await tryResolvePoolMint(inputAddr, proofs);
        if (resolvedMint) {
          mint = resolvedMint;
          const resolvedPools = await fetchTokenPools(mint);
          proofs.push(resolvedPools.proof);
          topPool = selectBestPoolForMint(resolvedPools.data, mint);
        } else if (directError) {
          throw directError;
        }
      }
      const poolAddress = topPool?.attributes?.address;
      if (!poolAddress) {
        return c.json({ error: 'No active Solana pool found for this token' }, 404);
      }
      const { tokenSide } = resolveTargetTokenPriceUsd(topPool, mint);
      const ohlcvRes = await fetchPoolOhlcv(poolAddress, timeframe, aggregate, limit, tokenSide);
      const rawList = ohlcvRes.data?.data?.attributes?.ohlcv_list || [];
      const candles = rawList
        .map(([ts, o, h, l, cl, v]) => ({
          timestamp: Number(ts),
          open: toNum(o),
          high: toNum(h),
          low: toNum(l),
          close: toNum(cl),
          volumeUsd: toNum(v),
        }))
        .reverse();

      return c.json({
        mint: inputAddr,
        tokenMint: mint,
        resolvedFromPool: mint === inputAddr ? null : inputAddr,
        poolAddress,
        tokenSide,
        timeframe,
        aggregate,
        candles,
        meta: {
          attribution: ATTRIBUTION,
          attributionUrl: ATTRIBUTION_URL,
          proofs: [...proofs, ohlcvRes.proof],
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'OHLCV fetch failed' }, 502);
    }
  });

  app.get('/api/v1/widget/summary', async (c) => {
    const auth = authenticateDevice(c, { required: false, allowQuery: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);
    c.header('Cache-Control', 'private, no-store');

    const guardedMints = new Set(
      auth.authenticated ? getRules(auth.deviceId).filter((rule) => rule.enabled).map((rule) => rule.tokenMint) : [],
    );
    const rawMints = c.req.query('mints');
    const requested = rawMints?.trim()
      ? rawMints
          .split(',')
          .map((s) => s.trim())
          .filter(isValidSolanaAddress)
          .slice(0, 4)
      : rawMints === undefined && auth.authenticated
        ? [...new Set([KNOWN_MINTS.SKR, ...guardedMints, ...DEFAULT_WIDGET_MINTS])].slice(0, 4)
        : DEFAULT_WIDGET_MINTS;

    const deviceAlerts = auth.authenticated ? getAlerts(auth.deviceId) : [];
    const activeAlerts = deviceAlerts.slice(0, 3);
    const now = Date.now();
    const latest = deviceAlerts
      .filter((alert) => {
        const triggeredAt = Date.parse(alert.createdAt);
        return triggeredAt >= now - 86_400_000 && triggeredAt <= now;
      })
      .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt))[0];
    const latestAlert = latest ? {
      alertId: latest.alertId,
      symbol: latest.symbol,
      tokenMint: latest.tokenMint,
      amountAtomic: latest.action?.amountAtomic ?? null,
      slippageBps: latest.action?.slippageBps ?? null,
      title: latest.title,
      severity: latest.severity,
      isTestDrill: latest.isTestDrill === true,
      triggeredAt: latest.createdAt,
    } : null;

    const proofs = [];
    const missingMints = [];
    const [multiMetaRes, ...settled] = await Promise.allSettled([
      fetchMultiTokensMeta(requested),
      ...requested.map(async (mint) => {
        const poolsRes = await fetchTokenPools(mint);
        proofs.push(poolsRes.proof);
        const topPool = selectBestPoolForMint(poolsRes.data, mint);
        if (!topPool) return null;
        const row = normalizePoolRow(topPool, { mint });
        if (row.priceUsd <= 0) return null;
        return {
          mint,
          symbol:
            mint === KNOWN_MINTS.SKR
              ? 'SKR'
              : mint === KNOWN_MINTS.SOL
                ? 'SOL'
                : mint === KNOWN_MINTS.JUP
                  ? 'JUP'
                  : mint === KNOWN_MINTS.BONK
                    ? 'BONK'
                    : row.symbol,
          name: row.name,
          imageUrl: row.imageUrl,
          priceUsd: row.priceUsd,
          change24hPct: row.change24hPct,
          liquidityUsd: row.liquidityUsd,
          riskScore: row.riskScore,
          riskGrade: row.riskGrade,
          tokenSide: row.tokenSide,
          isSeekerNative: mint === KNOWN_MINTS.SKR,
          isGuarded: guardedMints.has(mint),
        };
      }),
    ]);

    const multiMetaMap =
      multiMetaRes.status === 'fulfilled' ? multiMetaRes.value.metaByMint : new Map();
    if (multiMetaRes.status === 'fulfilled') {
      proofs.push(...multiMetaRes.value.proofs);
    }

    const tokens = [];
    for (let i = 0; i < settled.length; i += 1) {
      const r = settled[i];
      if (r.status === 'fulfilled' && r.value) {
        const meta = multiMetaMap.get(r.value.mint);
        tokens.push({
          ...r.value,
          name: meta?.name || r.value.name,
          imageUrl: meta?.imageUrl || r.value.imageUrl || null,
        });
      } else {
        missingMints.push(requested[i]);
      }
    }

    const dataStatus = tokens.length === 0 ? 'UNAVAILABLE' : missingMints.length > 0 ? 'DEGRADED' : 'LIVE';

    let shieldStatus;
    if (activeAlerts.length > 0) {
      shieldStatus = 'ALERT_ACTIVE';
    } else if (tokens.length === 0) {
      shieldStatus = 'UNKNOWN';
    } else if (tokens.some((t) => t.riskGrade === 'CRITICAL')) {
      shieldStatus = 'CRITICAL';
    } else if (tokens.some((t) => t.riskGrade === 'WATCH')) {
      shieldStatus = 'WATCH';
    } else if (missingMints.length > 0) {
      shieldStatus = 'DEGRADED';
    } else {
      shieldStatus = 'SAFE';
    }

    return c.json({
      shieldStatus,
      dataStatus,
      deviceBound: auth.authenticated,
      activeAlertCount: activeAlerts.length,
      latestAlertTitle: activeAlerts[0]?.title || null,
      latestAlert,
      missingMints,
      tokens,
      attribution: ATTRIBUTION,
      updatedAt: new Date().toISOString(),
      proofs,
    });
  });

  app.get('/api/v1/wallet/:pubkey/seeker-profile', async (c) => {
    const auth = authenticateDevice(c, { required: false });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const pubkey = c.req.param('pubkey');
    if (!isValidSolanaAddress(pubkey)) {
      return c.json({ error: 'Invalid Solana wallet public key' }, 400);
    }
    try {
      const [profileRes, skrPoolsRes] = await Promise.allSettled([
        fetchSeekerWalletProfile(pubkey, { holdingsLimit: Infinity }),
        fetchTokenPools(KNOWN_MINTS.SKR),
      ]);
      if (profileRes.status !== 'fulfilled') {
        throw profileRes.reason;
      }

      const profile = profileRes.value;
      const holdingMints = profile.holdings.map(({ mint }) => mint);
      if (profile.solBalance > 0) holdingMints.push(KNOWN_MINTS.SOL);
      const market = await fetchMultiTokensMeta(holdingMints, { signal: AbortSignal.timeout(5000) }).catch(() => null);
      const solPriceUsd = market?.metaByMint.get(KNOWN_MINTS.SOL)?.priceUsd;
      const solValueUsd = profile.solBalance > 0 && solPriceUsd > 0
        ? profile.solBalance * solPriceUsd
        : null;
      let portfolioTotalUsd = solValueUsd;
      const holdings = profile.holdings.map((holding) => {
        const meta = market?.metaByMint.get(holding.mint);
        const priceUsd = meta?.priceUsd > 0 ? meta.priceUsd : null;
        const liquidityUsd = meta?.liquidityUsd ?? null;
        const volume24hUsd = meta?.volume24hUsd ?? null;
        const valueUsd = priceUsd === null ? null : holding.uiAmount * priceUsd;
        const risk = liquidityUsd > 0 ? computeQuickPoolRiskScore({ liquidityUsd, volume24hUsd }) : null;
        const isSeekerNative = holding.mint === KNOWN_MINTS.SKR;
        if (valueUsd !== null) portfolioTotalUsd = (portfolioTotalUsd ?? 0) + valueUsd;
        return {
          ...holding,
          symbol: meta?.symbol || (isSeekerNative ? 'SKR' : null),
          name: meta?.name ?? null,
          imageUrl: meta?.imageUrl ?? null,
          priceUsd,
          valueUsd,
          liquidityUsd,
          volume24hUsd,
          riskScore: risk?.score ?? null,
          riskGrade: risk?.grade ?? 'UNKNOWN',
          isSeekerNative,
        };
      });
      holdings.sort((a, b) =>
        Number(b.isSeekerNative) - Number(a.isSeekerNative) ||
        (b.valueUsd ?? -1) - (a.valueUsd ?? -1) ||
        b.uiAmount - a.uiAmount,
      );

      const skrPool =
        skrPoolsRes.status === 'fulfilled'
          ? selectBestPoolForMint(skrPoolsRes.value.data, KNOWN_MINTS.SKR)
          : null;
      const skrPriceUsd = skrPool ? resolveTargetTokenPriceUsd(skrPool, KNOWN_MINTS.SKR).priceUsd : 0;

      const ownershipVerified =
        auth.authenticated && isWalletVerifiedForDevice(auth.deviceId, pubkey);
      const qualifiesPriority =
        profile.tier === 'SEEKER_GENESIS_PRIORITY' ||
        profile.tier === 'SKR_HOLDER_PRIORITY';
      const priorityPollingSec = ownershipVerified && qualifiesPriority ? 10 : 30;
      if (auth.authenticated) {
        setDevicePriority(auth.deviceId, ownershipVerified && qualifiesPriority);
      }
      const entitlementStatus = ownershipVerified
        ? qualifiesPriority
          ? 'VERIFIED_PRIORITY'
          : 'VERIFIED_STANDARD'
        : 'READ_ONLY_UNVERIFIED';

      const skrValueUsd =
        profile.skrBalance !== null && skrPriceUsd > 0
          ? Number((profile.skrBalance * skrPriceUsd).toFixed(4))
          : null;

      return c.json({
        profile: {
          ...profile,
          holdings: holdings.slice(0, 15),
          solValueUsd,
          portfolioTotalUsd: portfolioTotalUsd === null ? null : Number(portfolioTotalUsd.toFixed(2)),
          ownershipVerified,
          entitlementStatus,
          priorityPollingSec,
          skrPriceUsd: skrPriceUsd > 0 ? skrPriceUsd : null,
          skrValueUsd,
        },
        meta: {
          attribution: ATTRIBUTION,
          proofs: [
            ...(skrPoolsRes.status === 'fulfilled' ? [skrPoolsRes.value.proof] : []),
            ...(market?.proofs ?? []),
          ],
          generatedAt: new Date().toISOString(),
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'Wallet lookup failed' }, 502);
    }
  });

  app.get('/api/v1/guard/rules', (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);
    return c.json({ deviceId: auth.deviceId, rules: getRules(auth.deviceId) });
  });

  app.post('/api/v1/guard/rules', async (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const body = await c.req.json().catch(() => null);
    const parsed = ruleSchema.safeParse(body);
    if (!parsed.success) {
      return c.json({ error: 'Invalid rule payload', issues: parsed.error.issues }, 400);
    }
    const rule = upsertRule(auth.deviceId, parsed.data);
    return c.json({ ok: true, rule }, 201);
  });

  app.delete('/api/v1/guard/rules/:mint', (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const mint = c.req.param('mint');
    if (!isValidSolanaAddress(mint)) {
      return c.json({ error: 'Invalid Solana token mint address' }, 400);
    }
    const deleted = deleteRule(auth.deviceId, mint);
    return c.json({ ok: true, deleted });
  });

  app.get('/api/v1/guard/alerts', (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const since = c.req.query('since') || null;
    const alerts = getAlerts(auth.deviceId, since);
    return c.json({
      deviceId: auth.deviceId,
      alerts,
      count: alerts.length,
      attribution: ATTRIBUTION,
      serverTime: new Date().toISOString(),
    });
  });

  app.get('/api/v1/guard/stream', (c) => {
    const auth = authenticateDevice(c, { required: true, allowQuery: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const deviceId = auth.deviceId;
    return streamSSE(c, async (stream) => {
      await stream.writeSSE({
        event: 'connected',
        data: JSON.stringify({
          deviceId,
          attribution: ATTRIBUTION,
          connectedAt: new Date().toISOString(),
        }),
      });

      const onAlert = async (alert) => {
        try {
          await stream.writeSSE({
            event: 'alert',
            id: alert.alertId,
            data: JSON.stringify(alert),
          });
        } catch {
          // Client disconnected
        }
      };

      const channel = `alert:${deviceId}`;
      alertBus.on(channel, onAlert);

      const heartbeat = setInterval(() => {
        stream
          .writeSSE({
            event: 'ping',
            data: JSON.stringify({ ts: new Date().toISOString() }),
          })
          .catch(() => {});
      }, 20_000);

      await new Promise((resolve) => {
        stream.onAbort(() => {
          clearInterval(heartbeat);
          alertBus.off(channel, onAlert);
          resolve();
        });
      });
    });
  });

  app.post('/api/v1/guard/test-drill', async (c) => {
    const auth = authenticateDevice(c, { required: true });
    if (!auth.ok) return c.json({ error: auth.error }, auth.status);

    const body = await c.req.json().catch(() => ({}));
    const parsed = drillSchema.safeParse(body);
    if (!parsed.success) {
      return c.json({ error: 'Invalid test-drill payload', issues: parsed.error.issues }, 400);
    }
    const alert = await triggerTestDrill({
      ...parsed.data,
      deviceId: auth.deviceId,
    });
    return c.json({ ok: true, alert }, 201);
  });

  app.post('/api/v1/swap/emergency-exit/quote', async (c) => {
    const body = await c.req.json().catch(() => null);
    const parsed = quoteSchema.safeParse(body);
    if (!parsed.success) {
      return c.json({ error: 'Invalid quote payload', issues: parsed.error.issues }, 400);
    }
    const { inputMint, outputMint, amountAtomic, slippageBps } = parsed.data;
    try {
      const [quoteRes, poolsRes, quoteContext] = await Promise.all([
        fetchJupiterQuote({ inputMint, outputMint, amountAtomic, slippageBps }),
        fetchTokenPools(inputMint).catch(() => null),
        fetchEmergencyExitQuoteContext(inputMint),
      ]);

      const proofs = [quoteRes.proof];
      let cgPriceUsd = 0;
      let cgLiquidityUsd = 0;
      let tokenSide = null;
      if (poolsRes) {
        proofs.push(poolsRes.proof);
        const topPool = selectBestPoolForMint(poolsRes.data, inputMint);
        if (topPool) {
          const resolved = resolveTargetTokenPriceUsd(topPool, inputMint);
          cgPriceUsd = resolved.priceUsd;
          tokenSide = resolved.tokenSide;
          cgLiquidityUsd = toNum(topPool.attributes?.reserve_in_usd);
        }
      }

      proofs.push(...quoteContext.proofs);
      const quote = quoteRes.quote;
      const outUsdc = outputMint === KNOWN_MINTS.USDC ? Number(quote.outAmount || 0) / 1e6 : null;
      const quoteSummary = {
        inputMint,
        outputMint,
        inAmountAtomic: quote.inAmount,
        outAmountAtomic: quote.outAmount,
        outAmountUsdc: outUsdc !== null ? Number(outUsdc.toFixed(4)) : null,
        priceImpactPct: Number((toNum(quote.priceImpactPct) * 100).toFixed(4)),
        slippageBps,
        routeLabels: (quote.routePlan || []).map((r) => r?.swapInfo?.label).filter(Boolean),
        coingeckoReferencePriceUsd: cgPriceUsd,
        coingeckoPoolLiquidityUsd: cgLiquidityUsd,
        tokenSide,
        ...computeEmergencyExitQuoteMetrics(quote, outUsdc, quoteContext),
      };
      return c.json({
        quote: quoteSummary,
        quoteSummary,
        meta: {
          attribution: ATTRIBUTION,
          proofs,
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'Quote lookup failed' }, 502);
    }
  });

  app.post('/api/v1/swap/emergency-exit/tx', async (c) => {
    const body = await c.req.json().catch(() => null);
    const parsed = swapTxSchema.safeParse(body);
    if (!parsed.success) {
      return c.json({ error: 'Invalid swap tx payload', issues: parsed.error.issues }, 400);
    }
    const { inputMint, outputMint, amountAtomic, slippageBps, userPublicKey, symbol } = parsed.data;
    try {
      let cgPriceUsd = 0;
      const extraProofs = [];
      try {
        const poolsRes = await fetchTokenPools(inputMint);
        extraProofs.push(poolsRes.proof);
        const topPool = selectBestPoolForMint(poolsRes.data, inputMint);
        if (topPool) {
          cgPriceUsd = resolveTargetTokenPriceUsd(topPool, inputMint).priceUsd;
        }
      } catch {
        // Non-fatal
      }

      const built = await buildEmergencyExitTransaction({
        inputMint, outputMint, amountAtomic, slippageBps, userPublicKey, symbol,
        cgPriceUsd,
      });

      return c.json({
        ...built,
        meta: {
          attribution: ATTRIBUTION,
          proofs: [...extraProofs, ...built.proofs],
          generatedAt: new Date().toISOString(),
        },
      });
    } catch (err) {
      return c.json({ error: err instanceof Error ? err.message : 'Transaction build failed' }, 502);
    }
  });

  app.onError((err, c) => {
    console.error('[pocketguard-server] error:', err?.message || err);
    return c.json({ error: 'Internal server error' }, 500);
  });

  return app;
}

const isDirectRun =
  process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);

if (isDirectRun) {
  const port = Number(process.env.PORT || 8441);
  const hostname = process.env.HOST || '0.0.0.0';
  loadAuthStateFromDisk();
  loadMonitorStateFromDisk();
  startMonitorLoop();
  const app = createApp();
  serve({ fetch: app.fetch, port, hostname }, (info) => {
    console.log(`[pocketguard-seeker-server] listening on http://${info.address}:${info.port}`);
  });
}
