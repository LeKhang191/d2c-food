import assert from 'node:assert/strict';
import { test } from 'node:test';
import { parseVoucher, validateVoucher } from './voucher.ts';

const voucher = { code: 'BUN10', type: 'PERCENT' as const, value: 10, minOrder: 50000,
  startsOn: '2026-12-01', expiresOn: '2026-12-31', maxUses: 2, usedCount: 0 };

test('voucher rules and discount apply only to food subtotal', () => {
  assert.equal(validateVoucher(voucher, 65555, '2026-12-01'), 6555);
  assert.equal(validateVoucher({ ...voucher, type: 'FIXED', value: 100000 }, 60000, '2026-12-31'), 60000);
  assert.throws(() => validateVoucher(undefined, 60000, '2026-12-01'), { status: 404 });
  assert.throws(() => validateVoucher(voucher, 60000, '2026-11-30'), /chưa bắt đầu/);
  assert.throws(() => validateVoucher(voucher, 60000, '2027-01-01'), /hết hạn/);
  assert.throws(() => validateVoucher(voucher, 49999, '2026-12-01'), /tối thiểu/);
  assert.throws(() => validateVoucher({ ...voucher, usedCount: 2 }, 60000, '2026-12-01'), /hết lượt/);
});

test('voucher creation rejects invalid dates and values', () => {
  assert.deepEqual(parseVoucher(voucher), (({ usedCount, ...rest }) => rest)(voucher));
  assert.throws(() => parseVoucher({ ...voucher, startsOn: '2026-02-30' }), { status: 400 });
  assert.throws(() => parseVoucher({ ...voucher, startsOn: '0000-01-01' }), { status: 400 });
  assert.throws(() => parseVoucher({ ...voucher, expiresOn: '2026-11-30' }), { status: 400 });
  assert.throws(() => parseVoucher({ ...voucher, value: 101 }), { status: 400 });
});
