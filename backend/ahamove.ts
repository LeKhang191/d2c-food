import { decodeJwt } from 'jose';
import { ApiError } from './merchant.ts';

const base = 'https://partner-apistg.ahamove.com';
let cachedToken: { value: string; expiresAt: number } | undefined;
let renewing: Promise<string> | undefined;

export function ahamoveStagingEnabled() {
  return process.env.DELIVERY_PROVIDER === 'AHAMOVE_STAGING';
}

export function ahamoveConfig() {
  const key = process.env.AHAMOVE_API_KEY;
  const rawMobile = process.env.AHAMOVE_MOBILE ?? '';
  const mobile = rawMobile.startsWith('0') ? `84${rawMobile.slice(1)}` : rawMobile;
  const serviceId = process.env.AHAMOVE_SERVICE_ID ?? 'SGN-BIKE';
  if (!key || !/^84\d{9,10}$/.test(mobile) || !/^[A-Z0-9-]{3,40}$/.test(serviceId)) {
    throw new ApiError(503, 'AhaMove staging cần API key, số điện thoại và mã dịch vụ hợp lệ');
  }
  return { key, mobile, serviceId };
}

function validAddress(address: string) {
  if (address.split(',').filter(part => part.trim()).length < 4) {
    throw new ApiError(400, 'Địa chỉ AhaMove cần số nhà/đường, phường, quận và thành phố, ngăn bằng dấu phẩy');
  }
  return address;
}

async function call(path: string, body: unknown, token?: string) {
  let response: Response;
  try {
    response = await fetch(`${base}${path}`, {
      method: 'POST', signal: AbortSignal.timeout(8_000),
      headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      body: JSON.stringify(body)
    });
  } catch { throw new ApiError(502, 'Không kết nối được AhaMove staging'); }
  if (!response.ok) {
    const body = await response.json().catch(() => null) as
      { code?: unknown; error?: { code?: unknown } | string } | null;
    const rawCode = body?.code ?? (typeof body?.error === 'object' ? body.error?.code : body?.error);
    const code = typeof rawCode === 'string' && /^[A-Z][A-Z0-9_]{2,50}$/.test(rawCode)
      ? ` (${rawCode})` : '';
    throw new ApiError(502, `AhaMove staging ${path} trả HTTP ${response.status}${code}`);
  }
  try { return await response.json() as unknown; }
  catch { throw new ApiError(502, 'AhaMove staging trả dữ liệu không hợp lệ'); }
}

async function authToken() {
  if (cachedToken && cachedToken.expiresAt > Date.now() + 60_000) return cachedToken.value;
  if (renewing) return renewing;
  renewing = (async () => {
    const { key, mobile } = ahamoveConfig();
    const result = await call('/v3/accounts/token', { mobile, api_key: key }) as { token?: unknown };
    if (typeof result?.token !== 'string') throw new ApiError(502, 'AhaMove staging không trả token');
    let expiresAt = Date.now() + 30 * 60_000;
    try {
      const exp = decodeJwt(result.token).exp;
      if (exp) expiresAt = exp * 1000;
    } catch { /* use a short cache if AhaMove changes token format */ }
    cachedToken = { value: result.token, expiresAt };
    return result.token;
  })();
  try { return await renewing; } finally { renewing = undefined; }
}

async function authorized(path: string, body: unknown) {
  try { return await call(path, body, await authToken()); }
  catch (error) {
    if (!(error instanceof ApiError) || !/\bHTTP 401\b/.test(error.message)) throw error;
    cachedToken = undefined;
    return call(path, body, await authToken());
  }
}

export function estimatePayload(pickup: { address: string; name: string; mobile: string },
  dropoffAddress: string, serviceId: string, cod = 0) {
  return { order_time: 0,
    path: [{ address: validAddress(pickup.address), name: pickup.name, mobile: pickup.mobile },
      { address: validAddress(dropoffAddress), name: 'Khách D2C Food', mobile: pickup.mobile, cod }],
    services: [{ _id: serviceId, requests: [] }], payment_method: 'CASH' };
}

export async function estimateAhamove(pickup: { address: string; name: string; mobile: string },
  dropoffAddress: string, foodAmount: number, prepaid = false) {
  const { serviceId } = ahamoveConfig();
  if (!prepaid && (!Number.isSafeInteger(foodAmount) || foodAmount < 0 || foodAmount > 2147483647)) {
    throw new ApiError(400, 'Tiền món để báo giá AhaMove không hợp lệ');
  }
  if (prepaid) {
    const result = await authorized('/v3/orders/estimates',
      estimatePayload(pickup, dropoffAddress, serviceId, 0));
    const quote = Array.isArray(result) ? result.find(entry => entry?.service_id === serviceId) : null;
    const fee = quote?.data?.total_fee;
    if (!Number.isSafeInteger(fee) || fee < 0 || fee > 2147483647) {
      throw new ApiError(502, 'AhaMove staging không trả phí hợp lệ');
    }
    return { fee, serviceId, quotedCod: 0 };
  }
  let fee = 0;
  for (let attempt = 0; attempt < 3; attempt++) {
    const cod = foodAmount + fee;
    if (cod > 2147483647) throw new ApiError(400, 'Tổng COD vượt giới hạn');
    const result = await authorized('/v3/orders/estimates',
      estimatePayload(pickup, dropoffAddress, serviceId, cod));
    const quote = Array.isArray(result) ? result.find(entry => entry?.service_id === serviceId) : null;
    const nextFee = quote?.data?.total_fee;
    if (!Number.isSafeInteger(nextFee) || nextFee < 0 || nextFee > 2147483647) {
      throw new ApiError(502, 'AhaMove staging không trả phí hợp lệ');
    }
    if (nextFee === fee) return { fee, serviceId, quotedCod: cod };
    fee = nextFee;
  }
  throw new ApiError(502, 'Phí AhaMove thay đổi theo COD; hãy thử báo giá lại');
}

export function createPayload(order: { id: string; pickupAddress: string; pickupName: string;
  pickupPhone: string; address: string; customerName: string; customerPhone: string;
  deliveryNote: string; cod: number; itemValue: number; serviceId: string }) {
  if (!/^[A-Z0-9-]{3,40}$/.test(order.serviceId) || !Number.isSafeInteger(order.cod) ||
      order.cod < 0 || !Number.isSafeInteger(order.itemValue) || order.itemValue < 0) {
    throw new ApiError(400, 'Thông tin tạo đơn AhaMove không hợp lệ');
  }
  return { order_time: 0,
    path: [{ address: validAddress(order.pickupAddress), name: order.pickupName, mobile: order.pickupPhone },
      { address: validAddress(order.address), name: order.customerName, mobile: order.customerPhone,
        cod: order.cod, item_value: order.itemValue, tracking_number: order.id,
        remarks: order.deliveryNote }],
    service_id: order.serviceId, requests: [], payment_method: 'CASH' };
}

export async function createAhamoveOrder(order: Parameters<typeof createPayload>[0]) {
  ahamoveConfig();
  const result = await authorized('/v3/orders', createPayload(order)) as { order_id?: unknown; status?: unknown };
  if (typeof result?.order_id !== 'string' || !/^[A-Za-z0-9_-]{1,80}$/.test(result.order_id) ||
      result.status !== 'ASSIGNING') throw new ApiError(502, 'AhaMove staging trả đơn không hợp lệ; kiểm tra portal trước khi thử lại');
  return result.order_id;
}

export function ahamoveStatus(status: string, subStatus: string, dropoffStatuses: string[]) {
  if (status === 'ASSIGNING' || status === 'IDLE') return 'SEARCHING_DRIVER';
  if (status === 'ACCEPTED') return subStatus === 'ARRIVED' ? 'DRIVER_ARRIVED' : 'DRIVER_ASSIGNED';
  if (status === 'IN PROCESS') return subStatus === 'COMPLETING' ? 'DELIVERING' : 'PICKED_UP';
  if (status === 'COMPLETED' && dropoffStatuses.includes('COMPLETED')) return 'COMPLETED';
  if (status === 'CANCELLED' || status === 'RETURNED' ||
      (status === 'COMPLETED' && dropoffStatuses.includes('FAILED'))) return 'DELIVERY_FAILED';
  return null;
}
