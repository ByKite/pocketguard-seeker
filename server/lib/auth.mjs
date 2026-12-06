// Stateless HMAC-SHA256 device authentication & Ed25519 MWA wallet ownership verification.

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { PublicKey } from '@solana/web3.js';

const TOKEN_PREFIX = 'pgv1';
const MAX_CHALLENGES = 500;
const MAX_VERIFIED_DEVICES = 400;
const CHALLENGE_TTL_MS = 5 * 60 * 1000;

// ASN.1 SPKI DER header for raw 32-byte Ed25519 public keys (RFC 8410)
const ED25519_SPKI_PREFIX = Buffer.from('302a300506032b6570032100', 'hex');

const fallbackProcessSecret = crypto.randomBytes(32).toString('hex');
const challenges = new Map();
const verifiedWalletByDevice = new Map();

function getAuthStatePath() {
  const raw = (process.env.STATE_FILE || '').trim();
  if (!raw) return null;
  return path.join(path.dirname(raw), 'verified-wallets.json');
}

function persistVerifiedWallets() {
  const filePath = getAuthStatePath();
  if (!filePath) return;
  try {
    fs.mkdirSync(path.dirname(filePath), { recursive: true });
    const payload = {
      version: 1,
      updatedAt: new Date().toISOString(),
      verifiedWalletByDevice: Object.fromEntries(verifiedWalletByDevice.entries()),
    };
    const tmp = `${filePath}.${process.pid}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(payload), { encoding: 'utf8', mode: 0o600 });
    fs.renameSync(tmp, filePath);
  } catch {
    // Non-fatal persistence error
  }
}

export function loadAuthStateFromDisk() {
  const filePath = getAuthStatePath();
  if (!filePath || !fs.existsSync(filePath)) return false;
  try {
    const parsed = JSON.parse(fs.readFileSync(filePath, 'utf8'));
    verifiedWalletByDevice.clear();
    if (parsed?.verifiedWalletByDevice && typeof parsed.verifiedWalletByDevice === 'object') {
      for (const [deviceId, binding] of Object.entries(parsed.verifiedWalletByDevice)) {
        if (binding && typeof binding.pubkey === 'string') {
          verifiedWalletByDevice.set(deviceId, binding);
        }
      }
    }
    return true;
  } catch {
    return false;
  }
}

function getSigningSecret() {
  const explicit = (process.env.DEVICE_TOKEN_SECRET || '').trim();
  if (explicit) return explicit;
  const derivedSeed = (process.env.COINGECKO_API_KEY || '').trim();
  if (derivedSeed) {
    return crypto.createHash('sha256').update(`pocketguard:device-secret:v1:${derivedSeed}`).digest('hex');
  }
  return fallbackProcessSecret;
}

function signDeviceId(deviceId) {
  return crypto
    .createHmac('sha256', getSigningSecret())
    .update(`${TOKEN_PREFIX}:${deviceId}`)
    .digest('base64url');
}

export function issueDeviceCredentials() {
  const deviceId = `pgd_${crypto.randomBytes(8).toString('hex')}`;
  const signature = signDeviceId(deviceId);
  return {
    deviceId,
    deviceToken: `${TOKEN_PREFIX}.${deviceId}.${signature}`,
    tokenHeader: 'X-Device-Token',
    createdAt: new Date().toISOString(),
  };
}

export function verifyDeviceToken(rawToken) {
  if (typeof rawToken !== 'string') return { valid: false, deviceId: null };
  const token = rawToken.trim();
  const parts = token.split('.');
  if (parts.length !== 3) return { valid: false, deviceId: null };
  const [prefix, deviceId, providedSig] = parts;
  if (prefix !== TOKEN_PREFIX || !/^pgd_[a-f0-9]{16}$/.test(deviceId) || !providedSig) {
    return { valid: false, deviceId: null };
  }
  const expectedSig = signDeviceId(deviceId);
  const a = Buffer.from(providedSig, 'utf8');
  const b = Buffer.from(expectedSig, 'utf8');
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
    return { valid: false, deviceId: null };
  }
  return { valid: true, deviceId };
}

export function extractRawTokenFromContext(c, { allowQuery = false } = {}) {
  const auth = c.req.header('authorization') || '';
  if (auth.toLowerCase().startsWith('bearer ')) {
    const t = auth.slice(7).trim();
    if (t) return t;
  }
  const headerToken = (c.req.header('x-device-token') || '').trim();
  if (headerToken) return headerToken;
  if (allowQuery) {
    const queryToken = (c.req.query('deviceToken') || c.req.query('token') || '').trim();
    if (queryToken) return queryToken;
  }
  return null;
}

export function createWalletChallenge(deviceId, pubkey) {
  const now = Date.now();
  for (const [k, v] of challenges.entries()) {
    if (v.expiresAt <= now) challenges.delete(k);
  }
  if (challenges.size >= MAX_CHALLENGES) {
    const oldest = challenges.keys().next().value;
    if (oldest) challenges.delete(oldest);
  }

  const challengeId = `chl_${crypto.randomBytes(8).toString('hex')}`;
  const nonce = crypto.randomBytes(12).toString('hex');
  const issuedAt = new Date(now).toISOString();
  const expiresAt = now + CHALLENGE_TTL_MS;
  const message = [
    'PocketGuard Seeker Wallet Verification',
    `Device: ${deviceId}`,
    `Wallet: ${pubkey}`,
    `Nonce: ${nonce}`,
    `IssuedAt: ${issuedAt}`,
  ].join('\n');

  challenges.set(challengeId, {
    challengeId,
    deviceId,
    pubkey,
    message,
    expiresAt,
  });

  return {
    challengeId,
    message,
    expiresAt: new Date(expiresAt).toISOString(),
  };
}

export function verifyEd25519Signature({ pubkey, message, signatureBase64 }) {
  try {
    const rawPubkey = Buffer.from(new PublicKey(pubkey).toBytes());
    if (rawPubkey.length !== 32) return false;
    const sigBytes = Buffer.from(String(signatureBase64 || '').trim(), 'base64');
    if (sigBytes.length !== 64) return false;
    const keyObj = crypto.createPublicKey({
      key: Buffer.concat([ED25519_SPKI_PREFIX, rawPubkey]),
      format: 'der',
      type: 'spki',
    });
    return crypto.verify(null, Buffer.from(message, 'utf8'), keyObj, sigBytes);
  } catch {
    return false;
  }
}

export function completeWalletChallenge({ deviceId, challengeId, signatureBase64 }) {
  const record = challenges.get(challengeId);
  if (!record) {
    return { ok: false, error: 'Challenge not found or already consumed' };
  }
  if (record.expiresAt <= Date.now()) {
    challenges.delete(challengeId);
    return { ok: false, error: 'Challenge expired' };
  }
  if (record.deviceId !== deviceId) {
    return { ok: false, error: 'Challenge does not belong to this device' };
  }

  const verified = verifyEd25519Signature({
    pubkey: record.pubkey,
    message: record.message,
    signatureBase64,
  });
  if (!verified) {
    return { ok: false, error: 'Invalid Solana Ed25519 signature' };
  }

  challenges.delete(challengeId);
  if (!verifiedWalletByDevice.has(deviceId) && verifiedWalletByDevice.size >= MAX_VERIFIED_DEVICES) {
    const oldest = verifiedWalletByDevice.keys().next().value;
    if (oldest) verifiedWalletByDevice.delete(oldest);
  }

  const binding = {
    pubkey: record.pubkey,
    verifiedAt: new Date().toISOString(),
  };
  verifiedWalletByDevice.set(deviceId, binding);
  persistVerifiedWallets();
  return { ok: true, binding };
}

export function isWalletVerifiedForDevice(deviceId, pubkey) {
  if (!deviceId || !pubkey) return false;
  const binding = verifiedWalletByDevice.get(deviceId);
  return Boolean(binding && binding.pubkey === pubkey);
}

export function getVerifiedWalletForDevice(deviceId) {
  if (!deviceId) return null;
  return verifiedWalletByDevice.get(deviceId) || null;
}

export function resetAuthStateForTests() {
  challenges.clear();
  verifiedWalletByDevice.clear();
}
