import assert from 'node:assert/strict';
import { test } from 'node:test';
import { parseCategory, parseItem, parseItemUpdate, parsePickupAddress } from './menu-admin.ts';

const item = { categoryId: 'mon-chinh', name: 'Bún mới', description: 'Thử', price: 35000,
  sizes: [{ name: 'Tô thường', extraPrice: 0 }], toppings: [{ name: 'Chả', extraPrice: 8000 }] };

test('new menu entries require a category, one size, and valid VND option prices', () => {
  assert.equal(parseCategory({ name: '  Đồ uống  ' }), 'Đồ uống');
  assert.equal(parseItem(item).sizes[0].extraPrice, 0);
  assert.equal(parseItem({ ...item, maxToppings: 1 }).maxToppings, 1);
  assert.throws(() => parseItem({ ...item, sizes: [] }), { status: 400 });
  assert.throws(() => parseItem({ ...item, toppings: [{ name: 'Chả', extraPrice: -1 }] }), { status: 400 });
  assert.throws(() => parseItem({ ...item, price: 12.5 }), { status: 400 });
  assert.throws(() => parseItem({ ...item, maxToppings: 11 }), { status: 400 });
});

test('merchant pickup address can be edited but cannot be empty', () => {
  assert.equal(parsePickupAddress({ address: '  1 Nguyễn Huệ, Phường Bến Nghé, Quận 1, Hồ Chí Minh  ' }),
    '1 Nguyễn Huệ, Phường Bến Nghé, Quận 1, Hồ Chí Minh');
  assert.throws(() => parsePickupAddress({ address: 'quá ngắn' }), { status: 400 });
});

test('item edits preserve price-only requests and reject invalid fields', () => {
  assert.deepEqual(parseItemUpdate({ price: 39000 }),
    { categoryId: null, name: null, description: null, price: 39000, imageUrl: undefined, maxToppings: null,
      sizes: undefined, toppings: undefined });
  assert.deepEqual(parseItemUpdate({ name: '  Bún mới ', description: ' Ngon ' }),
    { categoryId: null, name: 'Bún mới', description: 'Ngon', price: null, imageUrl: undefined, maxToppings: null,
      sizes: undefined, toppings: undefined });
  assert.throws(() => parseItemUpdate({}), { status: 400 });
  assert.throws(() => parseItemUpdate({ name: '' }), { status: 400 });
  assert.throws(() => parseItemUpdate({ price: -1 }), { status: 400 });
  assert.throws(() => parseItemUpdate({ maxToppings: 11 }), { status: 400 });
});

test('item edits can change category, sizes and toppings while preserving option ids', () => {
  const patch = parseItemUpdate({
    categoryId: 'thuc-uong',
    sizes: [{ id: 'regular', name: '  Ly vừa ', extraPrice: 0 }, { name: 'Ly lớn', extraPrice: 5000 }],
    toppings: [{ id: 'thach', name: 'Thạch', extraPrice: 3000 }]
  });
  assert.equal(patch.categoryId, 'thuc-uong');
  assert.deepEqual(patch.sizes, [
    { id: 'regular', name: 'Ly vừa', extraPrice: 0 },
    { name: 'Ly lớn', extraPrice: 5000 }
  ]);
  assert.deepEqual(patch.toppings, [{ id: 'thach', name: 'Thạch', extraPrice: 3000 }]);
  assert.throws(() => parseItemUpdate({ sizes: [] }), { status: 400 });
  assert.throws(() => parseItemUpdate({ sizes: [
    { id: 'dup', name: 'A', extraPrice: 0 },
    { id: 'dup', name: 'B', extraPrice: 1000 }
  ] }), { status: 400 });
  assert.throws(() => parseItemUpdate({ categoryId: 'INVALID!' }), { status: 400 });
});

test('dish images accept HTTPS and can be removed without changing old orders', () => {
  assert.equal(parseItem({ ...item, imageUrl: 'https://example.com/bun.jpg' }).imageUrl,
    'https://example.com/bun.jpg');
  assert.equal(parseItemUpdate({ imageUrl: null }).imageUrl, null);
  assert.throws(() => parseItem({ ...item, imageUrl: 'http://example.com/bun.jpg' }), { status: 400 });
  assert.throws(() => parseItemUpdate({ imageUrl: 'https://user:pass@example.com/bun.jpg' }), { status: 400 });
});
