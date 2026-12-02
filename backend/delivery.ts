import { createHash, timingSafeEqual } from 'node:crypto';
import { ApiError } from './merchant.ts';

const next: Record<string, string> = {
  SEARCHING_DRIVER: 'DRIVER_ASSIGNED',
  DRIVER_ASSIGNED: 'DRIVER_ARRIVED',
  DRIVER_ARRIVED: 'PICKED_UP',
  PICKED_UP: 'DELIVERING',
  DELIVERING: 'COMPLETED',
};

export function nextDeliveryStatus(current: string, incoming: string) {
  if (next[current] !== incoming) throw new ApiError(409, 'Trạng thái giao hàng không đúng thứ tự');
  return incoming;
}

export function nextDemoDeliveryStatus(current: string) {
  const status = next[current];
  if (!status) throw new ApiError(409, 'Đơn không còn bước giao hàng giả lập');
  return status;
}

export function parsePartnerEvent(body: Record<string, unknown>) {
  const { eventId, orderId, status, driverName, driverPhone, plate } = body;
  if (typeof eventId !== 'string' || !/^[A-Za-z0-9_-]{1,80}$/.test(eventId) ||
      typeof orderId !== 'string' || !/^[a-f0-9-]{36}$/.test(orderId) ||
      typeof status !== 'string' || !Object.values(next).includes(status)) {
    throw new ApiError(400, 'Sự kiện vận chuyển không hợp lệ');
  }
  if (status === 'DRIVER_ASSIGNED' &&
      (typeof driverName !== 'string' || !driverName.trim() || driverName.length > 80 ||
       typeof driverPhone !== 'string' || !/^\+?\d{9,15}$/.test(driverPhone) ||
       typeof plate !== 'string' || !/^[A-Za-z0-9 .-]{5,20}$/.test(plate))) {
    throw new ApiError(400, 'Thiếu thông tin tài xế');
  }
  return { eventId, orderId, status,
    driverName: status === 'DRIVER_ASSIGNED' ? (driverName as string).trim() : null,
    driverPhone: status === 'DRIVER_ASSIGNED' ? driverPhone as string : null,
    plate: status === 'DRIVER_ASSIGNED' ? plate as string : null };
}

export function verifyPartnerSecret(given: unknown, expected: string) {
  if (typeof given !== 'string' || !given) throw new ApiError(401, 'Thiếu khóa webhook');
  const digest = (value: string) => createHash('sha256').update(value).digest();
  if (!timingSafeEqual(digest(given), digest(expected))) throw new ApiError(401, 'Khóa webhook không hợp lệ');
}

export function parseAhamoveEvent(body: Record<string, unknown>) {
  const id = body._id;
  const status = body.status;
  const subStatus = body.sub_status ?? '';
  if (typeof id !== 'string' || !/^[A-Za-z0-9_-]{1,80}$/.test(id) ||
      typeof status !== 'string' || !status || status.length > 40 ||
      typeof subStatus !== 'string' || subStatus.length > 40) {
    throw new ApiError(400, 'Callback AhaMove không hợp lệ');
  }
  const path = body.path;
  if (path !== undefined && !Array.isArray(path)) throw new ApiError(400, 'Callback AhaMove không hợp lệ');
  const dropoffStatuses = (path ?? []).slice(1).map((point: unknown) =>
    point && typeof point === 'object' && 'status' in point && typeof point.status === 'string'
      ? point.status : '').filter(Boolean);
  const driverName = typeof body.supplier_name === 'string' && body.supplier_name.trim().length <= 80
    ? body.supplier_name.trim() || null : null;
  const driverPhone = typeof body.supplier_id === 'string' && /^(?:0\d{9}|84\d{9})$/.test(body.supplier_id)
    ? body.supplier_id : null;
  return { id, partnerOrderId: id.replace(/-\d+$/, ''), status, subStatus, dropoffStatuses,
    driverName, driverPhone };
}
