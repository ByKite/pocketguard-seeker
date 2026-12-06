// Real-time PocketGuard watch rules, bounded rotating pool-drain & whale-sell polling, and SSE alert dispatcher.

import { EventEmitter } from 'node:events';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import {
  ATTRIBUTION,
  KNOWN_MINTS,
  analyzePoolTradesForMint,
  fetchMultiTokensMeta,
  fetchPoolTrades,
  fetchTokenPools,
  getCachedTokenImageUrl,
  normalizePoolRow,
  selectBestPoolForMint,
  toNum,
} from './coingecko.mjs';
import { fetchJupiterQuote } from './solana.mjs';

const MAX_DEVICES = 400;
const MAX_RULES_PER_DEVICE = 15;
const MAX_ALERTS_PER_DEVICE = 60;
const DEFAULT_BATCH_SIZE = 12;
const ALERT_COOLDOWN_MS = 180_000;
const MAX_SEEN_TX_PER_MINT = 120;

const rulesByDevice = new Map();
const alertsByDevice = new Map();
const lastPoolSnapshots = new Map();
const seenWhaleTxByMint = new Map();
const alertCooldowns = new Map();
const priorityDevices = new Set();

let pollCursor = 0;
let priorityPollCursor = 0;
let pollCycleTick = 0;

export const alertBus = new EventEmitter();
alertBus.setMaxListeners(200);

function getMonitorStatePath() {
  const raw = (process.env.STATE_FILE || '').trim();
  return raw || null;
}

function persistMonitorState() {
  const filePath = getMonitorStatePath();
  if (!filePath) return;
  try {
    fs.mkdirSync(path.dirname(filePath), { recursive: true });
    const payload = {
      version: 1,
      updatedAt: new Date().toISOString(),
      rulesByDevice: Object.fromEntries(rulesByDevice.entries()),
      priorityDevices: Array.from(priorityDevices.values()),
    };
    const tmp = `${filePath}.${process.pid}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(payload), { encoding: 'utf8', mode: 0o600 });
    fs.renameSync(tmp, filePath);
  } catch {
    // Non-fatal persistence error; keep in-memory state active
  }
}

export function loadMonitorStateFromDisk() {
  const filePath = getMonitorStatePath();
  if (!filePath || !fs.existsSync(filePath)) return false;
  try {
    const parsed = JSON.parse(fs.readFileSync(filePath, 'utf8'));
    rulesByDevice.clear();
    priorityDevices.clear();
    if (parsed?.rulesByDevice && typeof parsed.rulesByDevice === 'object') {
      for (const [deviceId, rules] of Object.entries(parsed.rulesByDevice)) {
        if (!Array.isArray(rules) || rules.length === 0) continue;
        try {
          const validId = assertValidDeviceId(deviceId);
          rulesByDevice.set(validId, rules.slice(0, MAX_RULES_PER_DEVICE));
        } catch {
          // Skip invalid device key
        }
      }
    }
    if (Array.isArray(parsed?.priorityDevices)) {
      for (const id of parsed.priorityDevices) {
        try {
          priorityDevices.add(assertValidDeviceId(id));
        } catch {
          // Skip invalid device key
        }
      }
    }
    return true;
  } catch {
    return false;
  }
}

function shortAddress(addr) {
  if (!addr || addr.length < 12) return addr || '';
  return `${addr.slice(0, 4)}...${addr.slice(-4)}`;
}

function assertValidDeviceId(raw) {
  const id = String(raw || '').trim().slice(0, 64);
  if (!id || !/^[a-zA-Z0-9._:-]+$/.test(id)) {
    throw new Error('Invalid authenticated deviceId');
  }
  return id;
}

export function setDevicePriority(deviceId, isPriority) {
  const id = assertValidDeviceId(deviceId);
  if (isPriority) {
    priorityDevices.add(id);
  } else {
    priorityDevices.delete(id);
  }
  persistMonitorState();
  return priorityDevices.has(id);
}

export function isDevicePriority(deviceId) {
  return priorityDevices.has(assertValidDeviceId(deviceId));
}

export function getRules(deviceId) {
  const id = assertValidDeviceId(deviceId);
  return rulesByDevice.get(id) || [];
}

export function upsertRule(deviceId, input) {
  const id = assertValidDeviceId(deviceId);
  if (!rulesByDevice.has(id) && rulesByDevice.size >= MAX_DEVICES) {
    const oldest = rulesByDevice.keys().next().value;
    if (oldest) rulesByDevice.delete(oldest);
  }
  const existing = rulesByDevice.get(id) || [];
  const filtered = existing.filter((r) => r.tokenMint !== input.tokenMint);

  const rule = {
    id: input.id || `rule_${crypto.randomBytes(4).toString('hex')}`,
    deviceId: id,
    tokenMint: input.tokenMint,
    symbol: input.symbol || 'TOKEN',
    minLiquidityUsd: toNum(input.minLiquidityUsd, 25_000),
    maxDrop5mPct: Math.abs(toNum(input.maxDrop5mPct, 8)),
    maxWhaleSellUsd: toNum(input.maxWhaleSellUsd, 10_000),
    emergencyAmountAtomic: String(input.emergencyAmountAtomic || '100000000'),
    enabled: input.enabled !== false,
    updatedAt: new Date().toISOString(),
  };

  const next = [rule, ...filtered].slice(0, MAX_RULES_PER_DEVICE);
  rulesByDevice.set(id, next);
  persistMonitorState();
  return rule;
}

export function deleteRule(deviceId, tokenMint) {
  const id = assertValidDeviceId(deviceId);
  if (!rulesByDevice.has(id)) {
    // Do not insert empty entries for non-existent devices.
    return false;
  }
  const existing = rulesByDevice.get(id);
  const next = existing.filter((r) => r.tokenMint !== tokenMint);
  if (next.length === existing.length) {
    return false;
  }
  if (next.length === 0) {
    rulesByDevice.delete(id);
  } else {
    rulesByDevice.set(id, next);
  }
  persistMonitorState();
  return true;
}

export function getAlerts(deviceId, sinceIso = null) {
  const id = assertValidDeviceId(deviceId);
  const list = alertsByDevice.get(id) || [];
  if (!sinceIso) return list;
  const sinceMs = Date.parse(sinceIso);
  if (!Number.isFinite(sinceMs)) return list;
  return list.filter((a) => Date.parse(a.createdAt) > sinceMs);
}

export function pushAlert(deviceId, alert) {
  const id = assertValidDeviceId(deviceId);
  if (!alertsByDevice.has(id) && alertsByDevice.size >= MAX_DEVICES) {
    const oldest = alertsByDevice.keys().next().value;
    if (oldest) alertsByDevice.delete(oldest);
  }
  const full = {
    alertId: `alrt_${crypto.randomBytes(5).toString('hex')}`,
    deviceId: id,
    createdAt: new Date().toISOString(),
    attribution: ATTRIBUTION,
    ...alert,
  };
  const list = [full, ...(alertsByDevice.get(id) || [])].slice(0, MAX_ALERTS_PER_DEVICE);
  alertsByDevice.set(id, list);
  alertBus.emit(`alert:${id}`, full);
  return full;
}

function shouldEmitWithCooldown(key, nowMs, cooldownMs = ALERT_COOLDOWN_MS) {
  const last = alertCooldowns.get(key) || 0;
  if (nowMs - last < cooldownMs) return false;
  if (alertCooldowns.size > 2000) alertCooldowns.clear();
  alertCooldowns.set(key, nowMs);
  return true;
}

function rememberSeenTx(mint, txHash) {
  if (!txHash) return;
  let set = seenWhaleTxByMint.get(mint);
  if (!set) {
    set = new Set();
    seenWhaleTxByMint.set(mint, set);
  }
  if (set.size >= MAX_SEEN_TX_PER_MINT) {
    const first = set.values().next().value;
    if (first) set.delete(first);
  }
  set.add(txHash);
}

export async function triggerTestDrill({
  deviceId,
  tokenMint = KNOWN_MINTS.SKR,
  symbol = 'SKR',
  amountAtomic = '100000000',
}) {
  const id = assertValidDeviceId(deviceId);
  let livePriceUsd = 0;
  let liveLiquidityUsd = 0;
  let pairLabel = `${symbol} / USDC`;
  let poolAddress = null;
  let quoteOutUsdc = null;
  let priceImpactPct = 0;

  try {
    const { data } = await fetchTokenPools(tokenMint);
    const pool = selectBestPoolForMint(data, tokenMint);
    if (pool) {
      const row = normalizePoolRow(pool, { mint: tokenMint, symbol });
      livePriceUsd = row.priceUsd;
      liveLiquidityUsd = row.liquidityUsd;
      pairLabel = row.pairLabel;
      poolAddress = row.poolAddress || null;
      symbol = row.symbol || symbol;
    }
  } catch {
    // Continue with drill using Jupiter quote
  }

  try {
    const q = await fetchJupiterQuote({
      inputMint: tokenMint,
      outputMint: KNOWN_MINTS.USDC,
      amountAtomic,
      slippageBps: 150,
    });
    quoteOutUsdc = Number((Number(q.quote.outAmount || 0) / 1e6).toFixed(4));
    priceImpactPct = Number((toNum(q.quote.priceImpactPct) * 100).toFixed(4));
  } catch {
    // Optional if micro-cap unroutable
  }

  let imageUrl = getCachedTokenImageUrl(tokenMint);
  if (!imageUrl) {
    try {
      const { metaByMint } = await fetchMultiTokensMeta([tokenMint]);
      imageUrl = metaByMint.get(tokenMint)?.imageUrl || null;
    } catch {
      // Optional icon lookup
    }
  }

  const simulatedDropPct = -18.4;
  return pushAlert(id, {
    isTestDrill: true,
    severity: 'CRITICAL',
    type: 'LIQUIDITY_DRAIN_DRILL',
    tokenMint,
    poolAddress,
    symbol,
    pairLabel,
    imageUrl,
    title: `[TEST DRILL] ${symbol} Pool Drain Guard Triggered`,
    body: `${poolAddress ? `Pool ${shortAddress(poolAddress)} · ` : ''}Live CoinGecko depth $${Math.round(liveLiquidityUsd).toLocaleString('en-US')} · Simulated ${simulatedDropPct}% 5m drain drill. Tap Emergency Exit to sign Jupiter swap to USDC via MWA.`,
    metrics: {
      livePriceUsd,
      liveLiquidityUsd,
      simulatedDropPct,
      change5mPct: simulatedDropPct,
      thresholdLiquidityUsd: null,
      quoteOutUsdc,
      priceImpactPct,
    },
    action: {
      type: 'EMERGENCY_EXIT_USDC',
      inputMint: tokenMint,
      outputMint: KNOWN_MINTS.USDC,
      amountAtomic: String(amountAtomic),
      slippageBps: 150,
    },
  });
}

function selectRotatingBatch(allMints, batchSize, priorityOnly = false) {
  if (allMints.length === 0) return [];
  const count = Math.min(batchSize, allMints.length);
  const currentCursor = priorityOnly ? priorityPollCursor : pollCursor;
  const start = currentCursor % allMints.length;
  const batch = [];
  for (let i = 0; i < count; i += 1) {
    batch.push(allMints[(start + i) % allMints.length]);
  }
  const nextCursor = (start + count) % allMints.length;
  if (priorityOnly) {
    priorityPollCursor = nextCursor;
  } else {
    pollCursor = nextCursor;
  }
  return batch;
}

export async function runMonitorTick({
  batchSize = DEFAULT_BATCH_SIZE,
  fetchPoolsFn = fetchTokenPools,
  fetchTradesFn = fetchPoolTrades,
  quoteFn = fetchJupiterQuote,
  cooldownMs = ALERT_COOLDOWN_MS,
  priorityOnly = false,
} = {}) {
  const watchedMintsSet = new Set();
  for (const [deviceId, rules] of rulesByDevice.entries()) {
    if (priorityOnly && !priorityDevices.has(deviceId)) continue;
    for (const r of rules) {
      if (r.enabled) watchedMintsSet.add(r.tokenMint);
    }
  }
  if (watchedMintsSet.size === 0) return { checkedMints: [], emittedAlerts: [], priorityOnly };

  const sortedMints = Array.from(watchedMintsSet).sort();
  const batch = selectRotatingBatch(sortedMints, batchSize, priorityOnly);
  const emittedAlerts = [];
  const nowMs = Date.now();

  for (const mint of batch) {
    try {
      const { data } = await fetchPoolsFn(mint);
      const topPool = selectBestPoolForMint(data, mint);
      if (!topPool) continue;
      const row = normalizePoolRow(topPool, { mint });
      const prev = lastPoolSnapshots.get(mint);
      lastPoolSnapshots.set(mint, row);

      const liqDropPct =
        prev && prev.liquidityUsd > 0
          ? ((row.liquidityUsd - prev.liquidityUsd) / prev.liquidityUsd) * 100
          : 0;

      const matchedEntries = [];
      let needsTradesCheck = false;
      for (const [deviceId, rules] of rulesByDevice.entries()) {
        if (priorityOnly && !priorityDevices.has(deviceId)) continue;
        const rule = rules.find((r) => r.enabled && r.tokenMint === mint);
        if (!rule) continue;
        matchedEntries.push({ deviceId, rule });
        if (rule.maxWhaleSellUsd > 0) needsTradesCheck = true;
      }

      let largestFreshSell = null;
      if (needsTradesCheck && row.poolAddress) {
        try {
          const tradesRes = await fetchTradesFn(row.poolAddress);
          const tradeStats = analyzePoolTradesForMint(tradesRes?.data, {
            tokenSide: row.tokenSide,
            whaleThresholdUsd: 0,
          });
          const seenSet = seenWhaleTxByMint.get(mint);
          const candidateSells = Array.isArray(tradeStats.allSells) ? tradeStats.allSells : tradeStats.whaleSells;
          for (const sell of candidateSells) {
            if (sell.txHash && seenSet?.has(sell.txHash)) continue;
            if (!largestFreshSell || sell.volumeUsd > largestFreshSell.volumeUsd) {
              largestFreshSell = sell;
            }
          }
        } catch {
          // Non-fatal trade feed error; continue evaluating pool depth & drawdown rules.
        }
      }

      let whaleSellAlerted = false;
      for (const { deviceId, rule } of matchedEntries) {
        const breachedLiq = row.liquidityUsd > 0 && row.liquidityUsd < rule.minLiquidityUsd;
        const breachedDrop =
          (row.change5mPct !== null && row.change5mPct <= -rule.maxDrop5mPct) || liqDropPct <= -12;
        const breachedWhale = Boolean(
          rule.maxWhaleSellUsd > 0 && largestFreshSell && largestFreshSell.volumeUsd >= rule.maxWhaleSellUsd,
        );

        if (!breachedLiq && !breachedDrop && !breachedWhale) continue;

        const alertType = breachedLiq
          ? 'LIQUIDITY_THRESHOLD_BREACH'
          : breachedWhale
            ? 'WHALE_SELL_BREACH'
            : 'PRICE_DROP_BREACH';

        const cooldownKey = `${deviceId}:${mint}:${alertType}`;
        if (!shouldEmitWithCooldown(cooldownKey, nowMs, cooldownMs)) continue;

        if (breachedWhale && largestFreshSell?.txHash) {
          whaleSellAlerted = true;
        }

        let quoteOutUsdc = null;
        let priceImpactPct = null;
        if (typeof quoteFn === 'function') {
          try {
            const q = await quoteFn({
              inputMint: mint,
              outputMint: KNOWN_MINTS.USDC,
              amountAtomic: rule.emergencyAmountAtomic,
              slippageBps: 150,
            });
            if (q?.quote?.outAmount) {
              quoteOutUsdc = Number((Number(q.quote.outAmount) / 1e6).toFixed(4));
            }
            if (q?.quote?.priceImpactPct !== undefined) {
              priceImpactPct = Number((toNum(q.quote.priceImpactPct) * 100).toFixed(4));
            }
          } catch {
            // Non-fatal: keep quoteOutUsdc null and let the user quote on Exit Sheet
          }
        }

        const sym = row.symbol || rule.symbol;
        const poolPrefix = row.poolAddress ? `Pool ${shortAddress(row.poolAddress)} · ` : '';
        const title = breachedLiq
          ? `${sym} Depth Below $${Math.round(rule.minLiquidityUsd).toLocaleString('en-US')}`
          : breachedWhale
            ? `${sym} Whale Sell $${Math.round(largestFreshSell.volumeUsd).toLocaleString('en-US')}`
            : `${sym} 5m Drawdown (${(row.change5mPct ?? liqDropPct).toFixed(1)}%)`;

        const body = breachedLiq
          ? `${poolPrefix}Live depth $${Math.round(row.liquidityUsd).toLocaleString('en-US')} fell below $${Math.round(rule.minLiquidityUsd).toLocaleString('en-US')} floor.`
          : breachedWhale
            ? `${poolPrefix}Whale sell $${Math.round(largestFreshSell.volumeUsd).toLocaleString('en-US')} on ${sym} exceeded $${Math.round(rule.maxWhaleSellUsd).toLocaleString('en-US')} limit.`
            : `${poolPrefix}Rapid 5m drawdown ${(row.change5mPct ?? 0).toFixed(2)}% (liq change ${liqDropPct.toFixed(1)}%).`;

        const alert = pushAlert(deviceId, {
          isTestDrill: false,
          severity: 'CRITICAL',
          type: alertType,
          tokenMint: mint,
          poolAddress: row.poolAddress || null,
          symbol: sym,
          pairLabel: row.pairLabel,
          imageUrl: row.imageUrl || getCachedTokenImageUrl(mint) || null,
          title,
          body,
          metrics: {
            livePriceUsd: row.priceUsd,
            liveLiquidityUsd: row.liquidityUsd,
            change5mPct: row.change5mPct,
            liqDropPct: Number(liqDropPct.toFixed(2)),
            thresholdLiquidityUsd: rule.minLiquidityUsd,
            thresholdDrop5mPct: rule.maxDrop5mPct,
            thresholdWhaleSellUsd: rule.maxWhaleSellUsd,
            whaleSellUsd: breachedWhale ? largestFreshSell.volumeUsd : null,
            whaleTxHash: breachedWhale ? largestFreshSell.txHash || null : null,
            quoteOutUsdc,
            priceImpactPct,
          },
          action: {
            type: 'EMERGENCY_EXIT_USDC',
            inputMint: mint,
            outputMint: KNOWN_MINTS.USDC,
            amountAtomic: rule.emergencyAmountAtomic,
            slippageBps: 150,
          },
        });
        emittedAlerts.push(alert);
      }

      if (whaleSellAlerted && largestFreshSell?.txHash) {
        rememberSeenTx(mint, largestFreshSell.txHash);
      }
    } catch {
      // Non-fatal single-mint error
    }
  }

  return { checkedMints: batch, emittedAlerts, priorityOnly };
}

let pollTimer = null;

export function startMonitorLoop() {
  if (pollTimer) return;
  // Base tick runs every 10s: SGT/$SKR priority devices poll every 10s, standard devices every 30s (every 3rd tick).
  pollTimer = setInterval(() => {
    pollCycleTick += 1;
    const isFullCycle = pollCycleTick % 3 === 0;
    if (isFullCycle) {
      runMonitorTick({ priorityOnly: false }).catch(() => {});
    } else if (priorityDevices.size > 0) {
      runMonitorTick({ priorityOnly: true }).catch(() => {});
    }
  }, 10_000);
  pollTimer.unref?.();
}

export function getMonitorStats() {
  let totalRules = 0;
  for (const r of rulesByDevice.values()) totalRules += r.length;
  return {
    activeDevices: rulesByDevice.size,
    priorityDevices: priorityDevices.size,
    standardIntervalSec: 30,
    priorityIntervalSec: 10,
    totalRules,
    trackedSnapshots: lastPoolSnapshots.size,
    pollCursor,
    persistenceEnabled: Boolean(getMonitorStatePath()),
  };
}

export function resetMonitorStateForTests() {
  rulesByDevice.clear();
  alertsByDevice.clear();
  lastPoolSnapshots.clear();
  seenWhaleTxByMint.clear();
  alertCooldowns.clear();
  priorityDevices.clear();
  pollCursor = 0;
  priorityPollCursor = 0;
  pollCycleTick = 0;
}
