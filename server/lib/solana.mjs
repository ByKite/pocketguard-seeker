// Solana Mainnet RPC (Mint/Freeze authority, SGT Token-2022 verification, SKR holdings)
// and Jupiter Swap Quote + Unsigned Emergency Exit Transaction builder.

import {
  PublicKey,
  Transaction,
  TransactionInstruction,
} from '@solana/web3.js';
import { KNOWN_MINTS, fetchMultiTokensMeta, toNum } from './coingecko.mjs';

export const SGT_GROUP_ADDRESS = 'GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te';
export const TOKEN_PROGRAM_ID = 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA';
export const TOKEN_2022_PROGRAM_ID = 'TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb';
export const MEMO_PROGRAM_ID = 'MemoSq4gqABAXKb96qnH8TysNcWxMyWCqXgDLGmfcHr';

const SGT_BATCH_SIZE = 50;
const rpcCache = new Map();
const KNOWN_INPUT_DECIMALS = new Map([
  [KNOWN_MINTS.SKR, 6],
  [KNOWN_MINTS.SOL, 9],
  [KNOWN_MINTS.USDC, 6],
  [KNOWN_MINTS.USDT, 6],
  [KNOWN_MINTS.JUP, 6],
  [KNOWN_MINTS.BONK, 5],
]);

function getRpcUrl() {
  return (process.env.SOLANA_RPC_URL || 'https://api.mainnet-beta.solana.com').trim();
}

function getJupiterBase() {
  return (process.env.JUPITER_API_BASE || 'https://lite-api.jup.ag/swap/v1').trim().replace(/\/$/, '');
}

export function isValidSolanaAddress(value) {
  if (typeof value !== 'string' || value.length < 32 || value.length > 44) return false;
  try {
    const pk = new PublicKey(value);
    return pk.toBase58() === value;
  } catch {
    return false;
  }
}

export async function solanaRpc(method, params, { cacheKey = null, ttlMs = 20000 } = {}) {
  const now = Date.now();
  if (cacheKey) {
    const hit = rpcCache.get(cacheKey);
    if (hit && hit.expiresAt > now) {
      return { result: hit.value, latencyMs: 0, cached: true };
    }
  }

  const started = Date.now();
  const res = await fetch(getRpcUrl(), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
    signal: AbortSignal.timeout(12000),
  });
  const latencyMs = Date.now() - started;

  if (!res.ok) {
    throw new Error(`Solana RPC HTTP ${res.status} on ${method}`);
  }
  const payload = await res.json();
  if (payload.error) {
    throw new Error(`Solana RPC error on ${method}: ${payload.error.message || JSON.stringify(payload.error)}`);
  }

  if (cacheKey) {
    if (rpcCache.size > 200) {
      const oldest = rpcCache.keys().next().value;
      if (oldest) rpcCache.delete(oldest);
    }
    rpcCache.set(cacheKey, { value: payload.result, expiresAt: now + ttlMs });
  }

  return { result: payload.result, latencyMs, cached: false };
}

export function isVerifiedSgtMintAccount(account, expectedMint) {
  if (!account || account.owner !== TOKEN_2022_PROGRAM_ID) return false;
  const parsed = account?.data?.parsed;
  if (parsed?.type !== 'mint') return false;
  const exts = parsed?.info?.extensions;
  if (!Array.isArray(exts)) return false;

  // Accept strictly the verified Token-2022 tokenGroupMember extension bound to the official SGT group.
  // Never treat unverified groupMemberPointer alone as membership proof.
  return exts.some(
    (e) =>
      e?.extension === 'tokenGroupMember' &&
      e?.state?.group === SGT_GROUP_ADDRESS &&
      (!e?.state?.mint || e.state.mint === expectedMint),
  );
}

export async function fetchMintAuthorityInfo(mint, { rpcFn = solanaRpc } = {}) {
  if (!isValidSolanaAddress(mint)) return null;
  if (mint === KNOWN_MINTS.SOL) {
    return {
      mintAuthority: null,
      freezeAuthority: null,
      decimals: 9,
      supply: null,
      tokenProgram: 'Native SOL',
      isMintRevoked: true,
      isFreezeRevoked: true,
    };
  }
  try {
    const { result, latencyMs, cached } = await rpcFn(
      'getAccountInfo',
      [mint, { encoding: 'jsonParsed' }],
      { cacheKey: `mint:${mint}`, ttlMs: 60000 },
    );
    const value = result?.value;
    const info = value?.data?.parsed?.info;
    if (!info) return null;
    const mintAuthority = info.mintAuthority ?? null;
    const freezeAuthority = info.freezeAuthority ?? null;
    return {
      mintAuthority,
      freezeAuthority,
      decimals: toNum(info.decimals, 6),
      supply: info.supply || null,
      tokenProgram: value?.owner === TOKEN_2022_PROGRAM_ID ? 'Token-2022' : 'SPL Token',
      isMintRevoked: mintAuthority === null,
      isFreezeRevoked: freezeAuthority === null,
      rpcProof: {
        provider: 'Solana Mainnet RPC',
        endpoint: 'getAccountInfo(jsonParsed)',
        status: 200,
        latencyMs,
        cached,
        fetchedAt: new Date().toISOString(),
      },
    };
  } catch {
    return null;
  }
}

export async function fetchSeekerWalletProfile(pubkey, { rpcFn = solanaRpc, holdingsLimit = 15 } = {}) {
  if (!isValidSolanaAddress(pubkey)) {
    throw new Error('Invalid Solana wallet public key');
  }

  // Standard Solana JSON-RPC method is getTokenAccountsByOwner with encoding: "jsonParsed".
  const [balRes, splRes, t22Res] = await Promise.allSettled([
    rpcFn('getBalance', [pubkey, { commitment: 'confirmed' }], { cacheKey: `bal:${pubkey}`, ttlMs: 15000 }),
    rpcFn(
      'getTokenAccountsByOwner',
      [pubkey, { programId: TOKEN_PROGRAM_ID }, { encoding: 'jsonParsed', commitment: 'confirmed' }],
      { cacheKey: `spl:${pubkey}`, ttlMs: 20000 },
    ),
    rpcFn(
      'getTokenAccountsByOwner',
      [pubkey, { programId: TOKEN_2022_PROGRAM_ID }, { encoding: 'jsonParsed', commitment: 'confirmed' }],
      { cacheKey: `t22:${pubkey}`, ttlMs: 30000 },
    ),
  ]);

  const solOk = balRes.status === 'fulfilled';
  const splOk = splRes.status === 'fulfilled';
  const t22Ok = t22Res.status === 'fulfilled';

  if (!solOk && !splOk && !t22Ok) {
    throw new Error('All Solana RPC wallet queries failed');
  }

  const rpcErrors = [];
  if (!solOk) rpcErrors.push(`getBalance: ${balRes.reason?.message || 'failed'}`);
  if (!splOk) rpcErrors.push(`getTokenAccountsByOwner(SPL): ${splRes.reason?.message || 'failed'}`);
  if (!t22Ok) rpcErrors.push(`getTokenAccountsByOwner(Token-2022): ${t22Res.reason?.message || 'failed'}`);

  const solLamports = solOk ? toNum(balRes.value.result?.value) : null;
  const solBalance = solLamports !== null ? Number((solLamports / 1e9).toFixed(6)) : null;

  let skrSpl = 0;
  let skrT22 = 0;
  let usdcBalance = splOk ? 0 : null;
  const holdings = [];

  if (splOk) {
    for (const acc of splRes.value.result?.value || []) {
      const info = acc?.account?.data?.parsed?.info;
      const mint = info?.mint;
      const uiAmount = toNum(info?.tokenAmount?.uiAmount);
      const decimals = toNum(info?.tokenAmount?.decimals, 6);
      const amountAtomic = info?.tokenAmount?.amount || '0';
      if (!mint || uiAmount <= 0) continue;
      if (mint === KNOWN_MINTS.SKR) skrSpl += uiAmount;
      if (mint === KNOWN_MINTS.USDC) usdcBalance += uiAmount;
      holdings.push({ mint, amountUi: uiAmount, uiAmount, amountAtomic, decimals, program: 'SPL' });
    }
  }

  let isSeekerGenesisHolder = t22Ok ? false : null;
  let sgtMint = null;
  let token2022Count = t22Ok ? 0 : null;
  let sgtCheckOk = t22Ok;
  let sgtCandidatesChecked = 0;

  if (t22Ok) {
    const t22Accounts = t22Res.value.result?.value || [];
    token2022Count = t22Accounts.length;
    const candidateSet = new Set();

    for (const acc of t22Accounts) {
      const info = acc?.account?.data?.parsed?.info;
      const mint = info?.mint;
      const uiAmount = toNum(info?.tokenAmount?.uiAmount);
      const decimals = toNum(info?.tokenAmount?.decimals, 0);
      if (!mint || uiAmount <= 0) continue;
      if (mint === KNOWN_MINTS.SKR) skrT22 += uiAmount;
      if (decimals === 0 && uiAmount === 1) {
        candidateSet.add(mint);
      } else {
        holdings.push({
          mint,
          amountUi: uiAmount,
          uiAmount,
          amountAtomic: info?.tokenAmount?.amount || '0',
          decimals,
          program: 'Token-2022',
        });
      }
    }

    const candidateNfts = Array.from(candidateSet);
    // Inspect all eligible Token-2022 NFT mints in bounded RPC batches (no 12-item truncation).
    for (let offset = 0; offset < candidateNfts.length; offset += SGT_BATCH_SIZE) {
      const batch = candidateNfts.slice(offset, offset + SGT_BATCH_SIZE);
      try {
        const { result } = await rpcFn(
          'getMultipleAccounts',
          [batch, { encoding: 'jsonParsed', commitment: 'confirmed' }],
          { cacheKey: `sgtcheck:${pubkey}:${offset}:${batch.length}`, ttlMs: 60000 },
        );
        const accounts = result?.value || [];
        sgtCandidatesChecked += batch.length;
        for (let i = 0; i < batch.length; i += 1) {
          if (isVerifiedSgtMintAccount(accounts[i], batch[i])) {
            isSeekerGenesisHolder = true;
            sgtMint = batch[i];
            break;
          }
        }
        if (isSeekerGenesisHolder) break;
      } catch (err) {
        sgtCheckOk = false;
        rpcErrors.push(`getMultipleAccounts(SGT batch ${offset}): ${err?.message || 'failed'}`);
      }
    }

    if (!isSeekerGenesisHolder && !sgtCheckOk) {
      // Distinguish RPC lookup failure from verified non-ownership.
      isSeekerGenesisHolder = null;
    }
  }

  const skrVerified = splOk && t22Ok;
  const skrTotal = skrSpl + skrT22;
  const skrBalance = skrVerified ? Number(skrTotal.toFixed(4)) : skrTotal > 0 ? Number(skrTotal.toFixed(4)) : null;

  const allVerified = solOk && splOk && t22Ok && sgtCheckOk;
  const rpcStatus = allVerified ? 'LIVE' : 'DEGRADED';

  const tier =
    isSeekerGenesisHolder === true
      ? 'SEEKER_GENESIS_PRIORITY'
      : (skrBalance || 0) > 0
        ? 'SKR_HOLDER_PRIORITY'
        : allVerified
          ? 'STANDARD'
          : 'UNVERIFIED';

  return {
    pubkey,
    rpcStatus,
    rpcErrors,
    verification: {
      sol: solOk,
      spl: splOk,
      token2022: t22Ok,
      sgt: t22Ok && sgtCheckOk,
    },
    solBalance,
    usdcBalance: usdcBalance !== null ? Number(usdcBalance.toFixed(2)) : null,
    skrBalance,
    isSeekerGenesisHolder,
    sgtMint,
    sgtExplorerUrl: sgtMint ? `https://solscan.io/token/${sgtMint}` : null,
    sgtCandidatesChecked,
    sgtGroupAddress: SGT_GROUP_ADDRESS,
    token2022Count,
    tier,
    priorityPollingSec: 30,
    recommendedPriorityPollingSec: tier === 'SEEKER_GENESIS_PRIORITY' || tier === 'SKR_HOLDER_PRIORITY' ? 10 : 30,
    holdings: holdings.slice(0, holdingsLimit),
  };
}

export async function fetchJupiterQuote({
  inputMint,
  outputMint = KNOWN_MINTS.USDC,
  amountAtomic,
  slippageBps = 150,
}) {
  if (!isValidSolanaAddress(inputMint) || !isValidSolanaAddress(outputMint)) {
    throw new Error('Invalid inputMint or outputMint');
  }
  const amountStr = String(amountAtomic || '').trim();
  if (!/^\d+$/.test(amountStr) || BigInt(amountStr) <= 0n) {
    throw new Error('amountAtomic must be a positive integer string');
  }
  const slip = Math.max(10, Math.min(2500, Number(slippageBps) || 150));

  const qs = new URLSearchParams({
    inputMint,
    outputMint,
    amount: amountStr,
    slippageBps: String(slip),
  });
  const started = Date.now();
  const res = await fetch(`${getJupiterBase()}/quote?${qs.toString()}`, {
    headers: { Accept: 'application/json' },
    signal: AbortSignal.timeout(12000),
  });
  const latencyMs = Date.now() - started;

  if (!res.ok) {
    const body = await res.text().catch(() => '');
    throw new Error(`Jupiter Quote HTTP ${res.status}: ${body.slice(0, 160)}`);
  }
  const quote = await res.json();
  return {
    quote,
    proof: {
      provider: 'Jupiter Swap API',
      endpoint: `/swap/v1/quote?inputMint=${inputMint.slice(0, 6)}...&slippageBps=${slip}`,
      status: res.status,
      latencyMs,
      cached: false,
      fetchedAt: new Date().toISOString(),
    },
  };
}

export async function fetchEmergencyExitQuoteContext(inputMint) {
  const [decimals, meta] = await Promise.all([
    KNOWN_INPUT_DECIMALS.get(inputMint) ?? fetchMintAuthorityInfo(inputMint).then((info) => info?.decimals),
    fetchMultiTokensMeta([inputMint], { signal: AbortSignal.timeout(5000) }).catch(() => null),
  ]);
  const priceUsd = meta?.metaByMint.get(inputMint)?.priceUsd;
  return {
    inputDecimals: Number.isInteger(decimals) && decimals >= 0 && decimals <= 255 ? decimals : 6,
    coingeckoPriceUsd: priceUsd > 0 ? priceUsd : null,
    proofs: meta?.proofs ?? [],
  };
}

export function computeEmergencyExitQuoteMetrics(quote, outAmountUsdc, { inputDecimals, coingeckoPriceUsd }) {
  const inAmountUi = quote?.inAmount != null
    ? Number((Number(quote.inAmount) / (10 ** inputDecimals)).toFixed(Math.min(inputDecimals, 6)))
    : null;
  const effectiveExitPriceUsd = inAmountUi > 0 && outAmountUsdc > 0
    ? Number((outAmountUsdc / inAmountUi).toFixed(8))
    : null;
  const coingeckoSpreadPct = effectiveExitPriceUsd && coingeckoPriceUsd > 0
    ? Number((((effectiveExitPriceUsd - coingeckoPriceUsd) / coingeckoPriceUsd) * 100).toFixed(2))
    : null;
  return { inputDecimals, inAmountUi, effectiveExitPriceUsd, coingeckoPriceUsd, coingeckoSpreadPct };
}

export async function buildMemoGuardTransaction({ userPublicKey, memoText, rpcFn = solanaRpc }) {
  const payer = new PublicKey(userPublicKey);
  const { result } = await rpcFn('getLatestBlockhash', [{ commitment: 'confirmed' }]);
  const blockhash = result?.value?.blockhash;
  if (!blockhash) throw new Error('Unable to fetch Solana recentBlockhash');

  const tx = new Transaction({
    feePayer: payer,
    recentBlockhash: blockhash,
  });
  tx.add(
    new TransactionInstruction({
      programId: new PublicKey(MEMO_PROGRAM_ID),
      keys: [{ pubkey: payer, isSigner: true, isWritable: false }],
      data: Buffer.from(memoText.slice(0, 240), 'utf8'),
    }),
  );

  return {
    serializedBase64: tx.serialize({ requireAllSignatures: false, verifySignatures: false }).toString('base64'),
    recentBlockhash: blockhash,
    lastValidBlockHeight: result?.value?.lastValidBlockHeight ?? null,
    memoText: memoText.slice(0, 240),
  };
}

export async function buildEmergencyExitTransaction(
  {
    inputMint,
    outputMint = KNOWN_MINTS.USDC,
    amountAtomic,
    slippageBps = 150,
    userPublicKey,
    symbol = 'TOKEN',
    cgPriceUsd = 0,
  },
  {
    quoteFn = fetchJupiterQuote,
    swapFetchFn = null,
    memoBuilderFn = buildMemoGuardTransaction,
    quoteContextFn = fetchEmergencyExitQuoteContext,
  } = {},
) {
  if (!isValidSolanaAddress(userPublicKey)) {
    throw new Error('Invalid userPublicKey');
  }
  if (!isValidSolanaAddress(inputMint) || !isValidSolanaAddress(outputMint)) {
    throw new Error('Invalid inputMint or outputMint');
  }

  const proofs = [];
  const quoteContextPromise = quoteContextFn(inputMint);
  let quote = null;
  let quoteError = null;

  try {
    const qRes = await quoteFn({
      inputMint,
      outputMint,
      amountAtomic,
      slippageBps,
    });
    quote = qRes.quote;
    if (qRes.proof) proofs.push(qRes.proof);
  } catch (err) {
    quoteError = err instanceof Error ? err.message : 'Jupiter quote unavailable';
  }

  const outAmountAtomic = quote?.outAmount || null;
  const outAmountUsdc =
    outAmountAtomic !== null && outputMint === KNOWN_MINTS.USDC ? Number(outAmountAtomic) / 1e6 : null;
  const priceImpactPct =
    quote?.priceImpactPct !== undefined ? Number((toNum(quote.priceImpactPct) * 100).toFixed(4)) : null;

  const formattedCgPrice = cgPriceUsd > 0 ? `$${cgPriceUsd.toPrecision(4)}` : 'N/A';
  const memoSummary = quote
    ? `PocketGuard Exit Preview | ${symbol}->USDC | Out=${
        outAmountUsdc !== null ? `$${outAmountUsdc.toFixed(2)}` : outAmountAtomic
      } | Slip=${slippageBps}bps | CG=${formattedCgPrice}`
    : `PocketGuard Exit Intent (Sign-Only) | ${symbol}->USDC | QuoteUnavailable | Slip=${slippageBps}bps | CG=${formattedCgPrice}`;

  let swapPayload = null;
  let swapError = null;

  const runSwap = async () => {
    if (!quote) return null;
    if (swapFetchFn) {
      return swapFetchFn({ quoteResponse: quote, userPublicKey });
    }
    const r = await fetch(`${getJupiterBase()}/swap`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        quoteResponse: quote,
        userPublicKey,
        wrapAndUnwrapSol: true,
        dynamicComputeUnitLimit: true,
        prioritizationFeeLamports: 'auto',
      }),
      signal: AbortSignal.timeout(14000),
    });
    if (!r.ok) {
      const text = await r.text().catch(() => '');
      throw new Error(`Jupiter /swap HTTP ${r.status}${text ? `: ${text.slice(0, 120)}` : ''}`);
    }
    return r.json();
  };

  const [swapRes, memoRes] = await Promise.allSettled([
    runSwap(),
    memoBuilderFn({ userPublicKey, memoText: memoSummary }),
  ]);

  if (swapRes.status === 'fulfilled') {
    swapPayload = swapRes.value;
  } else {
    swapError = swapRes.reason instanceof Error ? swapRes.reason.message : 'Jupiter swap build failed';
  }

  const memoPayload = memoRes.status === 'fulfilled' ? memoRes.value : null;
  const hasSwapTx = Boolean(swapPayload?.swapTransaction);
  const hasMemoTx = Boolean(memoPayload?.serializedBase64);

  if (!hasSwapTx && !hasMemoTx) {
    const memoError = memoRes.status === 'rejected' ? memoRes.reason?.message : null;
    throw new Error(
      `Failed to build unsigned Solana transaction (${quoteError || swapError || memoError || 'unknown error'})`,
    );
  }

  const fallbackReason = !hasSwapTx ? quoteError || swapError || 'Jupiter swap transaction unavailable' : null;
  const hasSimError = Boolean(swapPayload?.simulationError);
  const canBroadcastSwap = Boolean(hasSwapTx && !hasSimError);
  const txMode = hasSwapTx ? 'JUPITER_VERSIONED_SWAP' : 'SOLANA_MEMO_PREVIEW_ONLY';
  const recommendedSignAction = canBroadcastSwap
    ? 'SIGN_AND_SEND_SWAP'
    : hasSwapTx
      ? 'SIGN_SWAP_DRY_RUN'
      : 'SIGN_MEMO_PREVIEW_ONLY';

  let simulationWarning = null;
  if (!hasSwapTx) {
    simulationWarning = `Jupiter swap transaction unavailable (${fallbackReason}). Sign-only Memo preview is provided for MWA verification; broadcast swap is disabled.`;
  } else if (hasSimError) {
    simulationWarning =
      'Connected wallet failed mainnet simulation (for example a 0-balance Fake Wallet). Use MWA signTransactions dry-run preview; do not broadcast.';
  }

  const quoteContext = await quoteContextPromise;
  proofs.push(...quoteContext.proofs);
  return {
    txMode,
    canBroadcastSwap,
    recommendedSignAction,
    fallbackReason,
    swapTransactionBase64: hasSwapTx ? swapPayload.swapTransaction : null,
    memoFallbackTransactionBase64: hasMemoTx ? memoPayload.serializedBase64 : null,
    memoText: memoPayload?.memoText || memoSummary,
    lastValidBlockHeight:
      swapPayload?.lastValidBlockHeight ?? memoPayload?.lastValidBlockHeight ?? null,
    simulationWarning,
    quoteSummary: {
      inputMint,
      outputMint,
      inAmountAtomic: quote?.inAmount || String(amountAtomic),
      outAmountAtomic,
      outAmountUsdc: outAmountUsdc !== null ? Number(outAmountUsdc.toFixed(4)) : null,
      priceImpactPct,
      slippageBps,
      routeLabels: (quote?.routePlan || []).map((r) => r?.swapInfo?.label).filter(Boolean),
      quoteError,
      ...computeEmergencyExitQuoteMetrics(quote, outAmountUsdc, quoteContext),
    },
    proofs,
  };
}
