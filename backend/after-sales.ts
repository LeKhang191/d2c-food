import { ApiError } from './merchant.ts';

export function parseReview(body: Record<string, unknown>) {
  const { rating, comment = '' } = body;
  if (!Number.isInteger(rating) || (rating as number) < 1 || (rating as number) > 5 ||
      typeof comment !== 'string' || comment.length > 500) {
    throw new ApiError(400, 'Đánh giá cần 1–5 sao và nhận xét tối đa 500 ký tự');
  }
  return { rating: rating as number, comment: comment.trim() };
}

export type CurrentOption = { id: string; kind: string; name: string; extra_price: number };

export function currentSelection(snapshot: unknown, options: CurrentOption[], itemName: string) {
  if (!Array.isArray(snapshot) || snapshot.length === 0 ||
      snapshot.some(option => !option || typeof option.id !== 'string')) {
    throw new ApiError(409, `Tùy chọn cũ của ${itemName} không hợp lệ`);
  }
  const find = (choice: { id: string }, kind: string) => {
    const current = options.find(option => option.kind === kind && option.id === choice.id);
    if (!current) throw new ApiError(409, `Tùy chọn của ${itemName} không còn: ${choice.id}`);
    return { id: current.id, name: current.name, extraPrice: current.extra_price };
  };
  return { size: find(snapshot[0], 'size'),
    toppings: snapshot.slice(1).map(choice => find(choice, 'topping')) };
}
