import assert from 'node:assert/strict';
import { test } from 'node:test';
import { nextWalletBalance, parseTopupAmount } from './wallet.ts';

test('wallet top-up validates integer VND bounds', () => {
  assert.equal(parseTopupAmount({ amount: 100_000 }), 100_000);
  assert.equal(parseTopupAmount({ amount: 500_000 }), 500_000);
  assert.throws(() => parseTopupAmount({ amount: 5_000 }), { status: 400 });
  assert.throws(() => parseTopupAmount({ amount: 20_000_000 }), { status: 400 });
  assert.throws(() => parseTopupAmount({ amount: 50_000.5 }), { status: 400 });
});

test('wallet balance deducts, refunds, and rejects insufficient funds', () => {
  const afterPay = nextWalletBalance(500_000, -86_000);
  assert.equal(afterPay, 414_000);
  const afterRefund = nextWalletBalance(afterPay, 86_000);
  assert.equal(afterRefund, 500_000);
  assert.throws(() => nextWalletBalance(50_000, -86_000), { status: 409 });
  assert.throws(() => nextWalletBalance(99_999_000, 10_000), { status: 400 });
});
