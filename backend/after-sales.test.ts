import assert from 'node:assert/strict';
import { test } from 'node:test';
import { currentSelection, parseReview } from './after-sales.ts';

test('reviews accept 1–5 stars and reject invalid input', () => {
  assert.deepEqual(parseReview({ rating: 5, comment: '  Rất ngon  ' }), { rating: 5, comment: 'Rất ngon' });
  assert.throws(() => parseReview({ rating: 0 }), { status: 400 });
  assert.throws(() => parseReview({ rating: 4.5 }), { status: 400 });
  assert.throws(() => parseReview({ rating: 3, comment: 'x'.repeat(501) }), { status: 400 });
});

test('reorder uses current option prices and reports removed selections', () => {
  const options = [
    { kind: 'size', id: 'large', name: 'Tô lớn', extra_price: 12000 },
    { kind: 'topping', id: 'cha', name: 'Thêm chả', extra_price: 9000 }
  ];
  assert.deepEqual(currentSelection([{ id: 'large', extraPrice: 10000 }, { id: 'cha', extraPrice: 8000 }],
    options, 'Bún riêu'), {
    size: { id: 'large', name: 'Tô lớn', extraPrice: 12000 },
    toppings: [{ id: 'cha', name: 'Thêm chả', extraPrice: 9000 }]
  });
  assert.throws(() => currentSelection([{ id: 'regular' }], options, 'Bún riêu'),
    /Bún riêu không còn: regular/);
});
