// Checks AhaMove staging token + fee quote through this API; never creates a delivery order.
import assert from 'node:assert/strict';

const base = process.env.D2C_API_URL ?? 'http://127.0.0.1:3000';
const address = process.env.D2C_DROPOFF_ADDRESS ??
  '475A Điện Biên Phủ, Phường 25, Bình Thạnh, Thành phố Hồ Chí Minh, Việt Nam';

async function request(path, method = 'GET', body, token) {
  const response = await fetch(new URL(path, base), {
    method,
    headers: { ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(40_000)
  });
  const result = await response.json();
  if (!response.ok) throw new Error(`${path}: HTTP ${response.status} ${result.error ?? ''}`);
  return result;
}

try {
  const password = process.env.D2C_MERCHANT_PASSWORD;
  if (!password) throw new Error('Cần D2C_MERCHANT_PASSWORD; không ghi mật khẩu vào script');
  const merchant = await request('/auth/login', 'POST', {
    phone: process.env.D2C_MERCHANT_PHONE ?? '0900000001', password, role: 'MERCHANT'
  });
  const requestedPickup = process.env.D2C_PICKUP_ADDRESS?.trim();
  if (requestedPickup) {
    if (requestedPickup.length > 200 || requestedPickup.split(',').filter(part => part.trim()).length < 4) {
      throw new Error('D2C_PICKUP_ADDRESS cần số nhà/đường, phường, quận, thành phố, ngăn bằng dấu phẩy');
    }
    await request('/shop/pickup', 'PUT', { address: requestedPickup }, merchant.token);
  }
  const pickup = await request('/shop/pickup', 'GET', undefined, merchant.token);
  if (requestedPickup) assert.equal(pickup.address, requestedPickup, 'Địa chỉ lấy hàng chưa được lưu');
  const pickupParts = typeof pickup.address === 'string'
    ? pickup.address.split(',').filter(part => part.trim()) : [];
  if (pickupParts.length < 4) {
    throw new Error('Địa chỉ lấy hàng chưa đủ số nhà/đường, phường, quận, thành phố; sửa trong Cài đặt quán');
  }
  const menu = await request('/shops/quan-bun/menu');
  const dish = menu.items.find(item => item.sizes?.length);
  assert.ok(dish, 'Quán bún cần món có kích cỡ để báo giá');
  const size = dish.sizes[0];
  const quote = await request('/quotes', 'POST', { shopId: menu.id, address,
    codSubtotal: dish.price + size.extraPrice });
  assert.equal(quote.simulated, false, 'API vẫn đang dùng DEMO; rebuild với --env-file backend/.env');
  assert.ok(Number.isSafeInteger(quote.shippingFee) && quote.shippingFee >= 0,
    'Phí AhaMove không hợp lệ');
  console.log(`PASS: AhaMove staging báo phí ${quote.shippingFee} VND; chưa tạo đơn giao hàng.`);
} catch (error) {
  console.error('FAIL:', error instanceof Error ? error.message : 'Lỗi không rõ');
  process.exitCode = 1;
}
