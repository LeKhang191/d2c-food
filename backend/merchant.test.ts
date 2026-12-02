import assert from 'node:assert/strict';
import { test } from 'node:test';
import { hashPassword, issueToken, parseRegistration, passwordMatches, requireCustomer, requireMerchant, requireUser } from './merchant.ts';

test('merchant routes require a signed token identifying the owner', async () => {
  const token = await issueToken('chu-quan-bun');
  assert.equal(await requireMerchant('Bearer ' + token), 'chu-quan-bun');
  assert.equal(await requireUser('Bearer ' + token), 'chu-quan-bun');
  await assert.rejects(requireMerchant(), { status: 401 });
  const [header, payload, signature] = token.split('.');
  const claims = JSON.parse(Buffer.from(payload, 'base64url').toString());
  claims.sub = 'other-owner';
  const changedPayload = Buffer.from(JSON.stringify(claims)).toString('base64url');
  await assert.rejects(requireMerchant(`Bearer ${header}.${changedPayload}.${signature}`), { status: 401 });
});

test('registration validates the selected role and hashes passwords', async () => {
  const customer = parseRegistration({ phone: '0901234567', password: 'secret123', name: 'Khách', role: 'CUSTOMER' });
  assert.equal(customer.shopName, null);
  const merchant = parseRegistration({ phone: '0901234568', password: 'secret123', name: 'Chủ',
    role: 'MERCHANT', shopName: 'Quán mới', shopAddress: '12 Nguyễn Huệ, Quận 1' });
  assert.equal(merchant.shopName, 'Quán mới');
  assert.throws(() => parseRegistration({ phone: '0901234569', password: 'secret123', name: 'Chủ',
    role: 'ADMIN' }), { status: 400 });
  assert.throws(() => parseRegistration({ phone: '0901234569', password: 'secret123', name: 'Chủ',
    role: 'MERCHANT' }), { status: 400 });
  const hash = await hashPassword(customer.password);
  assert.equal(await passwordMatches(customer.password, hash), true);
  assert.equal(await passwordMatches('wrongpass', hash), false);
  const customerToken = await issueToken('customer-1', 'CUSTOMER');
  assert.equal(await requireCustomer(`Bearer ${customerToken}`), 'customer-1');
  assert.equal(await requireUser(`Bearer ${customerToken}`), 'customer-1');
  await assert.rejects(requireMerchant(`Bearer ${customerToken}`), { status: 403 });
  await assert.rejects(requireCustomer(`Bearer ${await issueToken('owner-1')}`), { status: 403 });
});
