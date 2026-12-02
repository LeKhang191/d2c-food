import { ApiError } from './merchant.ts';

const MAX_WALLET_BALANCE = 100_000_000;
const MAX_TOPUP_AMOUNT = 10_000_000;

export function parseTopupAmount(body: Record<string, unknown>) {
  const { amount } = body;
  if (typeof amount !== 'number' || !Number.isInteger(amount) || amount < 10_000 || amount > MAX_TOPUP_AMOUNT) {
    throw new ApiError(400, 'Số tiền nạp phải từ 10.000đ đến 10.000.000đ');
  }
  return amount;
}

export function nextWalletBalance(current: number, delta: number) {
  const next = current + delta;
  if (!Number.isSafeInteger(next) || next < 0) {
    throw new ApiError(409, 'Số dư ví ảo không đủ để thanh toán đơn này');
  }
  if (next > MAX_WALLET_BALANCE) {
    throw new ApiError(400, 'Số dư ví ảo vượt giới hạn 100.000.000đ');
  }
  return next;
}
