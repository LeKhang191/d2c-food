import { ApiError } from './merchant.ts';

export type Voucher = {
  code: string;
  type: 'PERCENT' | 'FIXED';
  value: number;
  minOrder: number;
  startsOn: string;
  expiresOn: string;
  maxUses: number;
  usedCount: number;
};

const validDate = (value: unknown): value is string =>
  typeof value === 'string' && /^(?!0000)\d{4}-\d{2}-\d{2}$/.test(value) &&
  !Number.isNaN(Date.parse(value)) && new Date(value).toISOString().slice(0, 10) === value;

export function parseVoucher(value: Record<string, unknown>): Omit<Voucher, 'usedCount'> {
  const { code, type, value: amount, minOrder, startsOn, expiresOn, maxUses } = value;
  if (typeof code !== 'string' || !/^[A-Z0-9_-]{3,20}$/.test(code) ||
      (type !== 'PERCENT' && type !== 'FIXED') ||
      typeof amount !== 'number' || !Number.isInteger(amount) || amount <= 0 || amount > (type === 'PERCENT' ? 100 : 2147483647) ||
      typeof minOrder !== 'number' || !Number.isInteger(minOrder) || minOrder < 0 || minOrder > 2147483647 ||
      !validDate(startsOn) || !validDate(expiresOn) || expiresOn < startsOn ||
      typeof maxUses !== 'number' || !Number.isInteger(maxUses) || maxUses <= 0 || maxUses > 2147483647) {
    throw new ApiError(400, 'Voucher không hợp lệ');
  }
  return { code, type, value: amount, minOrder, startsOn, expiresOn, maxUses };
}

export function validateVoucher(voucher: Voucher | undefined, subtotal: number, today: string) {
  if (!voucher) throw new ApiError(404, 'Không tìm thấy mã giảm giá của quán');
  if (today < voucher.startsOn) throw new ApiError(400, 'Mã giảm giá chưa bắt đầu');
  if (today > voucher.expiresOn) throw new ApiError(400, 'Mã giảm giá đã hết hạn');
  if (subtotal < voucher.minOrder) throw new ApiError(400, 'Chưa đủ giá trị đơn tối thiểu');
  if (voucher.usedCount >= voucher.maxUses) throw new ApiError(400, 'Mã giảm giá đã hết lượt');
  return voucher.type === 'PERCENT'
    ? Math.floor(subtotal * voucher.value / 100)
    : Math.min(voucher.value, subtotal);
}
