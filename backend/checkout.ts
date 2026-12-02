import { ApiError } from './merchant.ts';

export type OrderLine = { itemId: string; sizeId: string; toppingIds: string[]; quantity: number; note: string };

export function parseOrder(body: Record<string, unknown>) {
  const { shopId, quoteId, address, customerName, customerPhone, deliveryNote, voucherCode, expectedTotal, lines } = body;
  const paymentMethod = body.paymentMethod ?? 'COD';
  if (typeof shopId !== 'string' || !/^[a-z0-9-]+$/.test(shopId) ||
      typeof quoteId !== 'string' || !/^[a-f0-9-]{36}$/.test(quoteId) ||
      typeof address !== 'string' || address.trim().length < 10 || address.length > 200 ||
      typeof customerName !== 'string' || !customerName.trim() || customerName.length > 80 ||
      typeof customerPhone !== 'string' || !/^0\d{9}$/.test(customerPhone) ||
      (deliveryNote != null && (typeof deliveryNote !== 'string' || deliveryNote.length > 200)) ||
      typeof expectedTotal !== 'number' || !Number.isInteger(expectedTotal) || expectedTotal < 0 || expectedTotal > 2147483647 ||
      (paymentMethod !== 'COD' && paymentMethod !== 'PREPAID_DEMO' && paymentMethod !== 'WALLET') ||
      (voucherCode != null && (typeof voucherCode !== 'string' || !/^[A-Z0-9_-]{3,20}$/.test(voucherCode))) ||
      !Array.isArray(lines) || lines.length === 0 || lines.length > 30 || !lines.every(line =>
        line && typeof line === 'object' &&
        typeof line.itemId === 'string' && /^[a-z0-9-]+$/.test(line.itemId) &&
        typeof line.sizeId === 'string' && /^[a-z0-9-]+$/.test(line.sizeId) &&
        Array.isArray(line.toppingIds) && line.toppingIds.length <= 10 &&
        line.toppingIds.every((id: unknown) => typeof id === 'string' && /^[a-z0-9-]+$/.test(id)) &&
        new Set(line.toppingIds).size === line.toppingIds.length &&
        Number.isInteger(line.quantity) && line.quantity > 0 && line.quantity <= 99 &&
        typeof line.note === 'string' && line.note.length <= 200)) {
    throw new ApiError(400, 'Thông tin đặt đơn không hợp lệ');
  }
  return { shopId, quoteId, address: address.trim(), customerName: customerName.trim(), customerPhone, expectedTotal,
    paymentMethod: paymentMethod as 'COD' | 'PREPAID_DEMO' | 'WALLET',
    deliveryNote: (deliveryNote as string | undefined)?.trim() ?? '',
    voucherCode: voucherCode as string | undefined, lines: lines as OrderLine[] };
}

export function orderTotal(subtotal: number, discount: number, shippingFee: number) {
  const total = subtotal - discount + shippingFee;
  if (!Number.isSafeInteger(total) || total < 0 || total > 2147483647) throw new ApiError(400, 'Tổng tiền vượt giới hạn');
  return total;
}

export function nextOrderStatus(current: string, action: 'accept' | 'reject' | 'call-shipper') {
  if (action === 'accept' && current === 'PENDING') return 'PREPARING';
  if (action === 'reject' && (current === 'PENDING' || current === 'PREPARING')) return 'REJECTED';
  if (action === 'call-shipper' && current === 'PREPARING') return 'SEARCHING_DRIVER';
  throw new ApiError(409, 'Không thể đổi trạng thái đơn theo thao tác này');
}
