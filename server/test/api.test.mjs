import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { PublicKey } from '@solana/web3.js';
import { createApp } from '../server.mjs';
import {
  KNOWN_MINTS,
  analyzePoolTradesForMint,
  backfillPoolRowsTokenMeta,
  computeQuickPoolRiskScore,
  computeTokenRiskAudit,
  detectSuspiciousSymbol,
  extractIncludedTokenMap,
  fetchMultiTokensMeta,
  fetchPoolByAddress,
  normalizePoolRow,
  resolveMintFromPoolPayload,
  resolveTargetTokenPriceUsd,
  sanitizeTokenImageUrl,
  selectBestPoolForMint,
} from '../lib/coingecko.mjs';
import {
  SGT_GROUP_ADDRESS,
  TOKEN_2022_PROGRAM_ID,
  buildEmergencyExitTransaction,
  fetchSeekerWalletProfile,
  isVerifiedSgtMintAccount,
} from '../lib/solana.mjs';
import {
  deleteRule,
  getAlerts,
  getMonitorStats,
  getRules,
  isDevicePriority,
  loadMonitorStateFromDisk,
  pushAlert,
  resetMonitorStateForTests,
  runMonitorTick,
  setDevicePriority,
  upsertRule,
} from '../lib/monitor.mjs';
import {
  getVerifiedWalletForDevice,
  loadAuthStateFromDisk,
  resetAuthStateForTests,
} from '../lib/auth.mjs';

const app = createApp();

// Deterministic test mints (valid 32-byte Solana Base58 pubkeys)
function makeMint(seed) {
  const bytes = crypto.createHash('sha256').update(`mint:${seed}`).digest();
  return new PublicKey(bytes).toBase58();
}

test('P1-1: Device auth enforces token isolation, blocks anonymous writes, and DELETE does not leak empty devices', async () => {
  resetMonitorStateForTests();
  resetAuthStateForTests();

  const unauthRules = await app.request('/api/v1/guard/rules');
  assert.equal(unauthRules.status, 401);

  const unauthPost = await app.request('/api/v1/guard/rules', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ tokenMint: KNOWN_MINTS.SKR }),
  });
  assert.equal(unauthPost.status, 401);

  const unauthDrill = await app.request('/api/v1/guard/test-drill', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ tokenMint: KNOWN_MINTS.SKR }),
  });
  assert.equal(unauthDrill.status, 401);

  const tampered = await app.request('/api/v1/guard/rules', {
    headers: { 'X-Device-Token': 'pgv1.pgd_0000000000000000.invalid' },
  });
  assert.equal(tampered.status, 401);

  // Register two independent devices
  const regA = await (await app.request('/api/v1/device/register', { method: 'POST' })).json();
  const regB = await (await app.request('/api/v1/device/register', { method: 'POST' })).json();
  assert.ok(regA.deviceToken && regB.deviceToken && regA.deviceId !== regB.deviceId);

  // Deleting on non-existent device must not create an empty device entry
  const delMissing = await app.request(`/api/v1/guard/rules/${KNOWN_MINTS.SKR}`, {
    method: 'DELETE',
    headers: { 'X-Device-Token': regA.deviceToken },
  });
  assert.equal(delMissing.status, 200);
  assert.equal((await delMissing.json()).deleted, false);
  assert.equal(getMonitorStats().activeDevices, 0);

  // Device A creates a rule; Device B must not see or delete it
  const createA = await app.request('/api/v1/guard/rules', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Device-Token': regA.deviceToken,
    },
    body: JSON.stringify({
      tokenMint: KNOWN_MINTS.SKR,
      symbol: 'SKR',
      minLiquidityUsd: 100_000,
      maxDrop5mPct: 6,
      maxWhaleSellUsd: 5_000,
    }),
  });
  assert.equal(createA.status, 201);
  assert.equal(getMonitorStats().activeDevices, 1);

  const listB = await (
    await app.request('/api/v1/guard/rules', { headers: { 'X-Device-Token': regB.deviceToken } })
  ).json();
  assert.equal(listB.rules.length, 0);

  const delByB = await (
    await app.request(`/api/v1/guard/rules/${KNOWN_MINTS.SKR}`, {
      method: 'DELETE',
      headers: { 'X-Device-Token': regB.deviceToken },
    })
  ).json();
  assert.equal(delByB.deleted, false);
  assert.equal(getMonitorStats().activeDevices, 1);

  // Device A deletes its own rule; activeDevices drops back to 0
  const delByA = await (
    await app.request(`/api/v1/guard/rules/${KNOWN_MINTS.SKR}`, {
      method: 'DELETE',
      headers: { 'X-Device-Token': regA.deviceToken },
    })
  ).json();
  assert.equal(delByA.deleted, true);
  assert.equal(getMonitorStats().activeDevices, 0);
});

test('P1-1b: Wallet Ed25519 challenge-response binds ownership to authenticated device', async () => {
  resetAuthStateForTests();
  const reg = await (await app.request('/api/v1/device/register', { method: 'POST' })).json();

  // Generate an Ed25519 keypair and derive its Solana Base58 pubkey
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ed25519');
  const spki = publicKey.export({ format: 'der', type: 'spki' });
  const rawPub32 = spki.subarray(spki.length - 32);
  const solPubkey = new PublicKey(rawPub32).toBase58();

  const chRes = await app.request('/api/v1/wallet/challenge', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Device-Token': reg.deviceToken },
    body: JSON.stringify({ pubkey: solPubkey }),
  });
  assert.equal(chRes.status, 201);
  const ch = await chRes.json();

  const sig = crypto.sign(null, Buffer.from(ch.message, 'utf8'), privateKey).toString('base64');
  const verRes = await app.request('/api/v1/wallet/verify-ownership', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Device-Token': reg.deviceToken },
    body: JSON.stringify({ challengeId: ch.challengeId, signatureBase64: sig }),
  });
  assert.equal(verRes.status, 200);
  const verBody = await verRes.json();
  assert.equal(verBody.verifiedWallet.pubkey, solPubkey);
});

test('P1-2: Solana wallet profile uses getTokenAccountsByOwner, distinguishes RPC failures, rejects spoofed groupMemberPointer, and scans >12 SGT candidates', async () => {
  const wallet = makeMint('wallet-sgt-test');
  const fakeCandidates = Array.from({ length: 14 }, (_, i) => makeMint(`cand-${i}`));
  const realSgtMint = makeMint('real-sgt-15');
  const allCandidates = [...fakeCandidates, realSgtMint];

  const seenMethods = [];
  const mockRpc = async (method, params) => {
    seenMethods.push(method);
    if (method === 'getBalance') {
      return { result: { value: 2_500_000_000 } };
    }
    if (method === 'getTokenAccountsByOwner' && params[1].programId !== TOKEN_2022_PROGRAM_ID) {
      return {
        result: {
          value: [
            {
              account: {
                data: {
                  parsed: {
                    info: {
                      mint: KNOWN_MINTS.USDC,
                      tokenAmount: { uiAmount: 123.45, decimals: 6, amount: '123450000' },
                    },
                  },
                },
              },
            },
          ],
        },
      };
    }
    if (method === 'getTokenAccountsByOwner' && params[1].programId === TOKEN_2022_PROGRAM_ID) {
      return {
        result: {
          value: [
            {
              account: {
                data: {
                  parsed: {
                    info: {
                      mint: KNOWN_MINTS.SKR,
                      tokenAmount: { uiAmount: 500, decimals: 6, amount: '500000000' },
                    },
                  },
                },
              },
            },
            ...allCandidates.map((m) => ({
              account: {
                data: {
                  parsed: {
                    info: {
                      mint: m,
                      tokenAmount: { uiAmount: 1, decimals: 0, amount: '1' },
                    },
                  },
                },
              },
            })),
          ],
        },
      };
    }
    if (method === 'getMultipleAccounts') {
      const batch = params[0];
      return {
        result: {
          value: batch.map((m) => {
            if (m === fakeCandidates[0]) {
              // Spoofed groupMemberPointer alone MUST NOT pass
              return {
                owner: TOKEN_2022_PROGRAM_ID,
                data: {
                  parsed: {
                    type: 'mint',
                    info: {
                      extensions: [
                        { extension: 'groupMemberPointer', state: { memberAddress: SGT_GROUP_ADDRESS } },
                      ],
                    },
                  },
                },
              };
            }
            if (m === realSgtMint) {
              return {
                owner: TOKEN_2022_PROGRAM_ID,
                data: {
                  parsed: {
                    type: 'mint',
                    info: {
                      extensions: [
                        {
                          extension: 'tokenGroupMember',
                          state: { group: SGT_GROUP_ADDRESS, mint: realSgtMint },
                        },
                      ],
                    },
                  },
                },
              };
            }
            return { owner: TOKEN_2022_PROGRAM_ID, data: { parsed: { type: 'mint', info: { extensions: [] } } } };
          }),
        },
      };
    }
    throw new Error(`Unexpected RPC method: ${method}`);
  };

  const profile = await fetchSeekerWalletProfile(wallet, { rpcFn: mockRpc });
  assert.ok(seenMethods.includes('getTokenAccountsByOwner'));
  assert.ok(!seenMethods.includes('getParsedTokenAccountsByOwner'));
  assert.equal(profile.rpcStatus, 'LIVE');
  assert.equal(profile.solBalance, 2.5);
  assert.equal(profile.usdcBalance, 123.45);
  assert.equal(profile.skrBalance, 500);
  assert.equal(profile.isSeekerGenesisHolder, true);
  assert.equal(profile.sgtMint, realSgtMint);
  assert.equal(profile.sgtExplorerUrl, `https://solscan.io/token/${realSgtMint}`);
  assert.deepEqual(profile.holdings.map(({ program, amountUi, uiAmount }) => [program, amountUi, uiAmount]), [
    ['SPL', 123.45, 123.45],
    ['Token-2022', 500, 500],
  ]);
  assert.equal(profile.sgtCandidatesChecked, 15);
  assert.equal(profile.tier, 'SEEKER_GENESIS_PRIORITY');

  // Verify spoofed groupMemberPointer helper returns false
  assert.equal(
    isVerifiedSgtMintAccount(
      {
        owner: TOKEN_2022_PROGRAM_ID,
        data: {
          parsed: {
            type: 'mint',
            info: {
              extensions: [{ extension: 'groupMemberPointer', state: { memberAddress: SGT_GROUP_ADDRESS } }],
            },
          },
        },
      },
      fakeCandidates[0],
    ),
    false,
  );

  // Partial RPC failure must return DEGRADED and null unverified balances (not fake 0 / LIVE)
  const degradedProfile = await fetchSeekerWalletProfile(wallet, {
    rpcFn: async (method) => {
      if (method === 'getBalance') return { result: { value: 1_000_000_000 } };
      throw new Error('RPC rate limit');
    },
  });
  assert.equal(degradedProfile.rpcStatus, 'DEGRADED');
  assert.equal(degradedProfile.solBalance, 1);
  assert.equal(degradedProfile.usdcBalance, null);
  assert.equal(degradedProfile.skrBalance, null);
  assert.equal(degradedProfile.isSeekerGenesisHolder, null);
  assert.equal(degradedProfile.sgtExplorerUrl, null);
  assert.equal(degradedProfile.tier, 'UNVERIFIED');
});

test('P1-3: Monitor rotates across >12 mints and enforces maxWhaleSellUsd on target token sells', async () => {
  resetMonitorStateForTests();
  const deviceId = 'pgd_1111222233334444';
  const mints = Array.from({ length: 16 }, (_, i) => makeMint(`rot-${i}`));

  for (let i = 0; i < mints.length; i += 1) {
    // Device cap is 15 rules per device, so spread across two devices
    const targetDev = i < 10 ? deviceId : 'pgd_5555666677778888';
    upsertRule(targetDev, {
      tokenMint: mints[i],
      symbol: `TK${i}`,
      minLiquidityUsd: 1_000,
      maxDrop5mPct: 20,
      maxWhaleSellUsd: 5_000,
    });
  }

  const whaleMint = mints[14];
  const checkedAll = new Set();

  const mockFetchPools = async (mint) => ({
    data: {
      data: [
        {
          attributes: {
            address: `pool_${mint.slice(0, 8)}`,
            name: mint === whaleMint ? 'SOL / WHALETK' : 'TK / USDC',
            // Put whaleMint on quote side to test quote-side sell detection too!
            base_token_price_usd: mint === whaleMint ? '150' : '1.0',
            quote_token_price_usd: mint === whaleMint ? '0.02' : '1.0',
            reserve_in_usd: '500000',
            price_change_percentage: { m5: '0', h1: '0', h24: '0' },
          },
          relationships: {
            base_token: { data: { id: `solana_${mint === whaleMint ? KNOWN_MINTS.SOL : mint}` } },
            quote_token: { data: { id: `solana_${mint === whaleMint ? whaleMint : KNOWN_MINTS.USDC}` } },
          },
        },
      ],
    },
  });

  const mockFetchTrades = async (poolAddr) => {
    if (poolAddr === `pool_${whaleMint.slice(0, 8)}`) {
      // Prepend 14 small sells before the actual whale sell to verify monitor never misses sells past index 10
      const smallSells = Array.from({ length: 14 }, (_, idx) => ({
        attributes: {
          kind: 'buy',
          volume_in_usd: String(50 + idx * 10),
          tx_hash: `tx_small_sell_${idx}`,
          tx_from_address: 'RetailWallet111',
          block_timestamp: new Date().toISOString(),
        },
      }));
      return {
        data: {
          data: [
            ...smallSells,
            {
              attributes: {
                // Buying base (SOL) in SOL/WHALETK pool means SELLING quote (WHALETK)
                kind: 'buy',
                volume_in_usd: '12500',
                tx_hash: 'tx_whale_sell_001',
                tx_from_address: 'WhaleWallet111',
                block_timestamp: new Date().toISOString(),
              },
            },
          ],
        },
      };
    }
    return { data: { data: [] } };
  };

  const mockQuote = async () => ({
    quote: { outAmount: '1234000', priceImpactPct: '0.0025' },
  });

  const tick1 = await runMonitorTick({
    batchSize: 12,
    fetchPoolsFn: mockFetchPools,
    fetchTradesFn: mockFetchTrades,
    quoteFn: mockQuote,
    cooldownMs: 0,
  });
  for (const m of tick1.checkedMints) checkedAll.add(m);
  assert.equal(tick1.checkedMints.length, 12);

  const tick2 = await runMonitorTick({
    batchSize: 12,
    fetchPoolsFn: mockFetchPools,
    fetchTradesFn: mockFetchTrades,
    quoteFn: mockQuote,
    cooldownMs: 0,
  });
  for (const m of tick2.checkedMints) checkedAll.add(m);
  assert.equal(checkedAll.size, 16, 'All 16 unique mints must be covered across rotating batches');

  const whaleAlerts = getAlerts('pgd_5555666677778888').filter((a) => a.type === 'WHALE_SELL_BREACH');
  assert.equal(whaleAlerts.length, 1);
  assert.equal(whaleAlerts[0].tokenMint, whaleMint);
  assert.equal(whaleAlerts[0].poolAddress, `pool_${whaleMint.slice(0, 8)}`);
  assert.equal(whaleAlerts[0].metrics.whaleSellUsd, 12500);
  assert.equal(whaleAlerts[0].metrics.quoteOutUsdc, 1.234);

  // Next tick with the same tx_hash must not re-fire duplicate whale alert
  const tick3 = await runMonitorTick({
    batchSize: 16,
    fetchPoolsFn: mockFetchPools,
    fetchTradesFn: mockFetchTrades,
    quoteFn: mockQuote,
    cooldownMs: 0,
  });
  assert.equal(tick3.emittedAlerts.length, 0);

  // Deleting non-existent mint on non-existent device returns false cleanly
  assert.equal(deleteRule('pgd_9999999999999999', KNOWN_MINTS.SKR), false);
});

test('P1-3b: Priority-only 10s tick polls verified SGT devices without polling standard 30s devices', async () => {
  resetMonitorStateForTests();
  const sgtDevice = 'pgd_sgt_priority_01';
  const stdDevice = 'pgd_std_normal_02';
  const sgtMint = makeMint('sgt-priority-mint');
  const stdMint = makeMint('std-normal-mint');

  upsertRule(sgtDevice, { tokenMint: sgtMint, symbol: 'SGTK', minLiquidityUsd: 1000, maxDrop5mPct: 10, maxWhaleSellUsd: 5000 });
  upsertRule(stdDevice, { tokenMint: stdMint, symbol: 'STDK', minLiquidityUsd: 1000, maxDrop5mPct: 10, maxWhaleSellUsd: 5000 });
  setDevicePriority(sgtDevice, true);
  assert.equal(isDevicePriority(sgtDevice), true);
  assert.equal(isDevicePriority(stdDevice), false);

  const stats = getMonitorStats();
  assert.equal(stats.priorityDevices, 1);
  assert.equal(stats.priorityIntervalSec, 10);
  assert.equal(stats.standardIntervalSec, 30);

  const mockPools = async (mint) => ({
    data: {
      data: [
        {
          attributes: {
            address: `pool_${mint.slice(0, 8)}`,
            name: 'TK / USDC',
            base_token_price_usd: '1.0',
            quote_token_price_usd: '1.0',
            reserve_in_usd: '250000',
            price_change_percentage: { m5: '0', h1: '0', h24: '0' },
          },
          relationships: {
            base_token: { data: { id: `solana_${mint}` } },
            quote_token: { data: { id: `solana_${KNOWN_MINTS.USDC}` } },
          },
        },
      ],
    },
  });
  const mockTrades = async () => ({ data: { data: [] } });

  const priorityTick = await runMonitorTick({
    priorityOnly: true,
    fetchPoolsFn: mockPools,
    fetchTradesFn: mockTrades,
    cooldownMs: 0,
  });
  assert.deepEqual(priorityTick.checkedMints, [sgtMint]);

  const fullTick = await runMonitorTick({
    priorityOnly: false,
    fetchPoolsFn: mockPools,
    fetchTradesFn: mockTrades,
    quoteFn: null,
    cooldownMs: 0,
  });
  assert.equal(fullTick.checkedMints.length, 2);
  assert.ok(fullTick.checkedMints.includes(sgtMint));
  assert.ok(fullTick.checkedMints.includes(stdMint));
});

test('P1-3c: Real liquidity threshold breach populates poolAddress, floor threshold, live Jupiter quote, and specific alert copy', async () => {
  resetMonitorStateForTests();
  const deviceId = 'pgd_aabbccddeeff0011';
  const mint = makeMint('liq-floor-breach');
  const poolAddr = 'PoolFloorBreach1111111111111111111111111111';

  upsertRule(deviceId, {
    tokenMint: mint,
    symbol: 'SKR',
    minLiquidityUsd: 500_000,
    maxDrop5mPct: 12,
    maxWhaleSellUsd: 25_000,
    emergencyAmountAtomic: '100000000',
  });

  const tick = await runMonitorTick({
    fetchPoolsFn: async () => ({
      data: {
        data: [
          {
            attributes: {
              address: poolAddr,
              name: 'SKR / USDC',
              base_token_price_usd: '0.0077',
              quote_token_price_usd: '1.0',
              reserve_in_usd: '420000',
              price_change_percentage: { m5: '-3.4', h1: '-4.2', h24: '2.1' },
            },
            relationships: {
              base_token: { data: { id: `solana_${mint}` } },
              quote_token: { data: { id: `solana_${KNOWN_MINTS.USDC}` } },
            },
          },
        ],
      },
    }),
    fetchTradesFn: async () => ({ data: { data: [] } }),
    quoteFn: async () => ({
      quote: { outAmount: '771200', priceImpactPct: '0.0042' },
    }),
    cooldownMs: 0,
  });

  assert.equal(tick.emittedAlerts.length, 1);
  const alert = tick.emittedAlerts[0];
  assert.equal(alert.isTestDrill, false);
  assert.equal(alert.type, 'LIQUIDITY_THRESHOLD_BREACH');
  assert.equal(alert.poolAddress, poolAddr);
  assert.ok(alert.title.includes('Depth Below $500,000'), `Unexpected title: ${alert.title}`);
  assert.ok(alert.body.includes('Pool Pool...1111'), `Unexpected body: ${alert.body}`);
  assert.equal(alert.metrics.liveLiquidityUsd, 420000);
  assert.equal(alert.metrics.thresholdLiquidityUsd, 500000);
  assert.equal(alert.metrics.change5mPct, -3.4);
  assert.equal(alert.metrics.quoteOutUsdc, 0.7712);
  assert.equal(alert.metrics.priceImpactPct, 0.42);
});

test('P1-3d: Disk persistence restores rules, priority devices, and verified Ed25519 wallet bindings across restart', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pocketguard-state-'));
  const prevStateFile = process.env.STATE_FILE;
  process.env.STATE_FILE = path.join(tmpDir, 'guard-state.json');

  try {
    resetMonitorStateForTests();
    resetAuthStateForTests();

    const reg = await (await app.request('/api/v1/device/register', { method: 'POST' })).json();
    const { publicKey, privateKey } = crypto.generateKeyPairSync('ed25519');
    const spki = publicKey.export({ format: 'der', type: 'spki' });
    const solPubkey = new PublicKey(spki.subarray(spki.length - 32)).toBase58();

    const ch = await (
      await app.request('/api/v1/wallet/challenge', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'X-Device-Token': reg.deviceToken },
        body: JSON.stringify({ pubkey: solPubkey }),
      })
    ).json();
    const sig = crypto.sign(null, Buffer.from(ch.message, 'utf8'), privateKey).toString('base64');
    const ver = await app.request('/api/v1/wallet/verify-ownership', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Device-Token': reg.deviceToken },
      body: JSON.stringify({ challengeId: ch.challengeId, signatureBase64: sig }),
    });
    assert.equal(ver.status, 200);

    upsertRule(reg.deviceId, {
      tokenMint: KNOWN_MINTS.SKR,
      symbol: 'SKR',
      minLiquidityUsd: 350_000,
      maxDrop5mPct: 8,
      maxWhaleSellUsd: 20_000,
    });
    setDevicePriority(reg.deviceId, true);

    assert.equal(getMonitorStats().persistenceEnabled, true);

    // Simulate process restart by clearing memory and reloading from disk
    resetMonitorStateForTests();
    resetAuthStateForTests();
    assert.equal(getRules(reg.deviceId).length, 0);
    assert.equal(isDevicePriority(reg.deviceId), false);
    assert.equal(getVerifiedWalletForDevice(reg.deviceId), null);

    assert.equal(loadAuthStateFromDisk(), true);
    assert.equal(loadMonitorStateFromDisk(), true);

    const restoredRules = getRules(reg.deviceId);
    assert.equal(restoredRules.length, 1);
    assert.equal(restoredRules[0].tokenMint, KNOWN_MINTS.SKR);
    assert.equal(restoredRules[0].minLiquidityUsd, 350_000);
    assert.equal(isDevicePriority(reg.deviceId), true);
    assert.equal(getVerifiedWalletForDevice(reg.deviceId)?.pubkey, solPubkey);
  } finally {
    if (prevStateFile === undefined) {
      delete process.env.STATE_FILE;
    } else {
      process.env.STATE_FILE = prevStateFile;
    }
    resetMonitorStateForTests();
    resetAuthStateForTests();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('P1-4: Jupiter quote or /swap failure still builds sign-only Memo preview with explicit non-broadcast contract', async () => {
  const quoteContextFn = async (mint) => ({
    inputDecimals: mint === KNOWN_MINTS.SOL ? 9 : 6,
    coingeckoPriceUsd: null,
    proofs: [],
  });
  const fakeMemo = async ({ memoText }) => ({
    serializedBase64: Buffer.from('unsigned-memo-tx').toString('base64'),
    recentBlockhash: '11111111111111111111111111111111',
    lastValidBlockHeight: 999,
    memoText,
  });

  // Case A: Jupiter Quote fails/times out
  const resQuoteFail = await buildEmergencyExitTransaction(
    {
      inputMint: KNOWN_MINTS.SKR,
      outputMint: KNOWN_MINTS.USDC,
      amountAtomic: '100000000',
      userPublicKey: '11111111111111111111111111111111',
      symbol: 'SKR',
      cgPriceUsd: 0.0077,
    },
    {
      quoteFn: async () => {
        throw new Error('Jupiter Quote HTTP 400: No route found');
      },
      memoBuilderFn: fakeMemo,
      quoteContextFn,
    },
  );
  assert.equal(resQuoteFail.txMode, 'SOLANA_MEMO_PREVIEW_ONLY');
  assert.equal(resQuoteFail.canBroadcastSwap, false);
  assert.equal(resQuoteFail.recommendedSignAction, 'SIGN_MEMO_PREVIEW_ONLY');
  assert.equal(resQuoteFail.swapTransactionBase64, null);
  assert.ok(resQuoteFail.memoFallbackTransactionBase64);
  assert.ok(resQuoteFail.simulationWarning && resQuoteFail.simulationWarning.includes('No route found'));
  assert.ok(resQuoteFail.fallbackReason.includes('No route found'));
  assert.equal(resQuoteFail.quoteSummary.inAmountUi, null);
  assert.equal(resQuoteFail.quoteSummary.effectiveExitPriceUsd, null);

  // Case B: Jupiter Quote succeeds, /swap fails
  const resSwapFail = await buildEmergencyExitTransaction(
    {
      inputMint: KNOWN_MINTS.SOL,
      outputMint: KNOWN_MINTS.USDC,
      amountAtomic: '100000000',
      userPublicKey: '11111111111111111111111111111111',
      symbol: 'SOL',
      cgPriceUsd: 60,
    },
    {
      quoteFn: async () => ({
        quote: { inAmount: '100000000', outAmount: '6000000', priceImpactPct: '0.001', routePlan: [] },
        proof: { provider: 'Jupiter', status: 200 },
      }),
      swapFetchFn: async () => {
        throw new Error('Jupiter /swap HTTP 503');
      },
      memoBuilderFn: fakeMemo,
      quoteContextFn,
    },
  );
  assert.equal(resSwapFail.txMode, 'SOLANA_MEMO_PREVIEW_ONLY');
  assert.equal(resSwapFail.canBroadcastSwap, false);
  assert.equal(resSwapFail.swapTransactionBase64, null);
  assert.ok(resSwapFail.memoFallbackTransactionBase64);
  assert.ok(resSwapFail.simulationWarning && resSwapFail.simulationWarning.includes('503'));
  assert.equal(resSwapFail.quoteSummary.inAmountUi, 0.1);
  assert.equal(resSwapFail.quoteSummary.effectiveExitPriceUsd, 60);
  assert.equal(resSwapFail.quoteSummary.coingeckoSpreadPct, null);
});

test('P1-5 & P1-6: Quote-side pricing is exact, missing data never yields SAFE, and homoglyph spoof symbols trigger CRITICAL', () => {
  const targetMint = makeMint('quote-side-token');
  const quoteSidePool = {
    attributes: {
      address: 'PoolQuoteSide111',
      name: 'SOL / TARGET',
      base_token_price_usd: '148.50',
      quote_token_price_usd: '0.00825',
      reserve_in_usd: '450000',
      volume_usd: { h1: '10000', h24: '200000' },
      price_change_percentage: { m5: '-3.0', h1: '-9.0', h24: '5.0' },
      transactions: { h1: { buys: 80, sells: 20 } },
    },
    relationships: {
      base_token: { data: { id: `solana_${KNOWN_MINTS.SOL}` } },
      quote_token: { data: { id: `solana_${targetMint}` } },
      dex: { data: { id: 'raydium' } },
    },
  };

  const resolved = resolveTargetTokenPriceUsd(quoteSidePool, targetMint);
  assert.equal(resolved.tokenSide, 'quote');
  assert.equal(resolved.priceUsd, 0.00825);

  const row = normalizePoolRow(quoteSidePool, { mint: targetMint });
  assert.equal(row.priceUsd, 0.00825);
  assert.equal(row.symbol, 'TARGET');
  assert.equal(row.tokenSide, 'quote');
  assert.equal(row.change1hPct, null);
  // Buying base (80) = selling quote (80) -> 80% sell ratio for targetMint
  assert.equal(row.sellRatio1h, 0.8);

  // Best pool selector prefers base-side pool over quote-side pool
  const baseSidePool = {
    attributes: {
      address: 'PoolBaseSide111',
      name: 'TARGET / USDC',
      base_token_price_usd: '0.0083',
      quote_token_price_usd: '1.0',
      reserve_in_usd: '200000',
    },
    relationships: {
      base_token: { data: { id: `solana_${targetMint}` } },
      quote_token: { data: { id: `solana_${KNOWN_MINTS.USDC}` } },
    },
  };
  const chosen = selectBestPoolForMint({ data: [quoteSidePool, baseSidePool] }, targetMint);
  assert.equal(chosen.attributes.address, 'PoolBaseSide111');

  // Missing trades, holders, and authorities must NOT return SAFE or Balanced trade flow
  const partialAudit = computeTokenRiskAudit({
    mint: targetMint,
    tokenInfo: { data: { attributes: { symbol: 'TARGET', name: 'Target Token' } } },
    pools: { data: [baseSidePool] },
    topHolders: null,
    trades: null,
    rpcMintInfo: null,
  });
  assert.equal(partialAudit.dataStatus, 'DEGRADED');
  assert.notEqual(partialAudit.riskGrade, 'SAFE');
  assert.equal(partialAudit.riskGrade, 'DEGRADED');
  assert.ok(partialAudit.missingDataSources.includes('trades'));
  assert.ok(partialAudit.missingDataSources.includes('holders'));
  assert.ok(partialAudit.missingDataSources.includes('authorities'));
  assert.ok(!partialAudit.findings.some((f) => f.code === 'SELL_PRESSURE_BALANCED'));
  assert.ok(partialAudit.findings.some((f) => f.code === 'TRADES_UNAVAILABLE'));

  // Homoglyph impersonation symbol check (e.g. Armenian/Cyrillic/Cherokee lookalike USDT)
  assert.equal(detectSuspiciousSymbol('ՍЅᎠТ', 'ՍЅᎠТ / ՍЅᎠТ').suspicious, true);
  const spoofAudit = computeTokenRiskAudit({
    mint: makeMint('spoof-usdt'),
    tokenInfo: { data: { attributes: { symbol: 'ՍЅᎠТ', name: 'Fake Tether' } } },
    pools: { data: [baseSidePool] },
    topHolders: null,
    trades: null,
    rpcMintInfo: null,
  });
  assert.equal(spoofAudit.riskGrade, 'CRITICAL');
  assert.ok(spoofAudit.findings.some((f) => f.code === 'HOMOGLYPH_IMPERSONATION'));
});

test('v1.3: Token avatar sanitization filters missing.png placeholders and multi-token backfill resolves missing icons in 1 batch', async () => {
  assert.equal(
    sanitizeTokenImageUrl('https://coin-images.coingecko.com/coins/images/4128/small/solana.png'),
    'https://coin-images.coingecko.com/coins/images/4128/small/solana.png',
  );
  assert.equal(sanitizeTokenImageUrl('https://static.coingecko.com/s/missing_large.png'), null);
  assert.equal(sanitizeTokenImageUrl('https://assets.coingecko.com/coins/images/missing.png'), null);
  assert.equal(sanitizeTokenImageUrl('https://cdn.example.com/tokens/missing?v=1'), null);
  assert.equal(sanitizeTokenImageUrl('   '), null);
  assert.equal(sanitizeTokenImageUrl('data:image/png;base64,abc'), null);

  const mintWithIcon = makeMint('tok-with-icon');
  const mintMissingPlaceholder = makeMint('tok-missing-placeholder');
  const mintNoIncluded = makeMint('tok-no-included');

  const includedMap = extractIncludedTokenMap({
    included: [
      {
        id: `solana_${mintWithIcon}`,
        type: 'token',
        attributes: {
          address: mintWithIcon,
          name: 'Valid Coin',
          symbol: 'VALID',
          image_url: 'https://coin-images.coingecko.com/coins/images/1/small/valid.png',
        },
      },
      {
        id: `solana_${mintMissingPlaceholder}`,
        type: 'token',
        attributes: {
          address: mintMissingPlaceholder,
          name: 'Placeholder Coin',
          symbol: 'PLACE',
          image_url: 'https://assets.coingecko.com/coins/images/missing.png',
        },
      },
    ],
  });

  assert.equal(
    includedMap.get(mintWithIcon)?.imageUrl,
    'https://coin-images.coingecko.com/coins/images/1/small/valid.png',
  );
  assert.equal(includedMap.get(mintMissingPlaceholder)?.imageUrl, null);

  const rows = [
    { tokenMint: mintWithIcon, symbol: 'VALID', name: 'VALID', imageUrl: includedMap.get(mintWithIcon).imageUrl },
    { tokenMint: mintMissingPlaceholder, symbol: 'PLACE', name: 'PLACE', imageUrl: null },
    { tokenMint: mintNoIncluded, symbol: 'TAIL', name: 'TAIL', imageUrl: null },
  ];

  let multiCalls = 0;
  const proofs = [];
  await backfillPoolRowsTokenMeta(rows, {
    proofs,
    fetchMultiFn: (mints) =>
      fetchMultiTokensMeta(mints, {
        fetchFn: async (endpointPath) => {
          multiCalls += 1;
          assert.ok(endpointPath.startsWith('/onchain/networks/solana/tokens/multi/'));
          assert.ok(endpointPath.includes(mintMissingPlaceholder));
          assert.ok(endpointPath.includes(mintNoIncluded));
          return {
            data: {
              data: [
                {
                  id: `solana_${mintMissingPlaceholder}`,
                  type: 'token',
                  attributes: {
                    address: mintMissingPlaceholder,
                    name: 'Placeholder Resolved',
                    symbol: 'PLACE',
                    image_url: 'https://coin-images.coingecko.com/coins/images/2/small/place.png',
                  },
                },
                {
                  id: `solana_${mintNoIncluded}`,
                  type: 'token',
                  attributes: {
                    address: mintNoIncluded,
                    name: 'Long Tail Token',
                    symbol: 'TAIL',
                    image_url: 'https://assets.coingecko.com/coins/images/missing.png',
                  },
                },
              ],
            },
            proof: {
              provider: 'CoinGecko API',
              endpoint: endpointPath,
              status: 200,
              latencyMs: 42,
              cached: false,
              fetchedAt: new Date().toISOString(),
            },
          };
        },
      }),
  });

  assert.equal(multiCalls, 1, 'Missing token avatars must be backfilled in a single batch call');
  assert.equal(proofs.length, 1);
  assert.equal(rows[0].imageUrl, 'https://coin-images.coingecko.com/coins/images/1/small/valid.png');
  assert.equal(rows[1].imageUrl, 'https://coin-images.coingecko.com/coins/images/2/small/place.png');
  assert.equal(rows[1].name, 'Placeholder Resolved');
  assert.equal(rows[2].imageUrl, null);
  assert.equal(rows[2].name, 'Long Tail Token');

  const controller = new AbortController();
  const partial = await fetchMultiTokensMeta(Array.from({ length: 31 }, (_, i) => makeMint(`batch-${i}`)), {
    signal: controller.signal,
    fetchFn: async (endpoint) => {
      const batch = endpoint.split('/').at(-1).split(',');
      if (batch.length === 1) {
        controller.abort();
        throw new Error('Metadata deadline exceeded');
      }
      return {
        data: { data: batch.map((mint) => tokenFixture(mint, { decimals: 8 })) },
        proof: { provider: 'CoinGecko API', endpoint, status: 200, latencyMs: 0, cached: false, fetchedAt: '' },
      };
    },
  });
  assert.equal(partial.metaByMint.size, 30);
  assert.ok([...partial.metaByMint.values()].every(({ decimals }) => decimals === 8));
  assert.equal(partial.proofs.length, 1);
});

function poolFixture(base, quote = KNOWN_MINTS.USDC, address = makeMint(`pool:${base}:${quote}`)) {
  return {
    attributes: {
      address, name: 'TOKEN / USDC', reserve_in_usd: '450000', volume_usd: { h24: '10000' },
      base_token_price_usd: '2.5', quote_token_price_usd: '1',
    },
    relationships: {
      base_token: { data: base ? { id: `solana_${base}` } : null },
      quote_token: { data: quote ? { id: `solana_${quote}` } : null },
    },
  };
}

function tokenFixture(mint, attributes = {}) {
  const symbol = Object.keys(KNOWN_MINTS).find((key) => KNOWN_MINTS[key] === mint) || 'TOKEN';
  return {
    type: 'token',
    attributes: { address: mint, symbol, name: symbol, image_url: 'https://example.test/token.png', ...attributes },
  };
}

function mockUpstreams(t, override = () => null) {
  const env = {
    COINGECKO_API_KEY: 'test-fixture',
    JUPITER_API_BASE: 'https://jupiter.test/swap/v1',
    SOLANA_RPC_URL: 'https://rpc.test',
    STATE_FILE: '',
  };
  const original = Object.fromEntries(Object.keys(env).map((key) => [key, process.env[key]]));
  Object.assign(process.env, env);
  t.after(() => {
    for (const [key, value] of Object.entries(original)) {
      if (value === undefined) delete process.env[key];
      else process.env[key] = value;
    }
  });
  return t.mock.method(globalThis, 'fetch', async (input, init) => {
    const url = new URL(String(input));
    const rpc = url.hostname === 'rpc.test' ? JSON.parse(String(init?.body)) : null;
    const mocked = override(url, rpc);
    if (mocked) return mocked;
    const endpoint = url.pathname.replace('/api/v3', '');
    const multi = endpoint.match(/\/tokens\/multi\/([^/]+)$/);
    if (multi) return Response.json({ data: multi[1].split(',').map((mint) => tokenFixture(mint)) });
    const token = endpoint.match(/\/tokens\/([^/]+)\/(info|pools|top_holders)$/);
    if (token) {
      const [, mint, type] = token;
      if (type === 'pools') return Response.json({ data: [poolFixture(mint)] });
      if (type === 'info') return Response.json({ data: tokenFixture(mint) });
      return Response.json({ data: { attributes: { holders: [{ rank: 1, address: mint, percentage: 1 }] } } });
    }
    if (endpoint.includes('/ohlcv/')) {
      return Response.json({ data: { attributes: { ohlcv_list: [[2, 1, 3, 1, 2, 100], [1, 1, 2, 1, 1, 100]] } } });
    }
    if (endpoint.endsWith('/trades')) return Response.json({ data: [] });
    if (endpoint.endsWith('/swap/v1/quote')) {
      return Response.json({ inAmount: url.searchParams.get('amount'), outAmount: '6000000', priceImpactPct: '0.001' });
    }
    if (endpoint.endsWith('/swap/v1/swap')) return Response.json({ swapTransaction: 'dGVzdC10eA==' });
    if (endpoint.endsWith('/pools/megafilter') || endpoint.endsWith('/search/pools')) {
      const mints = [KNOWN_MINTS.SOL, KNOWN_MINTS.JUP, KNOWN_MINTS.BONK];
      return Response.json({ data: mints.map((mint) => poolFixture(mint)), included: mints.map((mint) => tokenFixture(mint)) });
    }
    if (rpc?.method === 'getAccountInfo') return Response.json({ result: { value: { data: { parsed: { info: { decimals: 6 } } } } } });
    if (rpc?.method === 'getLatestBlockhash') return Response.json({ result: { value: { blockhash: '11111111111111111111111111111111' } } });
    throw new Error(`Unexpected fixture request: ${endpoint} ${rpc?.method || ''}`);
  });
}

test('Pool lookup requests token relationships and resolves SKR, quote tokens, and missing sides', async () => {
  const address = makeMint('pool-lookup-unit');
  const { SKR, SOL, USDC, USDT, JUP, BONK } = KNOWN_MINTS;
  const data = { data: poolFixture(USDC, JUP, address) };
  await fetchPoolByAddress(address, {
    fetchFn: async (endpoint, options) => {
      assert.equal(endpoint, `/onchain/networks/solana/pools/${address}?include=base_token,quote_token`);
      assert.deepEqual(options, { ttlMs: 25000 });
      return { data, proof: { provider: 'CoinGecko API', endpoint, status: 200, latencyMs: 0, cached: false, fetchedAt: '' } };
    },
  });
  assert.equal(resolveMintFromPoolPayload(data), JUP);
  for (const [base, quote, expected] of [
    [SKR, BONK, SKR], [BONK, SKR, SKR], [SOL, JUP, JUP], [USDC, USDT, USDC],
    [JUP, BONK, JUP], [null, BONK, BONK], [SOL, null, SOL], [null, null, ''],
  ]) {
    assert.equal(resolveMintFromPoolPayload({ data: poolFixture(base, quote) }), expected);
  }
});

test('Recent trades includes the 8 newest buys and sells with target-side prices', () => {
  const trades = { data: Array.from({ length: 10 }, (_, i) => ({
    attributes: {
      kind: i % 2 ? 'buy' : 'sell',
      tx_hash: `tx-${i}`,
      tx_from_address: KNOWN_MINTS.SOL,
      volume_in_usd: `${3000 + i}.125`,
      price_from_in_usd: i % 2 ? '1' : '3',
      price_to_in_usd: i % 2 ? '4' : '2',
      block_timestamp: `2026-01-01T00:00:0${i}Z`,
    },
  })) };
  const base = analyzePoolTradesForMint(trades);
  assert.deepEqual(base.recentTrades.map((trade) => trade.txHash), ['tx-9', 'tx-8', 'tx-7', 'tx-6', 'tx-5', 'tx-4', 'tx-3', 'tx-2']);
  assert.deepEqual(base.recentTrades[0], {
    side: 'BUY', txHash: 'tx-9', fromAddress: KNOWN_MINTS.SOL, volumeUsd: 3009.13,
    priceUsd: 4, timestamp: '2026-01-01T00:00:09Z',
  });
  assert.equal(base.recentTrades[1].priceUsd, 3);
  const quote = analyzePoolTradesForMint(trades, { tokenSide: 'quote' });
  assert.deepEqual(quote.recentTrades.slice(0, 2).map(({ side, priceUsd }) => [side, priceUsd]), [['SELL', 1], ['BUY', 2]]);
  assert.equal(quote.whaleSells[0].priceUsd, 4);
  assert.equal(quote.recentSells, 5);
  assert.deepEqual(analyzePoolTradesForMint(null).recentTrades, []);
});

test('Pool risk scores reflect liquidity tiers, age, turnover, and existing flow penalties', () => {
  const score = (liquidityUsd, options = {}) => computeQuickPoolRiskScore({ liquidityUsd, ...options });
  assert.deepEqual([13e6, 3e6, 500e3, 450e3, 75e3, 40e3, 10e3, 9_999, 0].map((n) => score(n).score),
    [96, 92, 88, 84, 76, 64, 50, 36, 36]);
  assert.equal(score(9_999).summary, 'Thin liquidity (<$10K)');
  assert.equal(score(40_000).summary, 'Long-tail pool depth');
  assert.equal(score(75_000).summary, 'Moderate pool depth');
  assert.equal(score(75_000, { ageHours: 0 }).summary, 'Brand-new pool (<24h)');
  assert.deepEqual([4320, 720, 168, 24, 23].map((ageHours) => score(3e6, { ageHours }).score), [94, 93, 92, 84, 74]);
  assert.deepEqual([0, 2000, 1_500_000, 1_500_001].map((volume24hUsd) => score(100_000, { volume24hUsd }).score), [72, 76, 76, 70]);
  assert.equal(score(3e6, { symbol: 'ՍЅᎠТ' }).score, 42);
  assert.equal(score(3e6, { change1hPct: -15, sellRatio1h: 0.7 }).score, 52);
  assert.equal(score(9_999, { change1hPct: -15, sellRatio1h: 0.7, ageHours: 0 }).score, 5);
  assert.equal(normalizePoolRow(poolFixture(KNOWN_MINTS.BONK)).riskScore, 84);
  const inactive = poolFixture(KNOWN_MINTS.BONK);
  inactive.attributes.volume_usd.h24 = '0';
  assert.equal(normalizePoolRow(inactive).riskScore, 80);
});

const runLiveTests = process.env.POCKETGUARD_LIVE_TESTS === '1';
test(`${runLiveTests ? 'Live' : 'Fixture'} integration: health, featured, search, audit, OHLCV, widget, guard, and swap`, async (t) => {
  if (!runLiveTests) mockUpstreams(t);
  const fav = await app.request('/favicon.ico');
  assert.equal(fav.status, 200);

  const healthRes = await app.request('/api/health');
  assert.equal(healthRes.status, 200);
  const health = await healthRes.json();
  assert.equal(health.ok, true);
  assert.equal(health.version, '1.4.0');
  assert.equal(health.attribution, 'Data by CoinGecko API');
  assert.equal(health.coingecko.configured, true);
  assert.ok(!JSON.stringify(health).includes('CG-'), 'API key must never appear in health response');
  const spec = await (await app.request('/api/v1/openapi.json')).json();
  assert.equal(spec.info.version, health.version);
  for (const field of ['resolvedFromPool', 'recentTrades', 'amountUi', 'portfolioTotalUsd', 'isGuarded', 'latestAlert', 'coingeckoSpreadPct']) {
    assert.ok(JSON.stringify(spec.paths).includes(field));
  }

  const wlRes = await app.request('/api/v1/watchlist/featured');
  assert.equal(wlRes.status, 200);
  const wl = await wlRes.json();
  assert.ok(Array.isArray(wl.items) && wl.items.length >= 4);
  assert.equal(wl.items[0].tokenMint, KNOWN_MINTS.SKR);
  assert.ok(
    typeof wl.items[0].imageUrl === 'string' && wl.items[0].imageUrl.startsWith('https://'),
    `SKR must have a real https imageUrl, got: ${wl.items[0].imageUrl}`,
  );
  let featuredWithIcon = 0;
  for (const item of wl.items) {
    assert.ok(item.liquidityUsd > 0, `Featured item ${item.symbol} must have positive liquidity`);
    assert.equal(detectSuspiciousSymbol(item.symbol, item.pairLabel).suspicious, false);
    if (item.imageUrl !== null) {
      assert.ok(item.imageUrl.startsWith('https://'), `Invalid imageUrl for ${item.symbol}: ${item.imageUrl}`);
      assert.ok(!item.imageUrl.toLowerCase().includes('missing.png'), `Placeholder leaked for ${item.symbol}`);
      featuredWithIcon += 1;
    }
  }
  assert.ok(
    featuredWithIcon >= Math.max(3, Math.floor(wl.items.length * 0.7)),
    `Expected most featured pools to have real avatars, got ${featuredWithIcon}/${wl.items.length}`,
  );

  const searchRes = await app.request('/api/v1/search?q=SOL');
  assert.equal(searchRes.status, 200);
  const searchBody = await searchRes.json();
  assert.ok(Array.isArray(searchBody.items) && searchBody.items.length >= 1);
  let searchWithIcon = 0;
  for (const item of searchBody.items) {
    if (item.imageUrl !== null) {
      assert.ok(item.imageUrl.startsWith('https://'));
      assert.ok(!item.imageUrl.toLowerCase().includes('missing.png'));
      searchWithIcon += 1;
    }
  }
  assert.ok(searchWithIcon >= 1, 'Search results for SOL must include real token imageUrl');

  const auditRes = await app.request(`/api/v1/token/${KNOWN_MINTS.SKR}/audit`);
  assert.equal(auditRes.status, 200);
  const auditBody = await auditRes.json();
  assert.equal(auditBody.audit.symbol, 'SKR');
  assert.ok(auditBody.audit.priceUsd > 0);
  assert.ok(auditBody.audit.liquidityUsd > 0);
  assert.ok(auditBody.audit.holders.topHolders.length > 0);
  assert.ok(auditBody.audit.authorities && typeof auditBody.audit.authorities.isFreezeRevoked === 'boolean');
  assert.equal(auditBody.audit.resolvedFromPool, null);
  assert.ok(Array.isArray(auditBody.audit.flow.recentTrades));

  const ohlcvRes = await app.request(`/api/v1/token/${KNOWN_MINTS.SKR}/ohlcv?timeframe=minute&aggregate=5&limit=12`);
  assert.equal(ohlcvRes.status, 200);
  const ohlcvBody = await ohlcvRes.json();
  assert.ok(Array.isArray(ohlcvBody.candles) && ohlcvBody.candles.length > 0);
  assert.ok(['base', 'quote'].includes(ohlcvBody.tokenSide));
  assert.equal(ohlcvBody.resolvedFromPool, null);
  assert.equal(ohlcvBody.tokenMint, KNOWN_MINTS.SKR);
  assert.ok(
    ohlcvBody.meta.proofs.some((p) => p.endpoint.includes(`token=${ohlcvBody.tokenSide}`)),
    'OHLCV request must explicitly pass token=base|quote matching target side',
  );

  const widgetRes = await app.request('/api/v1/widget/summary');
  assert.equal(widgetRes.status, 200);
  const widget = await widgetRes.json();
  assert.equal(widget.deviceBound, false);
  assert.equal(widget.activeAlertCount, 0);
  assert.equal(widget.tokens.length, 4);
  for (const tok of widget.tokens) {
    assert.ok(
      typeof tok.imageUrl === 'string' && tok.imageUrl.startsWith('https://') && !tok.imageUrl.includes('missing.png'),
      `Widget token ${tok.symbol} must include a real imageUrl, got: ${tok.imageUrl}`,
    );
  }
  assert.equal(widget.attribution, 'Data by CoinGecko API');

  // Authenticated drill + widget bound check
  const reg = await (await app.request('/api/v1/device/register', { method: 'POST' })).json();
  const drillRes = await app.request('/api/v1/guard/test-drill', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Device-Token': reg.deviceToken },
    body: JSON.stringify({ tokenMint: KNOWN_MINTS.SKR, symbol: 'SKR', amountAtomic: '100000000' }),
  });
  assert.equal(drillRes.status, 201);
  const drillBody = await drillRes.json();
  assert.equal(drillBody.alert.isTestDrill, true);
  assert.ok(
    typeof drillBody.alert.imageUrl === 'string' && drillBody.alert.imageUrl.startsWith('https://'),
    `Drill alert should include cached SKR imageUrl, got: ${drillBody.alert.imageUrl}`,
  );

  const boundWidget = await (
    await app.request('/api/v1/widget/summary', { headers: { 'X-Device-Token': reg.deviceToken } })
  ).json();
  assert.equal(boundWidget.deviceBound, true);
  assert.equal(boundWidget.activeAlertCount, 1);
  assert.equal(boundWidget.shieldStatus, 'ALERT_ACTIVE');

  // Live swap builder
  const txRes = await app.request('/api/v1/swap/emergency-exit/tx', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      inputMint: KNOWN_MINTS.SOL,
      outputMint: KNOWN_MINTS.USDC,
      amountAtomic: '100000000',
      slippageBps: 150,
      userPublicKey: '11111111111111111111111111111111',
      symbol: 'SOL',
    }),
  });
  assert.equal(txRes.status, 200);
  const txBody = await txRes.json();
  assert.ok(txBody.swapTransactionBase64 || txBody.memoFallbackTransactionBase64);
  assert.ok(['JUPITER_VERSIONED_SWAP', 'SOLANA_MEMO_PREVIEW_ONLY'].includes(txBody.txMode));
  assert.equal(txBody.quoteSummary.inputDecimals, 9);
  assert.equal(txBody.quoteSummary.inAmountUi, txBody.quoteSummary.quoteError ? null : 0.1);
});

test('HTTP audit and OHLCV reverse-resolve a pool, fetch the target mint and attach lookup proofs', async (t) => {
  const target = makeMint('reverse-target');
  const input = makeMint('reverse-input');
  const bestPool = makeMint('reverse-best-pool');
  const unknown = makeMint('reverse-unknown');
  const directMint = makeMint('direct-no-pool');
  const lookup = `/onchain/networks/solana/pools/${input}?include=base_token,quote_token`;
  const fetch = mockUpstreams(t, (url, rpc) => {
    if (url.pathname.endsWith(`/tokens/${input}/info`) || url.pathname.endsWith(`/tokens/${unknown}/info`)) {
      return new Response(null, { status: 404 });
    }
    if (url.pathname.endsWith(`/tokens/${input}/pools`) || url.pathname.endsWith(`/tokens/${directMint}/pools`)) {
      return Response.json({ data: [] });
    }
    if (url.pathname.endsWith(`/tokens/${unknown}/pools`) || url.pathname.endsWith(`/pools/${unknown}`)) {
      return new Response(null, { status: 404 });
    }
    if (url.pathname.endsWith(`/pools/${input}`)) {
      return Response.json({ data: poolFixture(KNOWN_MINTS.SOL, target, input) });
    }
    if (url.pathname.endsWith(`/tokens/${target}/pools`)) {
      return Response.json({ data: [poolFixture(KNOWN_MINTS.SOL, target, bestPool)] });
    }
    if (url.pathname.endsWith(`/pools/${bestPool}/trades`)) {
      return Response.json({ data: [{ attributes: {
        kind: 'buy', volume_in_usd: '5000', price_from_in_usd: '0.1', price_to_in_usd: '100',
        tx_hash: 'quote-side-sell', block_timestamp: '2026-01-01T00:00:00Z',
      } }] });
    }
    if (rpc?.method === 'getAccountInfo' && rpc.params[0] === target) {
      return Response.json({ result: { value: { data: { parsed: { info: { decimals: 8 } } } } } });
    }
  });

  const auditRes = await app.request(`/api/v1/token/${input}/audit`);
  assert.equal(auditRes.status, 200);
  const { audit, meta } = await auditRes.json();
  assert.equal(audit.mint, target);
  assert.equal(audit.decimals, 8);
  assert.equal(audit.resolvedFromPool, input);
  assert.equal(audit.primaryPool.poolAddress, bestPool);
  assert.equal(audit.flow.recentTrades[0].side, 'SELL');
  assert.equal(audit.flow.recentTrades[0].priceUsd, 0.1);
  assert.equal(audit.flow.whaleSells[0].txHash, 'quote-side-sell');
  assert.ok(meta.proofs.some(({ endpoint }) => endpoint === lookup));
  assert.ok(meta.proofs.some(({ endpoint }) => endpoint.includes(`/tokens/${target}/top_holders`)));

  const ohlcvRes = await app.request(`/api/v1/token/${input}/ohlcv`);
  assert.equal(ohlcvRes.status, 200);
  const ohlcv = await ohlcvRes.json();
  assert.equal(ohlcv.mint, input);
  assert.equal(ohlcv.tokenMint, target);
  assert.equal(ohlcv.resolvedFromPool, input);
  assert.equal(ohlcv.poolAddress, bestPool);
  assert.equal(ohlcv.tokenSide, 'quote');
  assert.deepEqual(ohlcv.candles.map(({ timestamp }) => timestamp), [1, 2]);
  assert.ok(ohlcv.meta.proofs.some(({ endpoint }) => endpoint === lookup));
  assert.ok(ohlcv.meta.proofs.some(({ endpoint }) => endpoint.endsWith('&currency=usd&token=quote')));

  const directRes = await app.request(`/api/v1/token/${directMint}/audit`);
  assert.equal(directRes.status, 200);
  assert.equal((await directRes.json()).audit.resolvedFromPool, null);
  assert.ok(!fetch.mock.calls.some(({ arguments: [url] }) => String(url).includes(`/pools/${directMint}?`)));
  assert.equal((await app.request(`/api/v1/token/${unknown}/audit`)).status, 404);
  assert.equal((await app.request(`/api/v1/token/${unknown}/ohlcv`)).status, 502);
  assert.equal((await app.request('/api/v1/token/invalid/audit')).status, 400);
});

test('HTTP wallet profile enriches and sorts before capping, and survives a CoinGecko failure', async (t) => {
  const wallet = makeMint('enriched-wallet');
  const degradedWallet = makeMint('wallet-offline-market');
  const valuable = makeMint('wallet-most-value');
  const pricedTail = makeMint('wallet-priced-tail');
  const offlineMint = makeMint('wallet-unavailable-asset');
  const unpriced = Array.from({ length: 15 }, (_, i) => makeMint(`wallet-unpriced-${i}`));
  const { SKR, SOL } = KNOWN_MINTS;
  const account = (mint, uiAmount) => ({
    account: { data: { parsed: { info: { mint, tokenAmount: {
      uiAmount, amount: String(uiAmount * 1e6), decimals: 6,
    } } } } },
  });
  const fetch = mockUpstreams(t, (url, rpc) => {
    if (url.pathname.endsWith(`/multi/${offlineMint}`)) {
      return new Response(null, { status: 503 });
    }
    if (url.pathname.includes('/tokens/multi/')) {
      const data = [
        tokenFixture(SKR, { price_usd: '0.5', total_reserve_in_usd: '13000000', volume_usd: { h24: '500000' } }),
        tokenFixture(SOL, { price_usd: '50' }),
        tokenFixture(valuable, {
          symbol: 'VALUE', name: 'Valuable Token', decimals: 6, price_usd: '50',
          total_reserve_in_usd: '40000', volume_usd: { h24: '800000' },
        }),
        tokenFixture(pricedTail, { price_usd: '20', total_reserve_in_usd: '0' }),
      ];
      return Response.json({ data });
    }
    if (rpc?.method === 'getBalance') {
      return Response.json({ result: { value: rpc.params[0] === wallet ? 2_500_000_000 : 0 } });
    }
    if (rpc?.method === 'getTokenAccountsByOwner') {
      const token2022 = rpc.params[1].programId === TOKEN_2022_PROGRAM_ID;
      const value = rpc.params[0] === wallet
        ? token2022 ? [account(SKR, 10)] : [
          ...unpriced.map((mint, i) => account(mint, 100 + i)), account(pricedTail, 1), account(valuable, 2),
        ]
        : token2022 ? [] : [account(offlineMint, 12)];
      return Response.json({ result: { value } });
    }
  });

  const res = await app.request(`/api/v1/wallet/${wallet}/seeker-profile`);
  assert.equal(res.status, 200);
  const { profile, meta } = await res.json();
  assert.equal(profile.solValueUsd, 125);
  assert.equal(profile.portfolioTotalUsd, 250);
  assert.equal(profile.holdings.length, 15);
  assert.deepEqual(profile.holdings.slice(0, 4).map(({ mint }) => mint), [SKR, valuable, pricedTail, unpriced[14]]);
  assert.equal(profile.holdings[0].isSeekerNative, true);
  assert.equal(profile.holdings[0].riskScore, 96);
  assert.deepEqual(profile.holdings[1], {
    mint: valuable, symbol: 'VALUE', name: 'Valuable Token', imageUrl: 'https://example.test/token.png',
    amountUi: 2, uiAmount: 2, amountAtomic: '2000000', decimals: 6, priceUsd: 50, valueUsd: 100,
    liquidityUsd: 40000, volume24hUsd: 800000, riskScore: 58, riskGrade: 'WATCH',
    program: 'SPL', isSeekerNative: false,
  });
  assert.equal(profile.holdings[2].riskGrade, 'UNKNOWN');
  assert.equal(profile.holdings[3].valueUsd, null);
  assert.ok(meta.proofs.some(({ endpoint }) => endpoint.includes('/tokens/multi/')));
  assert.ok(fetch.mock.calls.some(({ arguments: [url] }) => String(url).includes('/tokens/multi/') && String(url).includes(SOL)));

  const degraded = await app.request(`/api/v1/wallet/${degradedWallet}/seeker-profile`);
  assert.equal(degraded.status, 200);
  const unpricedProfile = (await degraded.json()).profile;
  assert.equal(unpricedProfile.solValueUsd, null);
  assert.equal(unpricedProfile.portfolioTotalUsd, null);
  assert.equal(unpricedProfile.holdings[0].riskScore, null);
  assert.equal(unpricedProfile.holdings[0].riskGrade, 'UNKNOWN');
  assert.equal(unpricedProfile.holdings[0].amountUi, 12);
  assert.equal(unpricedProfile.holdings[0].uiAmount, 12);
});

test('HTTP widget honors enabled rules and explicit mints, and isolates recent alerts by device', async (t) => {
  mockUpstreams(t);
  const { SKR, SOL, JUP, BONK } = KNOWN_MINTS;
  const guarded = makeMint('custom-widget-rule');
  const disabled = makeMint('disabled-widget-rule');
  const [a, b] = await Promise.all([1, 2].map(async () =>
    (await app.request('/api/v1/device/register', { method: 'POST' })).json(),
  ));
  upsertRule(a.deviceId, { tokenMint: guarded });
  upsertRule(a.deviceId, { tokenMint: SKR });
  upsertRule(a.deviceId, { tokenMint: disabled, enabled: false });

  const now = Date.now();
  const alert = {
    symbol: 'TOKEN', tokenMint: guarded, title: 'Recent drill', severity: 'CRITICAL', isTestDrill: true,
    action: { amountAtomic: '42', slippageBps: 175 },
  };
  const fresh = pushAlert(a.deviceId, { ...alert, createdAt: new Date(now - 1000).toISOString() });
  pushAlert(a.deviceId, { ...alert, title: 'Earlier alert', createdAt: new Date(now - 2000).toISOString() });
  pushAlert(b.deviceId, { ...alert, title: 'Expired alert', createdAt: new Date(now - 90_000_000).toISOString() });

  const summary = '/api/v1/widget/summary';
  const headers = { 'X-Device-Token': a.deviceToken };
  const res = await app.request(summary, { headers });
  assert.equal(res.status, 200);
  assert.equal(res.headers.get('cache-control'), 'private, no-store');
  const widget = await res.json();
  assert.deepEqual(widget.tokens.map(({ mint, isGuarded }) => [mint, isGuarded]), [
    [SKR, true], [guarded, true], [SOL, false], [JUP, false],
  ]);
  assert.deepEqual(widget.latestAlert, {
    alertId: fresh.alertId, symbol: 'TOKEN', tokenMint: guarded, amountAtomic: '42', slippageBps: 175,
    title: 'Recent drill', severity: 'CRITICAL', isTestDrill: true, triggeredAt: fresh.createdAt,
  });
  const explicit = await (await app.request(`${summary}?mints=${BONK},${disabled},${guarded}`, { headers })).json();
  assert.deepEqual(explicit.tokens.map(({ mint, isGuarded }) => [mint, isGuarded]), [[BONK, false], [disabled, false], [guarded, true]]);
  const explicitEmpty = await (await app.request(`${summary}?mints=`, { headers })).json();
  assert.deepEqual(explicitEmpty.tokens.map(({ mint }) => mint), [SKR, SOL, JUP, BONK]);
  const publicWidget = await (await app.request(summary)).json();
  assert.deepEqual(publicWidget.tokens.map(({ mint }) => mint), [SKR, SOL, JUP, BONK]);
  assert.ok(publicWidget.tokens.every(({ isGuarded }) => !isGuarded));
  assert.equal(publicWidget.latestAlert, null);
  const otherWidget = await (await app.request(summary, { headers: { 'X-Device-Token': b.deviceToken } })).json();
  assert.equal(otherWidget.latestAlert, null);
  assert.equal(otherWidget.latestAlertTitle, 'Expired alert');
  assert.equal((await app.request(summary, { headers: { 'X-Device-Token': 'invalid' } })).status, 401);
});

test('HTTP emergency quote and tx share USD spread metrics while preserving legacy response fields', async (t) => {
  const mint = makeMint('exit-input-8-decimals');
  const unavailable = makeMint('exit-no-market-or-rpc');
  const fetch = mockUpstreams(t, (url, rpc) => {
    if (url.pathname.endsWith(`/multi/${mint}`)) {
      return Response.json({ data: [tokenFixture(mint, { price_usd: '5', decimals: 8 })] });
    }
    if (url.pathname.endsWith(`/multi/${unavailable}`)) return new Response(null, { status: 503 });
    if (rpc?.method === 'getAccountInfo') {
      if (rpc.params[0] === unavailable) return new Response(null, { status: 503 });
      return Response.json({ result: { value: { data: { parsed: { info: { decimals: 8 } } } } } });
    }
  });
  const post = (endpoint, fields = {}) => app.request(`/api/v1/swap/emergency-exit/${endpoint}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ inputMint: mint, amountAtomic: '123456789', userPublicKey: makeMint('exit-payer'), ...fields }),
  });
  const quoteRes = await post('quote');
  assert.equal(quoteRes.status, 200);
  const body = await quoteRes.json();
  assert.deepEqual(body.quote, body.quoteSummary);
  const { quote } = body;
  assert.equal(quote.inAmountAtomic, '123456789');
  assert.equal(quote.outAmountUsdc, 6);
  assert.equal(quote.coingeckoReferencePriceUsd, 2.5);
  assert.equal(quote.coingeckoPoolLiquidityUsd, 450000);
  assert.equal(quote.inputDecimals, 8);
  assert.equal(quote.inAmountUi, 1.234568);
  assert.equal(quote.effectiveExitPriceUsd, 4.85999961);
  assert.equal(quote.coingeckoPriceUsd, 5);
  assert.equal(quote.coingeckoSpreadPct, -2.8);

  const txRes = await post('tx');
  assert.equal(txRes.status, 200);
  const tx = await txRes.json();
  assert.equal(tx.txMode, 'JUPITER_VERSIONED_SWAP');
  assert.equal(tx.canBroadcastSwap, true);
  assert.ok(tx.memoFallbackTransactionBase64);
  for (const field of ['inputDecimals', 'inAmountUi', 'effectiveExitPriceUsd', 'coingeckoPriceUsd', 'coingeckoSpreadPct']) {
    assert.equal(tx.quoteSummary[field], quote[field]);
  }

  const nonUsdc = (await (await post('quote', { outputMint: KNOWN_MINTS.USDT })).json()).quote;
  assert.equal(nonUsdc.outAmountUsdc, null);
  assert.equal(nonUsdc.effectiveExitPriceUsd, null);
  assert.equal(nonUsdc.coingeckoSpreadPct, null);

  const degraded = await post('quote', { inputMint: unavailable, amountAtomic: '1000000' });
  assert.equal(degraded.status, 200);
  const { quote: fallback } = await degraded.json();
  assert.equal(fallback.inputDecimals, 6);
  assert.equal(fallback.inAmountUi, 1);
  assert.equal(fallback.effectiveExitPriceUsd, 6);
  assert.equal(fallback.coingeckoPriceUsd, null);
  assert.equal(fallback.coingeckoSpreadPct, null);

  const known = (await (await post('quote', { inputMint: KNOWN_MINTS.BONK, amountAtomic: '100000' })).json()).quote;
  assert.equal(known.inputDecimals, 5);
  assert.equal(known.inAmountUi, 1);
  assert.ok(!fetch.mock.calls.some(({ arguments: [, init] }) => String(init?.body).includes(KNOWN_MINTS.BONK)));
});
