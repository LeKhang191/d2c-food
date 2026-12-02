import { ApiError } from './merchant.ts';

type NewOption = { name: string; extraPrice: number };
export type EditableOption = { id?: string; name: string; extraPrice: number };

function validEditableOptions(items: unknown): items is EditableOption[] {
  if (!Array.isArray(items) || items.length > 10) return false;
  const seenIds = new Set<string>();
  return items.every(option => {
    if (!option || typeof option !== 'object') return false;
    const { id, name, extraPrice } = option as Record<string, unknown>;
    if (id !== undefined && id !== null && id !== '') {
      if (typeof id !== 'string' || !/^[a-z0-9-]+$/.test(id) || seenIds.has(id)) return false;
      seenIds.add(id);
    }
    return typeof name === 'string' && name.trim().length > 0 && name.trim().length <= 60 &&
      typeof extraPrice === 'number' && Number.isInteger(extraPrice) &&
      extraPrice >= 0 && extraPrice <= 2147483647;
  });
}

function parseImageUrl(value: unknown): string | null {
  if (value === undefined || value === null || value === '') return null;
  if (typeof value !== 'string' || value.length > 500) throw new ApiError(400, 'URL ảnh phải là HTTPS hợp lệ');
  try {
    const url = new URL(value);
    if (url.protocol === 'https:' && url.hostname && !url.username && !url.password) return url.href;
  } catch { /* invalid URL */ }
  throw new ApiError(400, 'URL ảnh phải là HTTPS hợp lệ');
}

export function parseCategory(body: Record<string, unknown>) {
  const name = typeof body.name === 'string' ? body.name.trim() : '';
  if (!name || name.length > 80) throw new ApiError(400, 'Tên nhóm phải có 1–80 ký tự');
  return name;
}

export function parsePickupAddress(body: Record<string, unknown>) {
  const address = typeof body.address === 'string' ? body.address.trim() : '';
  if (address.length < 10 || address.length > 200) {
    throw new ApiError(400, 'Địa chỉ lấy hàng phải có 10–200 ký tự');
  }
  return address;
}

export function parseItem(body: Record<string, unknown>) {
  const { categoryId, price, sizes, toppings } = body;
  const maxToppings = body.maxToppings ?? (Array.isArray(toppings) ? toppings.length : 0);
  const name = typeof body.name === 'string' ? body.name.trim() : '';
  const description = typeof body.description === 'string' ? body.description.trim() : '';
  const validOptions = (items: unknown): items is NewOption[] =>
    Array.isArray(items) && items.length <= 10 && items.every(option =>
      option && typeof option === 'object' &&
      typeof option.name === 'string' && option.name.trim().length > 0 && option.name.trim().length <= 60 &&
      typeof option.extraPrice === 'number' && Number.isInteger(option.extraPrice) &&
      option.extraPrice >= 0 && option.extraPrice <= 2147483647);
  if (typeof categoryId !== 'string' || !/^[a-z0-9-]+$/.test(categoryId) ||
      !name || name.length > 80 || typeof body.description !== 'string' || description.length > 500 ||
      typeof price !== 'number' || !Number.isInteger(price) || price < 0 || price > 2147483647 ||
      !validOptions(sizes) || sizes.length === 0 || !validOptions(toppings) ||
      !Number.isInteger(maxToppings) || (maxToppings as number) < 0 ||
      (maxToppings as number) > 10) {
    throw new ApiError(400, 'Thông tin món hoặc tùy chọn không hợp lệ');
  }
  return { categoryId, name, description, price, imageUrl: parseImageUrl(body.imageUrl),
    maxToppings: maxToppings as number,
    sizes: sizes.map(option => ({ name: option.name.trim(), extraPrice: option.extraPrice })),
    toppings: toppings.map(option => ({ name: option.name.trim(), extraPrice: option.extraPrice })) };
}

export function parseItemUpdate(body: Record<string, unknown>) {
  const { categoryId, name, description, price, imageUrl, maxToppings, sizes, toppings } = body;
  if (categoryId === undefined && name === undefined && description === undefined && price === undefined &&
      imageUrl === undefined && maxToppings === undefined && sizes === undefined && toppings === undefined) {
    throw new ApiError(400, 'Chưa có thông tin món cần sửa');
  }
  if (categoryId !== undefined && (typeof categoryId !== 'string' || !/^[a-z0-9-]+$/.test(categoryId)) ||
      name !== undefined && (typeof name !== 'string' || !name.trim() || name.trim().length > 80) ||
      description !== undefined && (typeof description !== 'string' || description.trim().length > 500) ||
      price !== undefined && (typeof price !== 'number' || !Number.isInteger(price) || price < 0 || price > 2147483647) ||
      maxToppings !== undefined && (typeof maxToppings !== 'number' || !Number.isInteger(maxToppings) ||
        maxToppings < 0 || maxToppings > 10) ||
      sizes !== undefined && (!validEditableOptions(sizes) || sizes.length === 0) ||
      toppings !== undefined && !validEditableOptions(toppings)) {
    throw new ApiError(400, 'Thông tin món cần sửa không hợp lệ');
  }
  const normalize = (items: EditableOption[]) => items.map(option => ({
    ...(option.id ? { id: option.id } : {}),
    name: option.name.trim(),
    extraPrice: option.extraPrice
  }));
  return {
    categoryId: categoryId === undefined ? null : categoryId as string,
    name: name === undefined ? null : (name as string).trim(),
    description: description === undefined ? null : (description as string).trim(),
    price: price === undefined ? null : price as number,
    imageUrl: imageUrl === undefined ? undefined : parseImageUrl(imageUrl),
    maxToppings: maxToppings === undefined ? null : maxToppings as number,
    sizes: sizes === undefined ? undefined : normalize(sizes as EditableOption[]),
    toppings: toppings === undefined ? undefined : normalize(toppings as EditableOption[])
  };
}
