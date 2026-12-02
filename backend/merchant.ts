import type { IncomingMessage } from 'node:http';
import { randomBytes, scrypt, timingSafeEqual } from 'node:crypto';
import { promisify } from 'node:util';
import { SignJWT, jwtVerify } from 'jose';

const deriveKey = promisify(scrypt);
const secret = randomBytes(32);
const issuer = 'd2c-food-api';
const audience = 'd2c-food-app';
export type UserRole = 'CUSTOMER' | 'MERCHANT';

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export async function readObject(request: IncomingMessage, maxBytes = 4096): Promise<Record<string, unknown>> {
  const chunks: Buffer[] = [];
  let length = 0;
  for await (const chunk of request) {
    length += chunk.length;
    if (length > maxBytes) throw new ApiError(413, 'Dữ liệu quá lớn');
    chunks.push(chunk);
  }
  let value;
  try {
    value = JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    throw new ApiError(400, 'JSON không hợp lệ');
  }
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new ApiError(400, 'Cần một đối tượng JSON');
  return value;
}

export async function passwordMatches(password: string, stored: string) {
  const [salt, hash] = stored.split(':');
  const key = await deriveKey(password, salt, 64) as Buffer;
  const expected = Buffer.from(hash, 'hex');
  return expected.length === key.length && timingSafeEqual(key, expected);
}

export function parseRegistration(body: Record<string, unknown>) {
  const { phone, password, name, role, shopName, shopAddress } = body;
  if (typeof phone !== 'string' || !/^0[0-9]{9}$/.test(phone) ||
      typeof password !== 'string' || password.length < 8 || password.length > 72 ||
      typeof name !== 'string' || name.trim().length < 1 || name.trim().length > 80 ||
      (role !== 'CUSTOMER' && role !== 'MERCHANT')) {
    throw new ApiError(400, 'Thông tin đăng ký không hợp lệ');
  }
  if (role === 'MERCHANT' && (typeof shopName !== 'string' || shopName.trim().length < 1 ||
      shopName.trim().length > 80 || typeof shopAddress !== 'string' ||
      shopAddress.trim().length < 10 || shopAddress.trim().length > 200)) {
    throw new ApiError(400, 'Cần tên quán và địa chỉ lấy hàng hợp lệ');
  }
  return { phone, password, name: name.trim(), role: role as UserRole,
    shopName: role === 'MERCHANT' ? (shopName as string).trim() : null,
    shopAddress: role === 'MERCHANT' ? (shopAddress as string).trim() : null };
}

export async function hashPassword(password: string) {
  const salt = randomBytes(16).toString('hex');
  const hash = await deriveKey(password, salt, 64) as Buffer;
  return `${salt}:${hash.toString('hex')}`;
}

export function issueToken(userId: string, role: UserRole = 'MERCHANT') {
  return new SignJWT({ role }).setProtectedHeader({ alg: 'HS256' })
    .setSubject(userId).setIssuer(issuer).setAudience(audience).setIssuedAt()
    .setExpirationTime('8h').sign(secret);
}

async function verifySession(authorization: string | undefined) {
  const token = authorization?.match(/^Bearer ([^ ]+)$/i)?.[1];
  if (!token) throw new ApiError(401, 'Cần đăng nhập');
  try {
    const { payload } = await jwtVerify(token, secret, { algorithms: ['HS256'], issuer, audience });
    if ((payload.role === 'CUSTOMER' || payload.role === 'MERCHANT') && payload.sub) {
      return { userId: payload.sub, role: payload.role };
    }
  } catch {
    throw new ApiError(401, 'Phiên đăng nhập không hợp lệ');
  }
  throw new ApiError(401, 'Phiên đăng nhập không hợp lệ');
}

async function requireRole(authorization: string | undefined, role: UserRole) {
  const session = await verifySession(authorization);
  if (session.role === role) return session.userId;
  throw new ApiError(403, role === 'MERCHANT' ? 'Cần quyền chủ quán' : 'Cần quyền khách hàng');
}

export const requireUser = async (authorization?: string) => (await verifySession(authorization)).userId;
export const requireMerchant = (authorization?: string) => requireRole(authorization, 'MERCHANT');
export const requireCustomer = (authorization?: string) => requireRole(authorization, 'CUSTOMER');
