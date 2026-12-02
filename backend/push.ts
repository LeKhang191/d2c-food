import { readFile } from 'node:fs/promises';
import { createPrivateKey } from 'node:crypto';
import { SignJWT } from 'jose';
import { ApiError } from './merchant.ts';

type ServiceAccount = { project_id: string; client_email: string; private_key: string };
let account: ServiceAccount | undefined;
let accessToken: { value: string; expiresAt: number } | undefined;
let renewal: Promise<string> | undefined;

export function parseDeviceToken(body: Record<string, unknown>) {
  const token = body.token;
  if (typeof token !== 'string' || !/^[\x21-\x7e]{20,4096}$/.test(token)) {
    throw new ApiError(400, 'Token thiết bị không hợp lệ');
  }
  return token;
}

export function pushRecipients(status: string, customerId: string | null, merchantId: string) {
  if (status === 'PENDING') return [merchantId];
  if (status === 'PREPARING' || status === 'REJECTED') return customerId ? [customerId] : [];
  return [...new Set([merchantId, customerId].filter((id): id is string => !!id))];
}

async function credentials() {
  if (account) return account;
  const path = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!path) throw new Error('FCM credentials missing');
  const value = JSON.parse(await readFile(path, 'utf8')) as Partial<ServiceAccount>;
  if (!value.project_id || !/^[a-z0-9-]+$/.test(value.project_id) ||
      !value.client_email || !value.private_key) throw new Error('FCM credentials invalid');
  account = value as ServiceAccount;
  return account;
}

async function oauthToken() {
  if (accessToken && accessToken.expiresAt > Date.now() + 60_000) return accessToken.value;
  if (renewal) return renewal;
  renewal = (async () => {
    const key = await credentials();
    const assertion = await new SignJWT({ scope: 'https://www.googleapis.com/auth/firebase.messaging' })
      .setProtectedHeader({ alg: 'RS256', typ: 'JWT' })
      .setIssuer(key.client_email).setSubject(key.client_email)
      .setAudience('https://oauth2.googleapis.com/token')
      .setIssuedAt().setExpirationTime('1h')
      .sign(createPrivateKey(key.private_key));
    const response = await fetch('https://oauth2.googleapis.com/token', {
      method: 'POST', signal: AbortSignal.timeout(8_000),
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion })
    });
    if (!response.ok) throw new Error(`FCM OAuth HTTP ${response.status}`);
    const result = await response.json() as { access_token?: string; expires_in?: number };
    if (!result.access_token || !result.expires_in) throw new Error('FCM OAuth response invalid');
    accessToken = { value: result.access_token, expiresAt: Date.now() + result.expires_in * 1_000 };
    return accessToken.value;
  })();
  try { return await renewal; } finally { renewal = undefined; }
}

export async function sendPush(token: string, userId: string, orderId: string, status: string,
  reason?: string) {
  const key = await credentials();
  const response = await fetch(`https://fcm.googleapis.com/v1/projects/${key.project_id}/messages:send`, {
    method: 'POST', signal: AbortSignal.timeout(8_000),
    headers: { Authorization: `Bearer ${await oauthToken()}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ message: { token,
      data: { type: 'ORDER', userId, orderId, status, ...(reason ? { reason } : {}) },
      android: { priority: 'HIGH' } } })
  });
  if (response.ok) return 'sent';
  const error = await response.json().catch(() => null) as { error?: { status?: string; details?:
    Array<{ errorCode?: string }> } } | null;
  if (error?.error?.details?.some(detail => detail.errorCode === 'UNREGISTERED')) return 'unregistered';
  throw new Error(`FCM send HTTP ${response.status}`);
}
