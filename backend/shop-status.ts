import { ApiError } from './merchant.ts';

export type ShopStatus = { manual_status: 'OPEN' | 'BUSY' | 'CLOSED'; busy_until: Date | null };
export type ShopHours = { isOpen: boolean; openTime: string | null; closeTime: string | null };

export function shopClock(now: Date) {
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
  }).formatToParts(now).map(part => [part.type, part.value]));
  const date = `${parts.year}-${parts.month}-${parts.day}`;
  return { date, weekday: new Date(`${date}T00:00:00Z`).getUTCDay(), time: `${parts.hour}:${parts.minute}` };
}

export function parseShopHours(body: Record<string, unknown>) {
  const { isOpen, openTime, closeTime } = body;
  if (typeof isOpen !== 'boolean') throw new ApiError(400, 'Cần chọn mở cửa hoặc nghỉ');
  if (!isOpen) return { isOpen: false, openTime: null, closeTime: null };
  const validTime = (value: unknown) => typeof value === 'string' && /^([01]\d|2[0-3]):[0-5]\d$/.test(value);
  if (!validTime(openTime) || !validTime(closeTime) || (openTime as string) >= (closeTime as string)) {
    throw new ApiError(400, 'Giờ mở/đóng phải theo HH:mm và giờ đóng sau giờ mở');
  }
  // shortcut: overnight opening hours need two daily entries, one on each side of midnight.
  return { isOpen: true, openTime: openTime as string, closeTime: closeTime as string };
}

export function parseSchedule(body: Record<string, unknown>) {
  if (!Number.isInteger(body.weekday) || (body.weekday as number) < 0 || (body.weekday as number) > 6) {
    throw new ApiError(400, 'Thứ trong tuần phải từ 0 (Chủ nhật) đến 6 (Thứ bảy)');
  }
  return { weekday: body.weekday as number, ...parseShopHours(body) };
}

export function parseOverride(body: Record<string, unknown>) {
  const date = body.date;
  if (typeof date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(date) ||
      Number.isNaN(Date.parse(`${date}T00:00:00Z`)) ||
      new Date(`${date}T00:00:00Z`).toISOString().slice(0, 10) !== date) {
    throw new ApiError(400, 'Ngày tùy chỉnh phải theo YYYY-MM-DD');
  }
  return { date, ...parseShopHours(body) };
}

export function parseShopStatus(body: Record<string, unknown>, now = new Date()) {
  const { status, minutes } = body;
  if (status === 'OPEN' || status === 'CLOSED') return { status, busyUntil: null };
  if (status === 'BUSY' && [15, 30, 60, 1440].includes(minutes as number)) {
    return { status, busyUntil: new Date(now.getTime() + (minutes as number) * 60000) };
  }
  throw new ApiError(400, 'Trạng thái quán hoặc thời gian bận không hợp lệ');
}

export function getShopStatus(shop: ShopStatus, now = new Date(), hours: ShopHours | null = null) {
  if (shop.manual_status === 'BUSY' && shop.busy_until && shop.busy_until > now) {
    return { status: 'BUSY', busyUntil: shop.busy_until.toISOString() };
  }
  if (shop.manual_status === 'CLOSED') return { status: 'CLOSED', busyUntil: null };
  if (hours) {
    const time = shopClock(now).time;
    if (!hours.isOpen || !hours.openTime || !hours.closeTime ||
        time < hours.openTime || time >= hours.closeTime) {
      return { status: 'CLOSED', busyUntil: null };
    }
  }
  return { status: 'OPEN', busyUntil: null };
}
