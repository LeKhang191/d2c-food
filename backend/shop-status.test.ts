import assert from 'node:assert/strict';
import { test } from 'node:test';
import { getShopStatus, parseOverride, parseSchedule, parseShopStatus, shopClock } from './shop-status.ts';

test('busy expires and manual closure stays closed', () => {
  const now = new Date('2026-12-01T03:00:00Z');
  const busy = parseShopStatus({ status: 'BUSY', minutes: 15 }, now);
  assert.equal(getShopStatus({ manual_status: 'BUSY', busy_until: busy.busyUntil }, now).status, 'BUSY');
  assert.equal(getShopStatus({ manual_status: 'BUSY', busy_until: busy.busyUntil }, new Date('2026-12-01T03:15:00Z')).status, 'OPEN');
  assert.equal(getShopStatus({ manual_status: 'CLOSED', busy_until: null }, now).status, 'CLOSED');
  assert.throws(() => parseShopStatus({ status: 'BUSY', minutes: 5 }, now), { status: 400 });
});

test('weekly and special-date hours use Vietnam local time after manual status', () => {
  const shop = { manual_status: 'OPEN' as const, busy_until: null };
  const now = new Date('2026-12-01T03:30:00Z');
  assert.deepEqual(shopClock(now), { date: '2026-12-01', weekday: 2, time: '10:30' });
  const open = parseSchedule({ weekday: 2, isOpen: true, openTime: '10:00', closeTime: '20:00' });
  assert.equal(getShopStatus(shop, now, open).status, 'OPEN');
  assert.equal(getShopStatus(shop, new Date('2026-12-01T13:00:00Z'), open).status, 'CLOSED');
  assert.equal(getShopStatus(shop, now, parseOverride({ date: '2026-12-01', isOpen: false })).status, 'CLOSED');
  assert.equal(getShopStatus({ manual_status: 'CLOSED', busy_until: null }, now, open).status, 'CLOSED');
  assert.throws(() => parseSchedule({ weekday: 7, isOpen: true, openTime: '10:00', closeTime: '20:00' }), { status: 400 });
  assert.throws(() => parseOverride({ date: '2026-02-30', isOpen: false }), { status: 400 });
  assert.throws(() => parseSchedule({ weekday: 2, isOpen: true, openTime: '20:00', closeTime: '10:00' }), { status: 400 });
});
