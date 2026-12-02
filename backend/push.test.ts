import assert from 'node:assert/strict';
import { createPublicKey, generateKeyPairSync } from 'node:crypto';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { jwtVerify } from 'jose';
import { parseDeviceToken, pushRecipients, sendPush } from './push.ts';

test('device tokens are validated and order recipients stay role scoped', () => {
  assert.equal(parseDeviceToken({ token: 'abc:12345678901234567890' }), 'abc:12345678901234567890');
  assert.throws(() => parseDeviceToken({ token: 'short' }), { status: 400 });
  assert.throws(() => parseDeviceToken({ token: 'a'.repeat(20) + '\n' }), { status: 400 });
  assert.deepEqual(pushRecipients('PENDING', 'customer', 'merchant'), ['merchant']);
  assert.deepEqual(pushRecipients('PREPARING', 'customer', 'merchant'), ['customer']);
  assert.deepEqual(pushRecipients('COMPLETED', 'customer', 'merchant'), ['merchant', 'customer']);
});

test('FCM send signs OAuth assertion and sends only order metadata', async () => {
  const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048,
    privateKeyEncoding: { type: 'pkcs8', format: 'pem' },
    publicKeyEncoding: { type: 'spki', format: 'pem' } });
  const dir = await mkdtemp(join(tmpdir(), 'd2c-fcm-'));
  const priorPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  const priorFetch = global.fetch;
  try {
    const path = join(dir, 'service-account.json');
    await writeFile(path, JSON.stringify({ project_id: 'demo-project',
      client_email: 'sender@demo-project.iam.gserviceaccount.com', private_key: privateKey }));
    process.env.GOOGLE_APPLICATION_CREDENTIALS = path;
    let calls = 0;
    global.fetch = async (input, init) => {
      calls++;
      if (calls === 1) {
        assert.equal(input, 'https://oauth2.googleapis.com/token');
        const params = new URLSearchParams(init?.body as string);
        assert.equal(params.get('grant_type'), 'urn:ietf:params:oauth:grant-type:jwt-bearer');
        const { payload } = await jwtVerify(params.get('assertion')!, createPublicKey(publicKey), {
          issuer: 'sender@demo-project.iam.gserviceaccount.com',
          audience: 'https://oauth2.googleapis.com/token'
        });
        assert.equal(payload.scope, 'https://www.googleapis.com/auth/firebase.messaging');
        return new Response(JSON.stringify({ access_token: 'test-access', expires_in: 3600 }), { status: 200 });
      }
      assert.equal(input, 'https://fcm.googleapis.com/v1/projects/demo-project/messages:send');
      assert.equal(new Headers(init?.headers).get('Authorization'), 'Bearer test-access');
      const body = JSON.parse(init?.body as string);
      assert.deepEqual(body.message.data, calls === 2
        ? { type: 'ORDER', userId: 'merchant', orderId: 'order-1', status: 'PENDING' }
        : { type: 'ORDER', userId: 'customer', orderId: 'order-1', status: 'REJECTED',
          reason: 'Hết chả cá' });
      assert.equal(body.message.android.priority, 'HIGH');
      return new Response(JSON.stringify({ name: 'projects/demo-project/messages/1' }), { status: 200 });
    };
    assert.equal(await sendPush('device-token', 'merchant', 'order-1', 'PENDING'), 'sent');
    assert.equal(await sendPush('device-token', 'customer', 'order-1', 'REJECTED',
      'Hết chả cá'), 'sent');
    assert.equal(calls, 3);
  } finally {
    global.fetch = priorFetch;
    if (priorPath === undefined) delete process.env.GOOGLE_APPLICATION_CREDENTIALS;
    else process.env.GOOGLE_APPLICATION_CREDENTIALS = priorPath;
    await rm(dir, { recursive: true, force: true });
  }
});
