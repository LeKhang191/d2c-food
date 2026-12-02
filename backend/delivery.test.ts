import assert from 'node:assert/strict';
import { test } from 'node:test';
import { nextDeliveryStatus, nextDemoDeliveryStatus, parseAhamoveEvent, parsePartnerEvent,
  verifyPartnerSecret } from './delivery.ts';

const assigned = { eventId: 'demo-1', orderId: '12345678-1234-1234-1234-123456789012',
  status: 'DRIVER_ASSIGNED', driverName: 'Tài xế demo', driverPhone: '0900000003', plate: '59A-12345' };

test('delivery webhook validates secret, driver and strict status order', () => {
  assert.doesNotThrow(() => verifyPartnerSecret('local-secret', 'local-secret'));
  assert.throws(() => verifyPartnerSecret('wrong', 'local-secret'), { status: 401 });
  assert.throws(() => verifyPartnerSecret(['local-secret'], 'local-secret'), { status: 401 });
  assert.equal(parsePartnerEvent(assigned).driverName, 'Tài xế demo');
  assert.throws(() => parsePartnerEvent({ ...assigned, driverPhone: '' }), { status: 400 });
  assert.equal(nextDeliveryStatus('SEARCHING_DRIVER', 'DRIVER_ASSIGNED'), 'DRIVER_ASSIGNED');
  assert.equal(nextDeliveryStatus('DRIVER_ASSIGNED', 'DRIVER_ARRIVED'), 'DRIVER_ARRIVED');
  assert.equal(nextDeliveryStatus('DRIVER_ARRIVED', 'PICKED_UP'), 'PICKED_UP');
  assert.equal(nextDeliveryStatus('PICKED_UP', 'DELIVERING'), 'DELIVERING');
  assert.equal(nextDeliveryStatus('DELIVERING', 'COMPLETED'), 'COMPLETED');
  assert.throws(() => nextDeliveryStatus('SEARCHING_DRIVER', 'COMPLETED'), { status: 409 });
  assert.throws(() => nextDeliveryStatus('DRIVER_ASSIGNED', 'DRIVER_ASSIGNED'), { status: 409 });
  assert.throws(() => nextDeliveryStatus('COMPLETED', 'DRIVER_ASSIGNED'), { status: 409 });
  assert.equal(nextDemoDeliveryStatus('SEARCHING_DRIVER'), 'DRIVER_ASSIGNED');
  assert.equal(nextDemoDeliveryStatus('DRIVER_ASSIGNED'), 'DRIVER_ARRIVED');
  assert.equal(nextDemoDeliveryStatus('DRIVER_ARRIVED'), 'PICKED_UP');
  assert.equal(nextDemoDeliveryStatus('PICKED_UP'), 'DELIVERING');
  assert.equal(nextDemoDeliveryStatus('DELIVERING'), 'COMPLETED');
  assert.throws(() => nextDemoDeliveryStatus('COMPLETED'), { status: 409 });
});

test('AhaMove callback accepts its native shape without retaining recipient data', () => {
  const event = parseAhamoveEvent({ _id: '22VMV54W', status: 'IN PROCESS', sub_status: '',
    path: [{ address: 'private pickup' }, { address: 'private dropoff', status: 'COMPLETED' }] });
  assert.deepEqual(event, { id: '22VMV54W', partnerOrderId: '22VMV54W', status: 'IN PROCESS',
    subStatus: '', dropoffStatuses: ['COMPLETED'], driverName: null, driverPhone: null });
  assert.throws(() => parseAhamoveEvent({ _id: '22VMV54W', status: 12 }), { status: 400 });
  assert.deepEqual(parseAhamoveEvent({ _id: '22VMV54W-1', status: 'ACCEPTED',
    sub_status: 'ARRIVED', supplier_name: 'Anh Tài', supplier_id: '84900000003' }),
    { id: '22VMV54W-1', partnerOrderId: '22VMV54W', status: 'ACCEPTED',
      subStatus: 'ARRIVED', dropoffStatuses: [], driverName: 'Anh Tài', driverPhone: '84900000003' });
});
