// CoinGecko Analyst Pro API client & risk scoring engine for PocketGuard Seeker Proxy.
// API key is read strictly from server environment variables and never exposed to clients.

const PRO_BASE = 'https://pro-api.coingecko.com/api/v3';
const DEMO_BASE = 'https://api.coingecko.com/api/v3';

export const ATTRIBUTION = 'Data by CoinGecko API';
export const ATTRIBUTION_URL = 'https://www.coingecko.com/en/api';

export const KNOWN_MINTS = {
  SKR: 'SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3',
  SOL: 'So11111111111111111111111111111111111111112',
  USDC: 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v',
  USDT: 'Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB',
  JUP: 'JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN',
  BONK: 'DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263',
};

export const STABLECOIN_MINTS = new Set([
  KNOWN_MINTS.USDC,
  KNOWN_MINTS.USDT,
  '2u1tszSeqZ3qBWF3uNGPFc8TzMk2tdiwknnRMWGWjGWH', // USDG
  '2b1kV6DkPAnxd5ixfnxCpjxmKwqjjaYmCZfHsFu24GXo', // PYUSD
  'USDSwr9ApdHk5bvJKMjzff41FfuX8bSxdKcR81vTwcA', // USDS
  '9zNQRsGLjNKwCUU5Gq5LR8beUCPzQMVMqKAi3SSZh54u', // FDUSD
]);

const MAX_CACHE_ENTRIES = 350;
const MAX_TOKEN_IMAGE_CACHE = 500;
const cache = new Map();
const knownTokenImageCache = new Map();
const stats = {
  liveCalls: 0,
  cacheHits: 0,
  errors: 0,
  lastCallAt: null,
};

export function sanitizeTokenImageUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return null;
  const trimmed = rawUrl.trim();
  if (!trimmed || !/^https?:\/\//i.test(trimmed)) return null;
  const lower = trimmed.toLowerCase();
  if (
    lower.includes('missing.png') ||
    lower.includes('missing_large') ||
    lower.includes('missing_small') ||
    lower.includes('missing_thumb') ||
    /\/missing(?:[._/?#-]|$)/.test(lower)
  ) {
    return null;
  }
  return trimmed;
}

export function rememberTokenImage(mint, rawUrl) {
  const cleanMint = String(mint || '').trim();
  const cleanUrl = sanitizeTokenImageUrl(rawUrl);
  if (!cleanMint || !cleanUrl) return null;
  if (knownTokenImageCache.size >= MAX_TOKEN_IMAGE_CACHE && !knownTokenImageCache.has(cleanMint)) {
    const oldest = knownTokenImageCache.keys().next().value;
    if (oldest !== undefined) knownTokenImageCache.delete(oldest);
  }
  knownTokenImageCache.set(cleanMint, cleanUrl);
  return cleanUrl;
}

export function getCachedTokenImageUrl(mint) {
  const cleanMint = String(mint || '').trim();
  if (!cleanMint) return null;
  return knownTokenImageCache.get(cleanMint) || null;
}

function formatDexDisplay(dexId) {
  const raw = String(dexId || '').trim();
  if (!raw) return 'Solana DEX';
  const map = {
    orca: 'Orca',
    meteora: 'Meteora',
    pumpswap: 'PumpSwap',
    pump_swap: 'PumpSwap',
    'pump-swap': 'PumpSwap',
    raydium: 'Raydium',
    'raydium-clmm': 'Raydium CLMM',
    raydium_clmm: 'Raydium CLMM',
    whirlpool: 'Whirlpool',
    phoenix: 'Phoenix',
    lifinity: 'Lifinity',
    jupiter: 'Jupiter',
  };
  const hit = map[raw.toLowerCase()];
  if (hit) return hit;
  return raw
    .replace(/[_-]+/g, ' ')
    .split(/\s+/)
    .filter(Boolean)
    .map((p) => p.charAt(0).toUpperCase() + p.slice(1))
    .join(' ');
}

function getConfig() {
  const apiKey = (process.env.COINGECKO_API_KEY || '').trim();
  const tier = (process.env.COINGECKO_API_TIER || 'pro').trim().toLowerCase();
  const isPro = tier === 'pro' || tier === 'analyst' || tier === 'lite';
  return {
    apiKey,
    tier,
    baseUrl: isPro ? PRO_BASE : DEMO_BASE,
    headerName: isPro ? 'x-cg-pro-api-key' : 'x-cg-demo-api-key',
  };
}

export function isCoinGeckoConfigured() {
  return Boolean(getConfig().apiKey);
}

export function getCoinGeckoStats() {
  const cfg = getConfig();
  return {
    configured: Boolean(cfg.apiKey),
    tier: cfg.tier,
    cacheEntries: cache.size,
    ...stats,
  };
}

function setCache(key, value, ttlMs) {
  if (cache.size >= MAX_CACHE_ENTRIES) {
    const oldestKey = cache.keys().next().value;
    if (oldestKey !== undefined) cache.delete(oldestKey);
  }
  cache.set(key, { value, expiresAt: Date.now() + ttlMs, fetchedAt: new Date().toISOString() });
}

export async function cgFetch(path, { ttlMs = 25000, signal = undefined } = {}) {
  const cfg = getConfig();
  if (!cfg.apiKey) {
    throw new Error('COINGECKO_API_KEY is not configured on the server');
  }

  const now = Date.now();
  const cached = cache.get(path);
  if (cached && cached.expiresAt > now) {
    stats.cacheHits += 1;
    return {
      data: cached.value,
      proof: {
        provider: 'CoinGecko API',
        endpoint: path,
        status: 200,
        latencyMs: 0,
        cached: true,
        fetchedAt: cached.fetchedAt,
      },
    };
  }

  const started = Date.now();
  const url = `${cfg.baseUrl}${path}`;
  try {
    const res = await fetch(url, {
      headers: {
        [cfg.headerName]: cfg.apiKey,
        Accept: 'application/json',
        'User-Agent': 'PocketGuard-Seeker-Proxy/1.4',
      },
      signal: signal ?? AbortSignal.timeout(14000),
    });
    const latencyMs = Date.now() - started;
    stats.liveCalls += 1;
    stats.lastCallAt = new Date().toISOString();

    if (!res.ok) {
      stats.errors += 1;
      if (cached) {
        return {
          data: cached.value,
          proof: {
            provider: 'CoinGecko API',
            endpoint: path,
            status: res.status,
            latencyMs,
            cached: true,
            staleFallback: true,
            fetchedAt: cached.fetchedAt,
          },
        };
      }
      throw new Error(`CoinGecko API returned HTTP ${res.status} for ${path}`);
    }

    const data = await res.json();
    setCache(path, data, ttlMs);
    return {
      data,
      proof: {
        provider: 'CoinGecko API',
        endpoint: path,
        status: res.status,
        latencyMs,
        cached: false,
        fetchedAt: new Date().toISOString(),
      },
    };
  } catch (err) {
    stats.errors += 1;
    if (cached) {
      return {
        data: cached.value,
        proof: {
          provider: 'CoinGecko API',
          endpoint: path,
          status: 200,
          latencyMs: Date.now() - started,
          cached: true,
          staleFallback: true,
          fetchedAt: cached.fetchedAt,
        },
      };
    }
    throw new Error(err instanceof Error ? err.message : 'CoinGecko upstream request failed');
  }
}

export function toNum(val, fallback = 0) {
  if (val === null || val === undefined || val === '') return fallback;
  const n = Number(val);
  return Number.isFinite(n) ? n : fallback;
}

export function toNullableNum(val) {
  if (val === null || val === undefined || val === '') return null;
  const n = Number(val);
  return Number.isFinite(n) ? n : null;
}

export function extractMintFromRelId(relId) {
  if (!relId || typeof relId !== 'string') return '';
  return relId.startsWith('solana_') ? relId.slice('solana_'.length) : relId;
}

export function detectSuspiciousSymbol(symbol, pairLabel = '') {
  const cleanSym = String(symbol || '').trim();
  const cleanPair = String(pairLabel || '').trim();

  // Detect lookalike homoglyph scripts often used to impersonate USDT/USDC/SOL
  if (/[\u0370-\u058F\u13A0-\u13FF\u200B-\u200F\u202A-\u202E\uFEFF]/.test(cleanSym)) {
    return {
      suspicious: true,
      code: 'HOMOGLYPH_IMPERSONATION',
      reason: `Symbol "${cleanSym}" contains non-ASCII confusable script characters often used in impersonation scams.`,
    };
  }

  const pairParts = cleanPair.split('/').map((p) => p.trim()).filter(Boolean);
  if (pairParts.length === 2 && pairParts[0].toLowerCase() === pairParts[1].toLowerCase()) {
    return {
      suspicious: true,
      code: 'SELF_PAIR_ANOMALY',
      reason: `Pool pair "${cleanPair}" lists identical symbols on both sides, indicating an anomalous or spoofed pool.`,
    };
  }

  return { suspicious: false, code: null, reason: null };
}

export async function fetchTokenInfo(mint) {
  return cgFetch(`/onchain/networks/solana/tokens/${encodeURIComponent(mint)}/info`, { ttlMs: 45000 });
}

export async function fetchTokenPools(mint) {
  return cgFetch(`/onchain/networks/solana/tokens/${encodeURIComponent(mint)}/pools?page=1`, { ttlMs: 20000 });
}

export async function fetchPoolByAddress(poolAddress, { fetchFn = cgFetch } = {}) {
  return fetchFn(
    `/onchain/networks/solana/pools/${encodeURIComponent(poolAddress)}?include=base_token,quote_token`,
    { ttlMs: 25000 },
  );
}

export function resolveMintFromPoolPayload(poolPayload) {
  const rel = poolPayload?.data?.relationships ?? poolPayload?.relationships;
  const base = extractMintFromRelId(rel?.base_token?.data?.id);
  const quote = extractMintFromRelId(rel?.quote_token?.data?.id);
  if (base === KNOWN_MINTS.SKR || quote === KNOWN_MINTS.SKR) return KNOWN_MINTS.SKR;
  if (
    quote && (base === KNOWN_MINTS.SOL || STABLECOIN_MINTS.has(base)) &&
    quote !== KNOWN_MINTS.SOL && !STABLECOIN_MINTS.has(quote)
  ) {
    return quote;
  }
  return base || quote;
}

export async function fetchTokenTopHolders(mint, holders = 10) {
  return cgFetch(
    `/onchain/networks/solana/tokens/${encodeURIComponent(mint)}/top_holders?holders=${holders}`,
    { ttlMs: 45000 },
  );
}

export async function fetchPoolTrades(poolAddress) {
  return cgFetch(
    `/onchain/networks/solana/pools/${encodeURIComponent(poolAddress)}/trades?trade_volume_in_usd_greater_than=0`,
    { ttlMs: 15000 },
  );
}

export async function fetchPoolOhlcv(poolAddress, timeframe = 'minute', aggregate = 5, limit = 48, token = 'base') {
  const tf = ['minute', 'hour', 'day'].includes(timeframe) ? timeframe : 'minute';
  const agg = Math.max(1, Math.min(60, Number(aggregate) || 5));
  const lim = Math.max(6, Math.min(120, Number(limit) || 48));
  const tokenParam = token === 'quote' ? 'quote' : 'base';
  return cgFetch(
    `/onchain/networks/solana/pools/${encodeURIComponent(poolAddress)}/ohlcv/${tf}?aggregate=${agg}&limit=${lim}&currency=usd&token=${tokenParam}`,
    { ttlMs: 30000 },
  );
}

export async function searchSolanaPools(query) {
  return cgFetch(
    `/onchain/search/pools?query=${encodeURIComponent(query)}&network=solana&page=1&include=base_token,quote_token`,
    { ttlMs: 25000 },
  );
}

export function extractIncludedTokenMap(payload) {
  const map = new Map();
  const list = Array.isArray(payload?.included) ? payload.included : [];
  for (const item of list) {
    if (item?.type !== 'token') continue;
    const attr = item?.attributes || {};
    const mint = String(attr.address || extractMintFromRelId(item?.id) || '').trim();
    if (!mint) continue;
    const imageUrl = sanitizeTokenImageUrl(attr.image_url);
    if (imageUrl) rememberTokenImage(mint, imageUrl);
    map.set(mint, {
      mint,
      symbol: attr.symbol ? String(attr.symbol).trim() : null,
      name: attr.name ? String(attr.name).trim() : null,
      imageUrl,
      decimals: toNullableNum(attr.decimals),
    });
  }
  return map;
}

export async function fetchMultiTokensMeta(mints, { fetchFn = cgFetch, signal = undefined } = {}) {
  const unique = Array.from(
    new Set((Array.isArray(mints) ? mints : []).map((m) => String(m || '').trim()).filter(Boolean)),
  ).sort();
  const metaByMint = new Map();
  const proofs = [];
  if (unique.length === 0) return { metaByMint, proofs };

  // CoinGecko /tokens/multi supports up to 30 addresses in a single call
  for (let i = 0; i < unique.length; i += 30) {
    const chunk = unique.slice(i, i + 30);
    const path = `/onchain/networks/solana/tokens/multi/${chunk.map(encodeURIComponent).join(',')}`;
    let res;
    try {
      res = await fetchFn(path, signal ? { ttlMs: 300_000, signal } : { ttlMs: 300_000 });
    } catch (err) {
      if (!signal?.aborted || i === 0) throw err;
      break;
    }
    if (res?.proof) proofs.push(res.proof);
    const items = Array.isArray(res?.data?.data) ? res.data.data : [];
    for (const token of items) {
      const attr = token?.attributes || {};
      const mint = String(attr.address || extractMintFromRelId(token?.id) || '').trim();
      if (!mint) continue;
      const imageUrl = sanitizeTokenImageUrl(attr.image_url);
      if (imageUrl) rememberTokenImage(mint, imageUrl);
      metaByMint.set(mint, {
        mint,
        symbol: attr.symbol ? String(attr.symbol).trim() : null,
        name: attr.name ? String(attr.name).trim() : null,
        imageUrl,
        decimals: toNullableNum(attr.decimals),
        priceUsd: toNullableNum(attr.price_usd),
        liquidityUsd: toNullableNum(attr.total_reserve_in_usd),
        volume24hUsd: toNullableNum(attr.volume_usd?.h24),
      });
    }
  }
  return { metaByMint, proofs };
}

export async function backfillPoolRowsTokenMeta(
  rows,
  { fetchMultiFn = fetchMultiTokensMeta, proofs = [] } = {},
) {
  const missingMints = [];
  for (const row of rows) {
    if (!row?.tokenMint) continue;
    const cleanExisting = sanitizeTokenImageUrl(row.imageUrl);
    row.imageUrl = cleanExisting;
    if (cleanExisting) {
      rememberTokenImage(row.tokenMint, cleanExisting);
    } else {
      missingMints.push(row.tokenMint);
    }
  }
  if (missingMints.length === 0) return proofs;

  try {
    const { metaByMint, proofs: multiProofs } = await fetchMultiFn(missingMints);
    proofs.push(...multiProofs);
    for (const row of rows) {
      const meta = metaByMint.get(row.tokenMint);
      if (!meta) continue;
      if (!row.imageUrl && meta.imageUrl) {
        row.imageUrl = meta.imageUrl;
      }
      if (meta.name && (!row.name || row.name === row.pairLabel || row.name === row.symbol)) {
        row.name = meta.name;
      }
    }
  } catch {
    // Non-fatal: keep pool rows available even if batch icon enrichment temporarily fails
  }
  return proofs;
}

/**
 * Selects the best pool for a target Solana token mint:
 * 1. Strongly prefers pools where the target mint is on the base side with positive reserve and price.
 * 2. Falls back to pools where the target mint is on the quote side with positive quote price.
 * 3. Breaks ties by reserve_in_usd descending.
 */
export function selectBestPoolForMint(poolsData, targetMint) {
  const list = Array.isArray(poolsData?.data) ? poolsData.data : Array.isArray(poolsData) ? poolsData : [];
  if (list.length === 0) return null;
  if (!targetMint) return list[0];

  const scored = list.map((pool, index) => {
    const attr = pool?.attributes || {};
    const rel = pool?.relationships || {};
    const baseMint = extractMintFromRelId(rel?.base_token?.data?.id);
    const quoteMint = extractMintFromRelId(rel?.quote_token?.data?.id);
    const reserve = toNum(attr.reserve_in_usd, 0);
    const basePrice = toNum(attr.base_token_price_usd, 0);
    const quotePrice = toNum(attr.quote_token_price_usd, 0);

    let priority = 0;
    if (baseMint === targetMint) {
      priority = basePrice > 0 && reserve > 0 ? 4 : basePrice > 0 ? 3 : 1;
    } else if (quoteMint === targetMint) {
      priority = quotePrice > 0 && reserve > 0 ? 2 : quotePrice > 0 ? 1 : 0;
    }

    return { pool, priority, reserve, index };
  });

  scored.sort((a, b) => {
    if (b.priority !== a.priority) return b.priority - a.priority;
    if (b.reserve !== a.reserve) return b.reserve - a.reserve;
    return a.index - b.index;
  });

  return scored[0]?.pool || list[0];
}

/**
 * Extracts target-side price USD from a pool object without confusing base vs quote tokens.
 */
export function resolveTargetTokenPriceUsd(pool, targetMint, fallbackPriceUsd = 0) {
  const attr = pool?.attributes || {};
  const rel = pool?.relationships || {};
  const baseMint = extractMintFromRelId(rel?.base_token?.data?.id);
  const quoteMint = extractMintFromRelId(rel?.quote_token?.data?.id);

  if (targetMint && quoteMint === targetMint && baseMint !== targetMint) {
    const quotePrice = toNum(attr.quote_token_price_usd, 0);
    if (quotePrice > 0) return { priceUsd: quotePrice, tokenSide: 'quote' };
    const tokenPrice = toNum(attr.token_price_usd, 0);
    if (tokenPrice > 0) return { priceUsd: tokenPrice, tokenSide: 'quote' };
    return { priceUsd: toNum(fallbackPriceUsd, 0), tokenSide: 'quote' };
  }

  const basePrice = toNum(attr.base_token_price_usd, 0);
  if (basePrice > 0) return { priceUsd: basePrice, tokenSide: 'base' };
  const tokenPrice = toNum(attr.token_price_usd, 0);
  if (tokenPrice > 0) return { priceUsd: tokenPrice, tokenSide: 'base' };
  return { priceUsd: toNum(fallbackPriceUsd, 0), tokenSide: 'base' };
}

export function normalizePoolRow(pool, extras = {}) {
  const attr = pool?.attributes || {};
  const rel = pool?.relationships || {};
  const baseMint = extractMintFromRelId(rel?.base_token?.data?.id);
  const quoteMint = extractMintFromRelId(rel?.quote_token?.data?.id);
  const targetMint = extras.mint || baseMint;
  const { priceUsd, tokenSide } = resolveTargetTokenPriceUsd(pool, targetMint, extras.tokenPriceUsd || 0);
  const isQuoteSide = tokenSide === 'quote';
  const counterMint = isQuoteSide ? baseMint : quoteMint;

  const dexId = rel?.dex?.data?.id || 'solana-dex';
  const name = attr.name || `${extras.symbol || 'TOKEN'} / USDC`;
  const pairParts = name.split('/').map((s) => s.trim());
  const inferredSymbol = isQuoteSide && pairParts[1] ? pairParts[1] : pairParts[0] || 'TOKEN';
  const symbol = extras.symbol || inferredSymbol;

  const liquidityUsd = toNum(attr.reserve_in_usd, 0);
  const volume24hUsd = toNullableNum(attr.volume_usd?.h24);
  const volume1hUsd = toNum(attr.volume_usd?.h1, 0);

  // CoinGecko pool price_change_percentage tracks the base token; do not misattribute it to quote-side tokens.
  const change5mPct = isQuoteSide ? null : toNullableNum(attr.price_change_percentage?.m5);
  const change1hPct = isQuoteSide ? null : toNullableNum(attr.price_change_percentage?.h1);
  const change24hPct = isQuoteSide ? null : toNullableNum(attr.price_change_percentage?.h24);

  const tx1h = attr.transactions?.h1 || {};
  const rawBuys1h = toNum(tx1h.buys, 0);
  const rawSells1h = toNum(tx1h.sells, 0);
  // Buying the base token sells the quote token, and vice versa.
  const buys1h = isQuoteSide ? rawSells1h : rawBuys1h;
  const sells1h = isQuoteSide ? rawBuys1h : rawSells1h;
  const totalTx1h = buys1h + sells1h;
  const sellRatio1h = totalTx1h > 0 ? sells1h / totalTx1h : null;

  const createdAt = attr.pool_created_at || null;
  const ageHours = createdAt
    ? Math.max(0, (Date.now() - new Date(createdAt).getTime()) / 3_600_000)
    : null;

  const quickScore = computeQuickPoolRiskScore({
    liquidityUsd,
    volume24hUsd,
    change1hPct,
    sellRatio1h,
    ageHours,
    symbol,
    pairLabel: name,
  });

  const cleanImageUrl = sanitizeTokenImageUrl(extras.imageUrl);
  if (cleanImageUrl && targetMint) rememberTokenImage(targetMint, cleanImageUrl);

  return {
    poolAddress: attr.address || extractMintFromRelId(pool?.id),
    tokenMint: targetMint,
    quoteMint: counterMint,
    tokenSide,
    symbol,
    name: extras.tokenName || name,
    pairLabel: name,
    dex: dexId,
    imageUrl: cleanImageUrl,
    isSeekerNative: targetMint === KNOWN_MINTS.SKR,
    priceUsd,
    liquidityUsd,
    volume1hUsd,
    volume24hUsd: volume24hUsd ?? 0,
    change5mPct,
    change1hPct,
    change24hPct,
    buys1h,
    sells1h,
    sellRatio1h: sellRatio1h !== null ? Number(sellRatio1h.toFixed(3)) : null,
    poolCreatedAt: createdAt,
    poolAgeHours: ageHours !== null ? Number(ageHours.toFixed(1)) : null,
    riskScore: quickScore.score,
    riskGrade: quickScore.grade,
    riskSummary: quickScore.summary,
  };
}

const LIQUIDITY_SCORE_TIERS = [
  [10_000_000, 96],
  [2_000_000, 92],
  [500_000, 88],
  [250_000, 84],
  [75_000, 76],
  [20_000, 64],
  [10_000, 50],
];

export function computeQuickPoolRiskScore({
  liquidityUsd,
  change1hPct = null,
  sellRatio1h = null,
  ageHours = null,
  symbol = '',
  pairLabel = '',
  volume24hUsd = null,
  suspiciousSymbol = false,
}) {
  liquidityUsd = toNum(liquidityUsd);
  let score = LIQUIDITY_SCORE_TIERS.find(([minimum]) => liquidityUsd >= minimum)?.[1] ?? 36;
  const reasons = [];

  if (suspiciousSymbol || detectSuspiciousSymbol(symbol, pairLabel).suspicious) {
    score -= 50;
    reasons.push('Confusable or spoofed symbol detected');
  }

  if (liquidityUsd < 10_000) {
    reasons.push('Thin liquidity (<$10K)');
  } else if (liquidityUsd < 75_000) {
    reasons.push('Long-tail pool depth');
  }

  if (change1hPct !== null && Number.isFinite(change1hPct)) {
    if (change1hPct <= -15) {
      score -= 24;
      reasons.push(`Sharp 1h drawdown (${change1hPct.toFixed(1)}%)`);
    } else if (change1hPct <= -6) {
      score -= 10;
      reasons.push(`Elevated 1h selloff (${change1hPct.toFixed(1)}%)`);
    }
  }

  if (sellRatio1h !== null && Number.isFinite(sellRatio1h)) {
    if (sellRatio1h >= 0.7) {
      score -= 16;
      reasons.push(`Heavy sell skew (${Math.round(sellRatio1h * 100)}% sells)`);
    } else if (sellRatio1h >= 0.58) {
      score -= 7;
    }
  }

  if (ageHours >= 4320) {
    score += 2;
  } else if (ageHours >= 720) {
    score += 1;
  } else if (ageHours !== null && ageHours < 24) {
    score -= 18;
    reasons.push('Brand-new pool (<24h)');
  } else if (ageHours !== null && ageHours < 168) {
    score -= 8;
    reasons.push('Young pool (<7d)');
  }

  if (volume24hUsd != null && liquidityUsd > 0) {
    const turnover = volume24hUsd / liquidityUsd;
    if (turnover < 0.02) score -= 4;
    if (turnover > 15) score -= 6;
  }
  if (liquidityUsd >= 75_000 && liquidityUsd < 250_000 && reasons.length === 0) {
    reasons.push('Moderate pool depth');
  }

  score = Math.max(5, Math.min(99, Math.round(score)));
  const grade = score >= 75 ? 'SAFE' : score >= 45 ? 'WATCH' : 'CRITICAL';
  const summary =
    reasons.length > 0
      ? reasons[0]
      : liquidityUsd >= 1_000_000
        ? 'Deep liquidity & balanced flow'
        : 'Healthy pool depth & steady flow';

  return { score, grade, summary };
}

/**
 * Analyzes recent pool trades oriented to the monitored target token's side (base vs quote).
 */
export function analyzePoolTradesForMint(tradesData, { tokenSide = 'base', whaleThresholdUsd = 2500 } = {}) {
  const tradeList = Array.isArray(tradesData?.data) ? tradesData.data : [];
  if (tradeList.length === 0) {
    return {
      available: false,
      sampleCount: 0,
      recentBuys: 0,
      recentSells: 0,
      recentBuyVolUsd: 0,
      recentSellVolUsd: 0,
      sellVolumeRatio: null,
      largestSellUsd: 0,
      largestSell: null,
      allSells: [],
      whaleSells: [],
      recentTrades: [],
    };
  }

  const sellKind = tokenSide === 'quote' ? 'buy' : 'sell';
  const buyKind = tokenSide === 'quote' ? 'sell' : 'buy';

  let recentBuys = 0;
  let recentSells = 0;
  let recentBuyVolUsd = 0;
  let recentSellVolUsd = 0;
  let largestSellUsd = 0;
  let largestSell = null;
  const allSells = [];
  const whaleSells = [];
  const recentTrades = [];

  for (const [index, t] of tradeList.entries()) {
    const a = t?.attributes || {};
    if (a.kind !== sellKind && a.kind !== buyKind) continue;
    const vol = toNum(a.volume_in_usd, 0);
    const selling = a.kind === sellKind;
    const entry = {
      txHash: a.tx_hash || '',
      fromAddress: a.tx_from_address || '',
      volumeUsd: Number(vol.toFixed(2)),
      priceUsd: selling
        ? toNum(a.price_from_in_usd || a.price_to_in_usd)
        : toNum(a.price_to_in_usd || a.price_from_in_usd),
      timestamp: a.block_timestamp || null,
    };
    recentTrades.push({ side: selling ? 'SELL' : 'BUY', ...entry });
    if (index >= 60) continue;

    if (selling) {
      recentSells += 1;
      recentSellVolUsd += vol;
      // Keep the legacy quote-side sell price fields used by existing monitor and audit clients.
      const legacySell = tokenSide === 'quote'
        ? { ...entry, priceUsd: toNum(a.price_to_in_usd || a.price_from_in_usd) }
        : entry;
      allSells.push(legacySell);
      if (vol > largestSellUsd) {
        largestSellUsd = vol;
        largestSell = legacySell;
      }
      if (vol >= whaleThresholdUsd) {
        whaleSells.push(legacySell);
      }
    } else {
      recentBuys += 1;
      recentBuyVolUsd += vol;
    }
  }

  const totalRecentVol = recentBuyVolUsd + recentSellVolUsd;
  const sellVolumeRatio = totalRecentVol > 0 ? Number((recentSellVolUsd / totalRecentVol).toFixed(3)) : null;
  const sortedWhaleSells = [...whaleSells].sort((a, b) => b.volumeUsd - a.volumeUsd);

  return {
    available: true,
    sampleCount: Math.min(tradeList.length, 60),
    recentBuys,
    recentSells,
    recentBuyVolUsd: Number(recentBuyVolUsd.toFixed(2)),
    recentSellVolUsd: Number(recentSellVolUsd.toFixed(2)),
    sellVolumeRatio,
    largestSellUsd: Number(largestSellUsd.toFixed(2)),
    largestSell,
    allSells,
    whaleSells: sortedWhaleSells.slice(0, 10),
    recentTrades: recentTrades
      .sort((a, b) => (Date.parse(b.timestamp) || 0) - (Date.parse(a.timestamp) || 0))
      .slice(0, 8),
  };
}

export function computeTokenRiskAudit({ mint, tokenInfo, pools, topHolders, trades, rpcMintInfo }) {
  const attr = tokenInfo?.data?.attributes || {};
  const topPool = selectBestPoolForMint(pools, mint);
  const poolRow = topPool
    ? normalizePoolRow(topPool, {
        mint,
        symbol: attr.symbol,
        tokenName: attr.name,
        imageUrl: attr.image_url,
        tokenPriceUsd: toNum(attr.price_usd, 0),
      })
    : null;

  const holdersList = topHolders?.data?.attributes?.holders || [];
  const hasHolders = holdersList.length > 0;
  const top10Pct = hasHolders
    ? holdersList.slice(0, 10).reduce((sum, h) => sum + toNum(h.percentage), 0)
    : null;
  const top1Pct = hasHolders ? toNum(holdersList[0].percentage) : null;

  const tradeStats = analyzePoolTradesForMint(trades, {
    tokenSide: poolRow?.tokenSide || 'base',
    whaleThresholdUsd: 2500,
  });

  const hasPool = Boolean(poolRow && poolRow.priceUsd > 0);
  const hasAuthorities = Boolean(rpcMintInfo);
  const hasTrades = tradeStats.available;

  const availability = {
    pool: hasPool,
    holders: hasHolders,
    authorities: hasAuthorities,
    trades: hasTrades,
  };
  const missingDataSources = Object.entries(availability)
    .filter(([, ok]) => !ok)
    .map(([k]) => k);

  const liquidityUsd = poolRow?.liquidityUsd || 0;
  const largestSellToLiqPct =
    hasTrades && liquidityUsd > 0 ? (tradeStats.largestSellUsd / liquidityUsd) * 100 : null;

  let score = 95;
  const findings = [];
  let hasCriticalFinding = false;
  let hasWatchFinding = false;

  const pushFinding = (finding) => {
    if (finding.severity === 'CRITICAL') hasCriticalFinding = true;
    if (finding.severity === 'WATCH') hasWatchFinding = true;
    findings.push(finding);
  };

  // 0. Symbol / Pair Impersonation Check
  const resolvedSymbol = attr.symbol || poolRow?.symbol || 'TOKEN';
  const symbolCheck = detectSuspiciousSymbol(resolvedSymbol, poolRow?.pairLabel || '');
  if (symbolCheck.suspicious) {
    score -= 50;
    pushFinding({
      code: symbolCheck.code,
      severity: 'CRITICAL',
      title: 'Suspicious or spoofed token symbol',
      value: resolvedSymbol,
      detail: symbolCheck.reason,
    });
  }

  // 1. Liquidity Depth
  if (!hasPool) {
    score -= 20;
    pushFinding({
      code: 'POOL_UNAVAILABLE',
      severity: 'UNKNOWN',
      title: 'Primary pool data unavailable',
      value: 'Unavailable',
      detail: 'CoinGecko did not return an active Solana pool with verified liquidity for this mint.',
    });
  } else if (liquidityUsd < 10_000) {
    score -= 36;
    pushFinding({
      code: 'LIQUIDITY_CRITICAL',
      severity: 'CRITICAL',
      title: 'Thin exit liquidity',
      value: `$${Math.round(liquidityUsd).toLocaleString('en-US')}`,
      detail: 'Pool reserve is under $10,000. Even small market sells can incur severe slippage.',
    });
  } else if (liquidityUsd < 75_000) {
    score -= 18;
    pushFinding({
      code: 'LIQUIDITY_WATCH',
      severity: 'WATCH',
      title: 'Long-tail pool depth',
      value: `$${Math.round(liquidityUsd).toLocaleString('en-US')}`,
      detail: 'Pool reserve is under $75,000. Monitor liquidity drain closely before sizing up.',
    });
  } else {
    pushFinding({
      code: 'LIQUIDITY_OK',
      severity: 'SAFE',
      title: 'Active pool liquidity',
      value: `$${Math.round(liquidityUsd).toLocaleString('en-US')}`,
      detail: `Primary pool on ${formatDexDisplay(poolRow?.dex)} holds active depth for exits.`,
    });
  }

  // 2. Top-10 Holder Concentration
  if (!hasHolders) {
    pushFinding({
      code: 'HOLDERS_UNAVAILABLE',
      severity: 'UNKNOWN',
      title: 'Top-holder distribution unavailable',
      value: 'Unavailable',
      detail: 'CoinGecko top-holder breakdown was not returned for this token; concentration is unverified.',
    });
  } else if (top10Pct >= 75) {
    score -= 22;
    pushFinding({
      code: 'TOP10_CONCENTRATED',
      severity: 'CRITICAL',
      title: 'Extreme holder concentration',
      value: `${top10Pct.toFixed(1)}% in Top 10`,
      detail: `Top 10 wallets control ${top10Pct.toFixed(1)}% of supply (largest holds ${top1Pct.toFixed(1)}%).`,
    });
  } else if (top10Pct >= 45) {
    score -= 10;
    pushFinding({
      code: 'TOP10_ELEVATED',
      severity: 'WATCH',
      title: 'Elevated top-holder share',
      value: `${top10Pct.toFixed(1)}% in Top 10`,
      detail: `Top 10 wallets hold ${top10Pct.toFixed(1)}% (including exchange/program vaults if labeled).`,
    });
  } else {
    pushFinding({
      code: 'TOP10_DISTRIBUTED',
      severity: 'SAFE',
      title: 'Distributed holder base',
      value: `${top10Pct.toFixed(1)}% in Top 10`,
      detail: 'No extreme single-cluster concentration detected across top 10 holders.',
    });
  }

  // 3. On-Chain Mint & Freeze Authority (Real Solana RPC)
  if (!hasAuthorities) {
    pushFinding({
      code: 'AUTHORITIES_UNAVAILABLE',
      severity: 'UNKNOWN',
      title: 'On-chain mint & freeze authorities unverified',
      value: 'RPC unavailable',
      detail: 'Solana RPC authority check did not complete. Do not assume mint/freeze powers are revoked.',
    });
  } else {
    if (!rpcMintInfo.isFreezeRevoked) {
      score -= 28;
      pushFinding({
        code: 'FREEZE_ACTIVE',
        severity: 'CRITICAL',
        title: 'Freeze authority is ACTIVE',
        value: 'Can freeze wallets',
        detail: 'Token issuer retains Solana freeze authority and could block accounts from selling.',
      });
    } else {
      pushFinding({
        code: 'FREEZE_REVOKED',
        severity: 'SAFE',
        title: 'Freeze authority revoked',
        value: 'Revoked on-chain',
        detail: 'Verified on Solana Mainnet RPC: no account freeze authority exists.',
      });
    }

    if (!rpcMintInfo.isMintRevoked) {
      score -= 12;
      pushFinding({
        code: 'MINT_ACTIVE',
        severity: 'WATCH',
        title: 'Mint authority active',
        value: 'Supply can expand',
        detail: 'Verified on Solana RPC: mint authority is still assigned (normal for some ecosystem tokens).',
      });
    } else {
      pushFinding({
        code: 'MINT_REVOKED',
        severity: 'SAFE',
        title: 'Mint authority revoked',
        value: 'Fixed supply',
        detail: 'Verified on Solana Mainnet RPC: no new tokens can be minted.',
      });
    }
  }

  // 4. Recent Whale Sell Pressure
  if (!hasTrades || tradeStats.sellVolumeRatio === null) {
    pushFinding({
      code: 'TRADES_UNAVAILABLE',
      severity: 'UNKNOWN',
      title: 'Recent trade flow unavailable',
      value: 'Unavailable',
      detail: 'Recent pool trade stream was unavailable or empty; buy/sell pressure is unverified.',
    });
  } else if ((largestSellToLiqPct !== null && largestSellToLiqPct >= 5) || tradeStats.sellVolumeRatio >= 0.72) {
    score -= 18;
    pushFinding({
      code: 'SELL_PRESSURE_HIGH',
      severity: 'CRITICAL',
      title: 'Heavy sell pressure detected',
      value: `${Math.round(tradeStats.sellVolumeRatio * 100)}% sell vol`,
      detail: `Largest recent sell was $${Math.round(tradeStats.largestSellUsd).toLocaleString('en-US')}${
        largestSellToLiqPct !== null ? ` (${largestSellToLiqPct.toFixed(2)}% of pool reserve)` : ''
      }.`,
    });
  } else if (tradeStats.sellVolumeRatio >= 0.58) {
    score -= 7;
    pushFinding({
      code: 'SELL_PRESSURE_WATCH',
      severity: 'WATCH',
      title: 'Moderate sell skew',
      value: `${Math.round(tradeStats.sellVolumeRatio * 100)}% sell vol`,
      detail: `Recent ${tradeStats.sampleCount} trades show ${tradeStats.recentSells} sells vs ${tradeStats.recentBuys} buys.`,
    });
  } else {
    pushFinding({
      code: 'SELL_PRESSURE_BALANCED',
      severity: 'SAFE',
      title: 'Balanced trade flow',
      value: `${tradeStats.recentBuys}B / ${tradeStats.recentSells}S`,
      detail: `Recent ${tradeStats.sampleCount} trades show buy/sell equilibrium (${Math.round((1 - tradeStats.sellVolumeRatio) * 100)}% buy volume).`,
    });
  }

  const availableCount = Object.values(availability).filter(Boolean).length;
  const boundedScore = availableCount === 0 ? null : Math.max(5, Math.min(99, Math.round(score)));
  const dataStatus = missingDataSources.length === 0 ? 'COMPLETE' : 'DEGRADED';

  let riskGrade;
  if (availableCount === 0 || (!hasPool && !hasCriticalFinding)) {
    riskGrade = 'UNKNOWN';
  } else if (hasCriticalFinding || (boundedScore !== null && boundedScore < 45)) {
    riskGrade = 'CRITICAL';
  } else if (hasWatchFinding || (boundedScore !== null && boundedScore < 75)) {
    riskGrade = 'WATCH';
  } else if (missingDataSources.length > 0) {
    // Never award green SAFE when required safety signals are missing.
    riskGrade = 'DEGRADED';
  } else {
    riskGrade = 'SAFE';
  }

  const recommendedAction =
    riskGrade === 'CRITICAL'
      ? 'High drain or exit risk — set a tight guard alert or prepare an emergency exit to USDC.'
      : riskGrade === 'UNKNOWN'
        ? `Insufficient verified on-chain data (missing: ${missingDataSources.join(', ')}). Treat as unverified.`
        : riskGrade === 'DEGRADED'
          ? `Partial safety data only (missing: ${missingDataSources.join(', ')}). Do not assume safe until all checks recover.`
          : riskGrade === 'WATCH'
            ? 'Monitor liquidity threshold closely and enable push alerts before holding overnight.'
            : 'All on-chain liquidity, holder, authority, and trade-flow checks passed. Enable passive drain guard.';

  return {
    mint,
    name: attr.name || poolRow?.name || 'Unknown Solana Token',
    symbol: resolvedSymbol,
    decimals: rpcMintInfo?.decimals ?? toNum(attr.decimals, 6),
    imageUrl: rememberTokenImage(mint, attr.image_url) || sanitizeTokenImageUrl(attr.image_url),
    isSeekerNative: mint === KNOWN_MINTS.SKR,
    gtScore: attr.gt_score != null ? Number(toNum(attr.gt_score).toFixed(1)) : null,
    priceUsd: poolRow?.priceUsd || toNum(attr.price_usd, 0),
    tokenSide: poolRow?.tokenSide || null,
    liquidityUsd,
    volume24hUsd: poolRow?.volume24hUsd || 0,
    change5mPct: poolRow?.change5mPct ?? null,
    change1hPct: poolRow?.change1hPct ?? null,
    change24hPct: poolRow?.change24hPct ?? null,
    poolAgeHours: poolRow?.poolAgeHours ?? null,
    primaryPool: poolRow,
    poolsCount: (pools?.data || []).length,
    dataStatus,
    availability,
    missingDataSources,
    authorities: rpcMintInfo
      ? {
          mintAuthority: rpcMintInfo.mintAuthority,
          freezeAuthority: rpcMintInfo.freezeAuthority,
          isMintRevoked: rpcMintInfo.isMintRevoked,
          isFreezeRevoked: rpcMintInfo.isFreezeRevoked,
          tokenProgram: rpcMintInfo.tokenProgram,
        }
      : null,
    holders: {
      available: hasHolders,
      top1Pct: top1Pct !== null ? Number(top1Pct.toFixed(2)) : null,
      top10Pct: top10Pct !== null ? Number(top10Pct.toFixed(2)) : null,
      sampleSize: holdersList.length,
      topHolders: holdersList.slice(0, 8).map((h) => ({
        rank: h.rank,
        address: h.address,
        label: h.label || null,
        percentage: Number(toNum(h.percentage).toFixed(2)),
      })),
    },
    flow: {
      available: hasTrades,
      sampleCount: tradeStats.sampleCount,
      recentBuys: tradeStats.recentBuys,
      recentSells: tradeStats.recentSells,
      recentBuyVolUsd: tradeStats.recentBuyVolUsd,
      recentSellVolUsd: tradeStats.recentSellVolUsd,
      sellVolumeRatio: tradeStats.sellVolumeRatio,
      largestSellUsd: tradeStats.largestSellUsd,
      largestSellToLiqPct: largestSellToLiqPct !== null ? Number(largestSellToLiqPct.toFixed(2)) : null,
      whaleSells: tradeStats.whaleSells.slice(0, 6),
      recentTrades: tradeStats.recentTrades.slice(0, 8),
    },
    riskScore: boundedScore,
    riskGrade,
    recommendedAction,
    findings,
  };
}

export async function fetchFeaturedWatchlist() {
  const proofs = [];
  const results = [];
  const seenMints = new Set();

  const [skrInfoRes, skrPoolsRes, topPoolsRes, longTailRes] = await Promise.allSettled([
    fetchTokenInfo(KNOWN_MINTS.SKR),
    fetchTokenPools(KNOWN_MINTS.SKR),
    cgFetch(
      '/onchain/pools/megafilter?networks=solana&reserve_in_usd_min=50000&sort=h24_volume_usd_desc&page=1&include=base_token,quote_token',
      { ttlMs: 25000 },
    ),
    cgFetch(
      '/onchain/pools/megafilter?networks=solana&reserve_in_usd_min=8000&reserve_in_usd_max=180000&h24_volume_usd_min=15000&sort=h24_volume_usd_desc&page=1&include=base_token,quote_token',
      { ttlMs: 25000 },
    ),
  ]);

  if (skrInfoRes.status === 'fulfilled') proofs.push(skrInfoRes.value.proof);
  if (skrPoolsRes.status === 'fulfilled') {
    proofs.push(skrPoolsRes.value.proof);
    const skrPool = selectBestPoolForMint(skrPoolsRes.value.data, KNOWN_MINTS.SKR);
    if (skrPool) {
      const attr = skrInfoRes.status === 'fulfilled' ? skrInfoRes.value.data?.data?.attributes || {} : {};
      const row = normalizePoolRow(skrPool, {
        mint: KNOWN_MINTS.SKR,
        symbol: attr.symbol || 'SKR',
        tokenName: attr.name || 'Seeker',
        imageUrl: sanitizeTokenImageUrl(attr.image_url),
        tokenPriceUsd: toNum(attr.price_usd, 0),
      });
      results.push({ ...row, category: 'SEEKER_NATIVE' });
      seenMints.add(KNOWN_MINTS.SKR);
    }
  }

  const addPoolBatch = (settled, category, maxAdd, minReserveUsd, maxReserveUsd = 500_000_000) => {
    if (settled.status !== 'fulfilled') return;
    proofs.push(settled.value.proof);
    const includedMap = extractIncludedTokenMap(settled.value.data);
    let added = 0;
    for (const pool of settled.value.data?.data || []) {
      const baseMint = extractMintFromRelId(pool?.relationships?.base_token?.data?.id);
      const tokenMeta = includedMap.get(baseMint);
      const row = normalizePoolRow(pool, {
        tokenName: tokenMeta?.name || undefined,
        imageUrl: tokenMeta?.imageUrl || null,
      });
      if (!row.tokenMint || seenMints.has(row.tokenMint)) continue;
      if (row.priceUsd <= 0 || row.liquidityUsd < minReserveUsd || row.liquidityUsd > maxReserveUsd) continue;
      if (STABLECOIN_MINTS.has(row.tokenMint)) continue;
      const upperSym = String(row.symbol || '').trim().toUpperCase();
      if (['USDC', 'USDT', 'USDG', 'PYUSD', 'USDS', 'FDUSD'].includes(upperSym)) continue;
      if (detectSuspiciousSymbol(row.symbol, row.pairLabel).suspicious) continue;
      // Reject ghost/inflated-reserve pools with >$50M reported depth but near-zero real trading activity
      if (row.liquidityUsd > 50_000_000 && row.volume24hUsd < 10_000) continue;
      seenMints.add(row.tokenMint);
      results.push({ ...row, category });
      added += 1;
      if (added >= maxAdd) break;
    }
  };

  addPoolBatch(topPoolsRes, 'ACTIVE_LIQUID', 5, 50_000, 500_000_000);
  addPoolBatch(longTailRes, 'LONG_TAIL_WATCH', 6, 5_000, 250_000);

  await backfillPoolRowsTokenMeta(results, { proofs });

  return {
    items: results,
    proofs,
  };
}
