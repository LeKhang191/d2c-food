const base = 'http://127.0.0.1:3000';
const login = await fetch(`${base}/auth/login`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ phone: '0900000001', password: 'BunDemo2026', role: 'MERCHANT' })
});
if (!login.ok) throw new Error(`Login HTTP ${login.status}`);
const { token } = await login.json();
const response = await fetch(`${base}/shop/orders`, { headers: { Authorization: `Bearer ${token}` } });
if (!response.ok) throw new Error(`Orders HTTP ${response.status}`);
const orders = await response.json();
const shape = value => Object.fromEntries(Object.entries(value ?? {}).map(([key, field]) =>
  [key, Array.isArray(field) ? 'array' : field === null ? 'null' : typeof field]));
console.log('Order count:', orders.length);
console.log('Order fields:', shape(orders[0]));
console.log('Item fields:', shape(orders[0]?.items?.[0]));
console.log('Option fields:', shape(orders[0]?.items?.[0]?.options?.[0]));
if (orders.length === 0) throw new Error('Không có đơn để kiểm tra');
const expectedOrder = { id: 'string', status: 'string', customerName: 'string',
  customerPhone: 'string', address: 'string', deliveryNote: 'string', total: 'number',
  createdAt: 'string', items: 'array' };
const expectedItem = { itemName: 'string', quantity: 'number', note: 'string', options: 'array' };
const expectedOption = { id: 'string', name: 'string', extraPrice: 'number' };
let mismatches = 0;
const check = (value, expected, path) => {
  const actual = shape(value);
  for (const [key, type] of Object.entries(expected)) {
    if (actual[key] !== type) {
      console.log(`${path}.${key}: expected ${type}, got ${actual[key] ?? 'missing'}`);
      mismatches++;
    }
  }
};
orders.forEach((order, i) => {
  check(order, expectedOrder, `order[${i}]`);
  if (!Array.isArray(order.items)) return;
  order.items.forEach((item, j) => {
    check(item, expectedItem, `order[${i}].items[${j}]`);
    if (!Array.isArray(item.options)) return;
    item.options.forEach((option, k) => check(option, expectedOption, `order[${i}].items[${j}].options[${k}]`));
  });
});
if (mismatches) process.exitCode = 1;
else console.log('Order contract OK');
