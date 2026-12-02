import { ApiError } from './merchant.ts';

export function parseBirthday(body: Record<string, unknown>): string | null {
  const birthday = body.birthday;
  if (birthday === null) return null;
  if (typeof birthday !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(birthday) ||
      Number.isNaN(Date.parse(`${birthday}T00:00:00Z`)) ||
      new Date(`${birthday}T00:00:00Z`).toISOString().slice(0, 10) !== birthday ||
      birthday < '1900-01-01' ||
      birthday > new Date(Date.now() + 7 * 60 * 60 * 1000).toISOString().slice(0, 10)) {
    throw new ApiError(400, 'Ngày sinh không hợp lệ');
  }
  return birthday;
}

export function parsePasswordChange(body: Record<string, unknown>) {
  const { currentPassword, newPassword } = body;
  if (typeof currentPassword !== 'string' || !currentPassword || currentPassword.length > 256 ||
      typeof newPassword !== 'string' || newPassword.length < 8 || newPassword.length > 72 ||
      currentPassword === newPassword) {
    throw new ApiError(400, 'Mật khẩu mới phải khác mật khẩu cũ và dài 8–72 ký tự');
  }
  return { currentPassword, newPassword };
}
