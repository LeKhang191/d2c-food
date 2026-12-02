import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ahamoveStatus, createAhamoveOrder, createPayload, estimateAhamove,
  estimatePayload } from './ahamove.ts';

test('AhaMove request bodies keep pickup, dropoff, COD and tracking ID', () => {
  const pickup = { address: '1 Nguyễn Huệ, Phường Bến Nghé, Quận 1, Hồ Chí Minh',
    name: 'Quán bún', mobile: '0900000001' };
  const estimate = estimatePayload(pickup,
    '2 Lê Lợi, Phường Bến Thành, Quận 1, Hồ Chí Minh', 'SGN-BIKE');
  assert.equal(estimate.services[0]._id, 'SGN-BIKE');
  assert.equal(estimate.path.length, 2);
  const create = createPayload({ id: '12345678-1234-1234-1234-123456789012',
    pickupAddress: pickup.address, pickupName: pickup.name, pickupPhone: pickup.mobile,
    address: estimate.path[1].address, customerName: 'Khách', customerPhone: '0900000002',
    deliveryNote: 'Không cay', cod: 59000, itemValue: 39000, serviceId: 'SGN-BIKE' });
  assert.equal(create.path[1].cod, 59000);
  assert.equal(create.path[1].tracking_number, '12345678-1234-1234-1234-123456789012');
  assert.throws(() => estimatePayload(pickup, 'Địa chỉ thiếu phường', 'SGN-BIKE'), { status: 400 });
});

test('AhaMove callbacks map successful and failed delivery without marking failed dropoff complete', () => {
  assert.equal(ahamoveStatus('ASSIGNING', '', []), 'SEARCHING_DRIVER');
  assert.equal(ahamoveStatus('ACCEPTED', '', []), 'DRIVER_ASSIGNED');
  assert.equal(ahamoveStatus('ACCEPTED', 'ARRIVED', []), 'DRIVER_ARRIVED');
  assert.equal(ahamoveStatus('IN PROCESS', '', []), 'PICKED_UP');
  assert.equal(ahamoveStatus('IN PROCESS', 'COMPLETING', []), 'DELIVERING');
  assert.equal(ahamoveStatus('COMPLETED', '', ['COMPLETED']), 'COMPLETED');
  assert.equal(ahamoveStatus('COMPLETED', '', ['FAILED']), 'DELIVERY_FAILED');
  assert.equal(ahamoveStatus('CANCELLED', '', []), 'DELIVERY_FAILED');
});

test('AhaMove staging authenticates and reads fee and created order', async () => {
  const oldFetch = global.fetch;
  const oldKey = process.env.AHAMOVE_API_KEY;
  const oldMobile = process.env.AHAMOVE_MOBILE;
  try {
    process.env.AHAMOVE_API_KEY = 'test-key';
    process.env.AHAMOVE_MOBILE = '0900000001';
    const paths: string[] = [];
    global.fetch = async (input, init) => {
      paths.push(String(input));
      const body = JSON.parse(String(init?.body));
      if (String(input).endsWith('/accounts/token')) {
        assert.deepEqual(body, { mobile: '84900000001', api_key: 'test-key' });
        return new Response(JSON.stringify({ token: 'test-token' }), { status: 200 });
      }
      assert.equal(new Headers(init?.headers).get('Authorization'), 'Bearer test-token');
      if (String(input).endsWith('/estimates')) {
        assert.equal(body.services[0]._id, 'SGN-BIKE');
        return new Response(JSON.stringify([{ service_id: 'SGN-BIKE', data: { total_fee: 23000 } }]));
      }
      assert.equal(body.path[1].cod, 59000);
      return new Response(JSON.stringify({ order_id: 'AH123', status: 'ASSIGNING' }));
    };
    const pickup = { address: '1 Nguyễn Huệ, Phường Bến Nghé, Quận 1, Hồ Chí Minh',
      name: 'Quán bún', mobile: '0900000001' };
    assert.deepEqual(await estimateAhamove(pickup,
      '2 Lê Lợi, Phường Bến Thành, Quận 1, Hồ Chí Minh', 39000),
      { fee: 23000, serviceId: 'SGN-BIKE', quotedCod: 62000 });
    assert.deepEqual(await estimateAhamove(pickup,
      '2 Lê Lợi, Phường Bến Thành, Quận 1, Hồ Chí Minh', 39000, true),
      { fee: 23000, serviceId: 'SGN-BIKE', quotedCod: 0 });
    assert.equal(await createAhamoveOrder({ id: '12345678-1234-1234-1234-123456789012',
      pickupAddress: pickup.address, pickupName: pickup.name, pickupPhone: pickup.mobile,
      address: '2 Lê Lợi, Phường Bến Thành, Quận 1, Hồ Chí Minh',
      customerName: 'Khách', customerPhone: '0900000002', deliveryNote: '',
      cod: 59000, itemValue: 39000, serviceId: 'SGN-BIKE' }), 'AH123');
    assert.equal(paths.length, 5);
    global.fetch = async () => new Response(JSON.stringify({ code: 'SERVICE_NOT_FOUND' }), { status: 404 });
    await assert.rejects(estimateAhamove(pickup,
      '2 Lê Lợi, Phường Bến Thành, Quận 1, Hồ Chí Minh', 39000),
    { message: 'AhaMove staging /v3/orders/estimates trả HTTP 404 (SERVICE_NOT_FOUND)' });
  } finally {
    global.fetch = oldFetch;
    if (oldKey === undefined) delete process.env.AHAMOVE_API_KEY;
    else process.env.AHAMOVE_API_KEY = oldKey;
    if (oldMobile === undefined) delete process.env.AHAMOVE_MOBILE;
    else process.env.AHAMOVE_MOBILE = oldMobile;
  }
});
