// Runs a real API smoke test in DEMO mode. Creates one test customer and one COD order.
import assert from 'node:assert/strict';
import { randomInt } from 'node:crypto';

const base = process.env.D2C_API_URL ?? 'http://127.0.0.1:3000';
const merchantPassword = process.env.D2C_MERCHANT_PASSWORD;

async function request(path, method = 'GET', body, token) {
  const response = await fetch(new URL(path, base), {
    method,
    headers: { ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(10_000)
  });
  const result = await response.json();
  if (!response.ok) throw new Error(`${method} ${path}: HTTP ${response.status} ${result.error ?? ''}`);
  return result;
}

try {
  if (!merchantPassword) throw new Error('Cần D2C_MERCHANT_PASSWORD; không ghi mật khẩu vào script');
  const merchant = await request('/auth/login', 'POST', {
    phone: process.env.D2C_MERCHANT_PHONE ?? '0900000001',
    password: merchantPassword, role: 'MERCHANT'
  });
  assert.equal(merchant.role, 'MERCHANT');

  const menu = await request('/shops/quan-bun/menu');
  const dish = menu.items.find(item => item.sizes?.length);
  assert.ok(dish, 'Quán bún cần ít nhất một món có kích cỡ');
  const size = dish.sizes.find(option => option.id === 'regular') ?? dish.sizes[0];
  const address = 'Địa chỉ kiểm thử COD demo';
  const quote = await request('/quotes', 'POST', { shopId: menu.id, address,
    codSubtotal: dish.price + size.extraPrice });
  assert.equal(quote.simulated, true, 'Chỉ chạy script với DELIVERY_PROVIDER=DEMO');

  let customer;
  for (let attempt = 0; attempt < 3 && !customer; attempt++) {
    const phone = `09${randomInt(100_000_000).toString().padStart(8, '0')}`;
    const password = `Demo${randomInt(1_000_000_000)}!`;
    try {
      customer = await request('/auth/register', 'POST', {
        phone, password, name: 'Khách kiểm thử COD', role: 'CUSTOMER'
      });
    } catch (error) {
      if (!String(error).includes('HTTP 409')) throw error;
    }
  }
  assert.ok(customer, 'Không tạo được tài khoản khách kiểm thử');

  const placed = await request('/orders', 'POST', {
    shopId: menu.id, quoteId: quote.quoteId, address,
    customerName: 'Khách kiểm thử COD', customerPhone: '0900000099',
    deliveryNote: 'Đơn kiểm thử tự động',
    expectedTotal: dish.price + size.extraPrice + quote.shippingFee,
    lines: [{ itemId: dish.id, sizeId: size.id, toppingIds: [], quantity: 1,
      note: 'Không hành' }], paymentMethod: 'COD'
  }, customer.token);
  assert.equal(placed.status, 'PENDING');
  assert.equal(placed.paymentMethod, 'COD');
  assert.ok((await request('/shop/orders', 'GET', undefined, merchant.token))
    .some(order => order.id === placed.id), 'Quán chưa thấy đơn mới');
  console.log(`PENDING → quán thấy đơn ${placed.id}`);

  const accept = await request(`/orders/${placed.id}/accept`, 'POST', undefined, merchant.token);
  assert.equal(accept.status, 'PREPARING');
  const dispatch = await request(`/orders/${placed.id}/call-shipper`, 'POST', undefined, merchant.token);
  assert.equal(dispatch.status, 'SEARCHING_DRIVER');
  console.log('PREPARING → SEARCHING_DRIVER');

  for (const expected of ['DRIVER_ASSIGNED', 'DRIVER_ARRIVED', 'PICKED_UP',
    'DELIVERING', 'COMPLETED']) {
    const changed = await request(`/orders/${placed.id}/demo-next`, 'POST', undefined, merchant.token);
    assert.equal(changed.status, expected);
    const visible = await request(`/orders/${placed.id}`, 'GET', undefined, customer.token);
    assert.equal(visible.status, expected);
    if (expected === 'DRIVER_ASSIGNED') {
      assert.ok(visible.driverName && visible.driverPhone && visible.plate,
        'Khách chưa thấy thông tin tài xế demo');
    }
    console.log(expected);
  }

  const review = await request(`/orders/${placed.id}/review`, 'POST',
    { rating: 5, comment: 'Kiểm thử COD demo' }, customer.token);
  assert.equal(review.rating, 5);
  const reordered = await request(`/orders/${placed.id}/reorder`, 'POST', undefined, customer.token);
  assert.equal(reordered.shopId, menu.id);
  assert.equal(reordered.lines.length, 1);
  console.log('PASS: COD → COMPLETED → đánh giá → đặt lại đơn');
} catch (error) {
  console.error('FAIL:', error instanceof Error ? error.message : 'Lỗi không rõ');
  process.exitCode = 1;
}
