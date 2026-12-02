// Create an order for merchant push, or accept/reject an existing order for customer push.
const base = process.env.D2C_API_URL ?? 'http://127.0.0.1:3000';
const mode = process.argv[2];

async function request(path, method = 'GET', body, token) {
  const response = await fetch(new URL(path, base), {
    method,
    headers: { ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined
  });
  const result = await response.json();
  if (!response.ok) throw new Error(`${path}: HTTP ${response.status} ${result.error ?? ''}`);
  return result;
}

try {
  if (mode === 'merchant') {
    const menu = await request('/shops/quan-bun/menu');
    const dish = menu.items.find(item => item.sizes?.length);
    if (!dish) throw new Error('Quán bún chưa có món với kích cỡ để thử');
    const size = dish.sizes.find(option => option.id === 'regular') ?? dish.sizes[0];
    const address = 'Địa chỉ thử FCM tại Pixel 8';
    const quote = await request('/quotes', 'POST', { shopId: menu.id, address });
    const order = await request('/orders', 'POST', {
      shopId: menu.id, quoteId: quote.quoteId, address,
      customerName: 'FCM Test', customerPhone: '0900000099', deliveryNote: '',
      expectedTotal: dish.price + size.extraPrice + quote.shippingFee,
      lines: [{ itemId: dish.id, sizeId: size.id, toppingIds: [], quantity: 1, note: '' }],
      paymentMethod: 'COD'
    });
    console.log(`Đã tạo đơn thử ${order.id}. Kiểm tra thông báo trên Pixel 8 vai trò quán.`);
  } else if (mode === 'customer' || mode === 'reject') {
    const orderId = process.argv[3];
    if (!/^[a-f0-9-]{36}$/.test(orderId ?? '')) throw new Error('Cần ID đơn UUID thật sau lệnh customer; không gõ dấu < >');
    const phone = process.env.D2C_MERCHANT_PHONE ?? '0900000001';
    const password = process.env.D2C_MERCHANT_PASSWORD;
    if (!password) throw new Error('Cần biến môi trường D2C_MERCHANT_PASSWORD');
    const session = await request('/auth/login', 'POST', { phone, password, role: 'MERCHANT' });
    const action = mode === 'reject' ? 'reject' : 'accept';
    const result = await request(`/orders/${orderId}/${action}`, 'POST',
      action === 'reject' ? { reason: 'Hết món khách đã chọn' } : undefined, session.token);
    console.log(`Đã ${action === 'reject' ? 'từ chối' : 'xác nhận'} đơn ${result.id} (${result.status}). Kiểm tra thông báo trên Pixel 8 vai trò khách.`);
  } else {
    throw new Error('Dùng: node backend/test-fcm-flow.mjs merchant | customer UUID_DON | reject UUID_DON');
  }
} catch (error) {
  console.error(error instanceof Error ? error.message : 'Lỗi thử FCM');
  process.exitCode = 1;
}
