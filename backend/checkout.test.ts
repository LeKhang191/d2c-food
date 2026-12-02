import assert from 'node:assert/strict';
import { test } from 'node:test';
import { nextOrderStatus, orderTotal, parseOrder } from './checkout.ts';

const body = { shopId: 'quan-bun', quoteId: '12345678-1234-1234-1234-123456789012', address: '12 Nguyễn Huệ, Quận 1', expectedTotal: 115000,
  customerName: 'Khách demo', customerPhone: '0900000002', lines: [
    { itemId: 'bun-rieu', sizeId: 'large', toppingIds: ['cha'], quantity: 2, note: 'không hành' }
  ] };

test('order input and total reject invalid options and only add ship after food discount', () => {
  assert.equal(parseOrder(body).lines[0].quantity, 2);
  assert.equal(parseOrder(body).deliveryNote, '');
  assert.equal(parseOrder(body).paymentMethod, 'COD');
  assert.equal(parseOrder({ ...body, paymentMethod: 'PREPAID_DEMO' }).paymentMethod, 'PREPAID_DEMO');
  assert.equal(parseOrder({ ...body, paymentMethod: 'WALLET' }).paymentMethod, 'WALLET');
  assert.throws(() => parseOrder({ ...body, paymentMethod: 'CARD' }), { status: 400 });
  assert.equal(parseOrder({ ...body, deliveryNote: ' Gọi trước khi đến ' }).deliveryNote, 'Gọi trước khi đến');
  assert.throws(() => parseOrder({ ...body, deliveryNote: 'x'.repeat(201) }), { status: 400 });
  assert.equal(orderTotal(100000, 10000, 25000), 115000);
  assert.throws(() => parseOrder({ ...body, lines: [{ ...body.lines[0], toppingIds: ['cha', 'cha'] }] }), { status: 400 });
  assert.throws(() => parseOrder({ ...body, lines: [{ ...body.lines[0], quantity: 0 }] }), { status: 400 });
  assert.throws(() => orderTotal(2147483647, 0, 1), { status: 400 });
});

test('merchant can accept once or reject before delivery dispatch', () => {
  assert.equal(nextOrderStatus('PENDING', 'accept'), 'PREPARING');
  assert.equal(nextOrderStatus('PREPARING', 'reject'), 'REJECTED');
  assert.equal(nextOrderStatus('PREPARING', 'call-shipper'), 'SEARCHING_DRIVER');
  assert.throws(() => nextOrderStatus('PREPARING', 'accept'), { status: 409 });
  assert.throws(() => nextOrderStatus('REJECTED', 'reject'), { status: 409 });
  assert.throws(() => nextOrderStatus('PENDING', 'call-shipper'), { status: 409 });
});
