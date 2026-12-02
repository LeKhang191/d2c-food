import { createServer } from 'node:http';
import type { ServerResponse } from 'node:http';
import { createHash, randomUUID } from 'node:crypto';
import postgres from 'postgres';
import { ahamoveConfig, ahamoveStagingEnabled, ahamoveStatus,
  createAhamoveOrder, createPayload, estimateAhamove } from './ahamove.ts';
import { parseBirthday, parsePasswordChange } from './account.ts';
import { currentSelection, parseReview, type CurrentOption } from './after-sales.ts';
import { nextOrderStatus, orderTotal, parseOrder } from './checkout.ts';
import { nextDeliveryStatus, nextDemoDeliveryStatus, parseAhamoveEvent, parsePartnerEvent, verifyPartnerSecret } from './delivery.ts';
import { ApiError, hashPassword, issueToken, parseRegistration, passwordMatches, readObject, requireCustomer, requireMerchant, requireUser } from './merchant.ts';
import { parseCategory, parseItem, parseItemUpdate, parsePickupAddress, type EditableOption } from './menu-admin.ts';
import { parseDeviceToken, pushRecipients, sendPush } from './push.ts';
import { getShopStatus, parseOverride, parseSchedule, parseShopStatus, shopClock,
  type ShopHours, type ShopStatus } from './shop-status.ts';
import { parseVoucher, validateVoucher, type Voucher } from './voucher.ts';
import { nextWalletBalance, parseTopupAmount } from './wallet.ts';

const databaseUrl = process.env.DATABASE_URL;
if (!databaseUrl) throw new Error('Thiếu DATABASE_URL');
const sql = postgres(databaseUrl, { connect_timeout: 5 });
const menuQuery = new URL('./menu.sql', import.meta.url);
const partnerWebhookSecret = process.env.PARTNER_WEBHOOK_SECRET;
const ahamoveWebhookSecret = process.env.AHAMOVE_WEBHOOK_SECRET;
if (process.env.DELIVERY_PROVIDER && !['DEMO', 'AHAMOVE_STAGING'].includes(process.env.DELIVERY_PROVIDER)) {
  throw new Error('DELIVERY_PROVIDER phải là DEMO hoặc AHAMOVE_STAGING');
}
if (ahamoveStagingEnabled()) {
  ahamoveConfig();
  if (!ahamoveWebhookSecret || ahamoveWebhookSecret.length < 32) {
    throw new Error('AhaMove staging cần AHAMOVE_WEBHOOK_SECRET ít nhất 32 ký tự');
  }
}

async function effectiveShopStatus(shop: ShopStatus & { id: string }, now = new Date()) {
  const manual = getShopStatus(shop, now);
  if (manual.status !== 'OPEN') return manual;
  const clock = shopClock(now);
  const [override] = await sql`SELECT is_open AS "isOpen",
    to_char(open_time, 'HH24:MI') AS "openTime", to_char(close_time, 'HH24:MI') AS "closeTime"
    FROM shop_overrides WHERE shop_id = ${shop.id} AND date = ${clock.date}::date`;
  const [weekly] = override ? [] : await sql`SELECT is_open AS "isOpen",
    to_char(open_time, 'HH24:MI') AS "openTime", to_char(close_time, 'HH24:MI') AS "closeTime"
    FROM shop_schedules WHERE shop_id = ${shop.id} AND weekday = ${clock.weekday}`;
  return getShopStatus(shop, now, (override ?? weekly ?? null) as ShopHours | null);
}

function json(response: ServerResponse, status: number, body: unknown) {
  response.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
  response.end(JSON.stringify(body));
}

async function notifyOrder(orderId: string, status: string) {
  if (process.env.FCM_ENABLED !== 'true') return;
  const [order] = await sql`SELECT o.customer_id, o.reject_reason, s.owner_id FROM orders o
    JOIN shops s ON s.id = o.shop_id WHERE o.id = ${orderId}`;
  if (!order?.owner_id) return;
  for (const userId of pushRecipients(status, order.customer_id, order.owner_id)) {
    const devices = await sql`SELECT token FROM device_tokens WHERE user_id = ${userId}
      AND updated_at > now() - interval '30 days' ORDER BY updated_at DESC LIMIT 20`;
    const results = await Promise.allSettled(devices.map(async device => {
      const reason = status === 'REJECTED' && userId === order.customer_id
        ? order.reject_reason : undefined;
      const result = await sendPush(device.token, userId, orderId, status, reason);
      if (result === 'unregistered') {
        await sql`DELETE FROM device_tokens WHERE token = ${device.token} AND user_id = ${userId}`;
      }
      return result;
    }));
    const sent = results.filter(result => result.status === 'fulfilled' && result.value === 'sent').length;
    const removed = results.filter(result => result.status === 'fulfilled' && result.value === 'unregistered').length;
    console.info(`FCM ${status}: sent=${sent} removed=${removed} eligible=${devices.length}`);
    for (const result of results) if (result.status === 'rejected') {
      console.error('FCM send failed:', result.reason instanceof Error ? result.reason.message : 'unknown error');
    }
  }
}

function scheduleOrderPush(orderId: string, status: string) {
  // shortcut: in-process send after commit; add an outbox before production delivery guarantees are required.
  void notifyOrder(orderId, status).catch(error =>
    console.error('FCM send failed:', error instanceof Error ? error.message : 'unknown error'));
}

async function applyAhamoveEvents(partnerOrderId: string) {
  const events = await sql`SELECT event_hash, status, sub_status, dropoff_statuses,
    driver_name, driver_phone FROM ahamove_webhook_events
    WHERE partner_order_id = ${partnerOrderId} AND processed_at IS NULL
    ORDER BY received_at, event_hash`;
  for (const event of events) {
    const changed = await sql.begin(async tx => {
      const [pending] = await tx`SELECT event_hash FROM ahamove_webhook_events
        WHERE event_hash = ${event.event_hash} AND processed_at IS NULL FOR UPDATE`;
      if (!pending) return null;
      const [order] = await tx`SELECT o.id, o.status FROM orders o JOIN deliveries d ON d.order_id = o.id
        WHERE d.partner = 'AHAMOVE_STAGING' AND d.partner_order_id = ${partnerOrderId} FOR UPDATE OF o`;
      if (!order) return null; // callback arrived before dispatch committed; retry after dispatch
      const target = ahamoveStatus(event.status, event.sub_status, event.dropoff_statuses);
      const statuses = ['SEARCHING_DRIVER', 'DRIVER_ASSIGNED', 'DRIVER_ARRIVED',
        'PICKED_UP', 'DELIVERING', 'COMPLETED'];
      const current = statuses.indexOf(order.status);
      const goal = target ? statuses.indexOf(target) : -1;
      const steps = order.status === 'DELIVERY_FAILED' || order.status === 'COMPLETED' ? []
        : target === 'DELIVERY_FAILED' ? ['DELIVERY_FAILED']
          : goal > current ? statuses.slice(current + 1, goal + 1) : [];
      for (const status of steps) {
        await tx`UPDATE orders SET status = ${status} WHERE id = ${order.id}`;
        await tx`UPDATE deliveries SET status = ${status},
          driver_name = COALESCE(${event.driver_name}, driver_name),
          driver_phone = COALESCE(${event.driver_phone}, driver_phone)
          WHERE order_id = ${order.id}`;
        await tx`INSERT INTO order_events (order_id, status) VALUES (${order.id}, ${status})`;
      }
      if (!steps.length && (event.driver_name || event.driver_phone) &&
          order.status !== 'COMPLETED' && order.status !== 'DELIVERY_FAILED') {
        await tx`UPDATE deliveries SET driver_name = COALESCE(${event.driver_name}, driver_name),
          driver_phone = COALESCE(${event.driver_phone}, driver_phone) WHERE order_id = ${order.id}`;
      }
      await tx`UPDATE ahamove_webhook_events SET processed_at = now()
        WHERE event_hash = ${event.event_hash}`;
      return steps.length ? { id: order.id, status: steps.at(-1)! } : null;
    });
    if (changed) scheduleOrderPush(changed.id, changed.status);
  }
}

const server = createServer(async (request, response) => {
  const path = request.url?.split('?')[0] ?? '';
  try {
    if (request.method === 'POST' && path === '/auth/register') {
      const input = parseRegistration(await readObject(request));
      const id = randomUUID();
      const passwordHash = await hashPassword(input.password);
      const shopId = input.role === 'MERCHANT' ? randomUUID() : null;
      await sql.begin(async tx => {
        const [created] = await tx`
          INSERT INTO users (id, phone, password_hash, role, name)
          VALUES (${id}, ${input.phone}, ${passwordHash}, ${input.role}, ${input.name})
          ON CONFLICT (phone) DO NOTHING RETURNING id`;
        if (!created) throw new ApiError(409, 'Số điện thoại đã được đăng ký');
        if (shopId) await tx`
          INSERT INTO shops (id, owner_id, name, address)
          VALUES (${shopId}, ${id}, ${input.shopName}, ${input.shopAddress})`;
      });
      return json(response, 201, { token: await issueToken(id, input.role), userId: id, role: input.role, shopId });
    }
    if (request.method === 'POST' && path === '/auth/login') {
      const { phone, password, role } = await readObject(request);
      if (typeof phone !== 'string' || typeof password !== 'string' || !password || password.length > 256 ||
          (role !== undefined && role !== 'CUSTOMER' && role !== 'MERCHANT')) {
        throw new ApiError(400, 'Số điện thoại hoặc mật khẩu không hợp lệ');
      }
      const [user] = await sql`
        SELECT u.id, u.password_hash, u.role, s.id AS shop_id
        FROM users u LEFT JOIN shops s ON s.owner_id = u.id
        WHERE u.phone = ${phone} ORDER BY s.id LIMIT 1`;
      if (!user || (role !== undefined && role !== user.role) ||
          !await passwordMatches(password, user.password_hash)) {
        throw new ApiError(401, 'Sai số điện thoại hoặc mật khẩu');
      }
      return json(response, 200, { token: await issueToken(user.id, user.role), userId: user.id,
        role: user.role, shopId: user.shop_id });
    }
    if (path === '/me' && request.method === 'GET') {
      const userId = await requireUser(request.headers.authorization);
      const [profile] = await sql`SELECT phone, name, to_char(birthday, 'YYYY-MM-DD') AS birthday,
        wallet_balance AS "walletBalance" FROM users WHERE id = ${userId}`;
      return profile ? json(response, 200, profile) : json(response, 404, { error: 'Không tìm thấy tài khoản' });
    }
    if (path === '/wallet' && request.method === 'GET') {
      const userId = await requireCustomer(request.headers.authorization);
      const [user] = await sql`SELECT wallet_balance AS balance FROM users WHERE id = ${userId}`;
      if (!user) throw new ApiError(404, 'Không tìm thấy tài khoản');
      const transactions = await sql`SELECT id, order_id AS "orderId", type, amount,
        balance_after AS "balanceAfter", note, created_at AS "createdAt"
        FROM wallet_transactions WHERE user_id = ${userId} ORDER BY created_at DESC LIMIT 30`;
      return json(response, 200, { balance: user.balance, transactions });
    }
    if (path === '/wallet/topup' && request.method === 'POST') {
      const userId = await requireCustomer(request.headers.authorization);
      const amount = parseTopupAmount(await readObject(request));
      const updated = await sql.begin(async tx => {
        const [user] = await tx`SELECT wallet_balance FROM users WHERE id = ${userId} FOR UPDATE`;
        if (!user) throw new ApiError(404, 'Không tìm thấy tài khoản');
        const balance = nextWalletBalance(user.wallet_balance as number, amount);
        await tx`UPDATE users SET wallet_balance = ${balance} WHERE id = ${userId}`;
        const txId = randomUUID();
        const [entry] = await tx`INSERT INTO wallet_transactions (id, user_id, type, amount, balance_after, note)
          VALUES (${txId}, ${userId}, 'TOPUP', ${amount}, ${balance}, 'Nạp tiền ví ảo')
          RETURNING id, order_id AS "orderId", type, amount, balance_after AS "balanceAfter", note, created_at AS "createdAt"`;
        return { balance, transaction: entry };
      });
      return json(response, 200, updated);
    }
    if (path === '/me' && request.method === 'PATCH') {
      const userId = await requireUser(request.headers.authorization);
      const birthday = parseBirthday(await readObject(request));
      const [profile] = await sql`UPDATE users SET birthday = ${birthday}::date
        WHERE id = ${userId}
        RETURNING phone, name, to_char(birthday, 'YYYY-MM-DD') AS birthday`;
      return profile ? json(response, 200, profile) : json(response, 404, { error: 'Không tìm thấy tài khoản' });
    }
    if (path === '/auth/change-password' && request.method === 'POST') {
      const userId = await requireUser(request.headers.authorization);
      const { currentPassword, newPassword } = parsePasswordChange(await readObject(request));
      const [user] = await sql`SELECT password_hash FROM users WHERE id = ${userId}`;
      if (!user || !await passwordMatches(currentPassword, user.password_hash)) {
        throw new ApiError(400, 'Mật khẩu hiện tại không đúng');
      }
      const replacement = await hashPassword(newPassword);
      const [updated] = await sql`UPDATE users SET password_hash = ${replacement}
        WHERE id = ${userId} AND password_hash = ${user.password_hash} RETURNING id`;
      if (!updated) throw new ApiError(409, 'Mật khẩu đã thay đổi, hãy thử lại');
      return json(response, 200, { ok: true });
    }
    if (path === '/devices' && request.method === 'POST') {
      const userId = await requireUser(request.headers.authorization);
      const token = parseDeviceToken(await readObject(request));
      await sql`INSERT INTO device_tokens (token, user_id) VALUES (${token}, ${userId})
        ON CONFLICT (token) DO UPDATE SET user_id = ${userId}, updated_at = now()`;
      return json(response, 200, { ok: true });
    }
    if (path === '/devices/unregister' && request.method === 'POST') {
      const userId = await requireUser(request.headers.authorization);
      const token = parseDeviceToken(await readObject(request));
      await sql`DELETE FROM device_tokens WHERE token = ${token} AND user_id = ${userId}`;
      return json(response, 200, { ok: true });
    }
    const itemRoute = /^\/shop\/items\/([a-z0-9-]+)$/.exec(path);
    const categoryRoute = /^\/shop\/categories\/([a-z0-9-]+)$/.exec(path);
    if (request.method === 'PATCH' && itemRoute) {
      const userId = await requireMerchant(request.headers.authorization);
      const patch = parseItemUpdate(await readObject(request, 16_384));
      const updated = await sql.begin(async tx => {
        const [existing] = await tx`
          SELECT i.id, c.shop_id FROM menu_items i
          JOIN menu_categories c ON c.id = i.category_id
          JOIN shops s ON s.id = c.shop_id
          WHERE i.id = ${itemRoute[1]} AND i.active AND c.active AND s.owner_id = ${userId}
          FOR UPDATE OF i`;
        if (!existing) throw new ApiError(404, 'Không tìm thấy món trong quán của bạn');
        if (patch.categoryId) {
          const [targetCat] = await tx`
            SELECT id FROM menu_categories
            WHERE id = ${patch.categoryId} AND shop_id = ${existing.shop_id} AND active`;
          if (!targetCat) throw new ApiError(404, 'Không tìm thấy nhóm món trong quán của bạn');
        }
        const [item] = await tx`
          UPDATE menu_items SET
            category_id = COALESCE(${patch.categoryId}, category_id),
            name = COALESCE(${patch.name}, name),
            description = COALESCE(${patch.description}, description),
            price = COALESCE(${patch.price}, price),
            image_url = CASE WHEN ${patch.imageUrl === undefined} THEN image_url ELSE ${patch.imageUrl ?? null} END,
            max_toppings = COALESCE(${patch.maxToppings}, max_toppings)
          WHERE id = ${existing.id}
          RETURNING id, category_id AS "categoryId", name, description, price,
            image_url AS "imageUrl", max_toppings AS "maxToppings"`;
        const syncOptions = async (kind: 'size' | 'topping', options: EditableOption[] | undefined) => {
          if (options === undefined) return;
          const current = await tx`SELECT id FROM menu_options WHERE item_id = ${existing.id} AND kind = ${kind}`;
          const existingIds = new Set(current.map(row => row.id as string));
          const keptIds: string[] = [];
          for (const [index, option] of options.entries()) {
            const optionId = option.id && existingIds.has(option.id) ? option.id : randomUUID();
            keptIds.push(optionId);
            await tx`
              INSERT INTO menu_options (item_id, kind, id, name, extra_price, position)
              VALUES (${existing.id}, ${kind}, ${optionId}, ${option.name}, ${option.extraPrice}, ${index + 1})
              ON CONFLICT (item_id, kind, id) DO UPDATE
                SET name = EXCLUDED.name, extra_price = EXCLUDED.extra_price, position = EXCLUDED.position`;
          }
          if (keptIds.length === 0) {
            await tx`DELETE FROM menu_options WHERE item_id = ${existing.id} AND kind = ${kind}`;
          } else {
            await tx`DELETE FROM menu_options WHERE item_id = ${existing.id} AND kind = ${kind}
              AND NOT (id = ANY(${keptIds}))`;
          }
        };
        await syncOptions('size', patch.sizes);
        await syncOptions('topping', patch.toppings);
        const [cat] = await tx`SELECT name FROM menu_categories WHERE id = ${item.categoryId}`;
        const opts = await tx`SELECT id, kind, name, extra_price AS "extraPrice"
          FROM menu_options WHERE item_id = ${existing.id} ORDER BY position, id`;
        return {
          ...item,
          category: cat?.name ?? '',
          sizes: opts.filter(o => o.kind === 'size').map(({ id, name, extraPrice }) => ({ id, name, extraPrice })),
          toppings: opts.filter(o => o.kind === 'topping').map(({ id, name, extraPrice }) => ({ id, name, extraPrice }))
        };
      });
      return json(response, 200, updated);
    }
    if (request.method === 'DELETE' && itemRoute) {
      const userId = await requireMerchant(request.headers.authorization);
      const [item] = await sql`
        UPDATE menu_items i SET active = false
        FROM menu_categories c JOIN shops s ON s.id = c.shop_id
        WHERE i.id = ${itemRoute[1]} AND i.category_id = c.id AND i.active AND s.owner_id = ${userId}
        RETURNING i.id`;
      if (!item) throw new ApiError(404, 'Không tìm thấy món trong quán của bạn');
      return json(response, 200, item);
    }
    if (categoryRoute && request.method === 'PATCH') {
      const userId = await requireMerchant(request.headers.authorization);
      const name = parseCategory(await readObject(request));
      const updated = await sql.begin(async tx => {
        const [existing] = await tx`
          SELECT c.id, c.shop_id FROM menu_categories c JOIN shops s ON s.id = c.shop_id
          WHERE c.id = ${categoryRoute[1]} AND c.active AND s.owner_id = ${userId} FOR UPDATE OF c`;
        if (!existing) throw new ApiError(404, 'Không tìm thấy nhóm món trong quán của bạn');
        const [conflict] = await tx`
          SELECT id FROM menu_categories
          WHERE shop_id = ${existing.shop_id} AND name = ${name} AND active AND id <> ${existing.id}`;
        if (conflict) throw new ApiError(409, 'Nhóm món đã tồn tại');
        const [saved] = await tx`
          UPDATE menu_categories SET name = ${name} WHERE id = ${existing.id}
          RETURNING id, name,
            (SELECT count(*)::int FROM menu_items i WHERE i.category_id = menu_categories.id AND i.active) AS "itemCount"`;
        return saved;
      });
      return json(response, 200, updated);
    }
    if (categoryRoute && request.method === 'DELETE') {
      const userId = await requireMerchant(request.headers.authorization);
      const deleted = await sql.begin(async tx => {
        const [existing] = await tx`
          SELECT c.id FROM menu_categories c JOIN shops s ON s.id = c.shop_id
          WHERE c.id = ${categoryRoute[1]} AND c.active AND s.owner_id = ${userId} FOR UPDATE OF c`;
        if (!existing) throw new ApiError(404, 'Không tìm thấy nhóm món trong quán của bạn');
        const [activeItem] = await tx`
          SELECT id FROM menu_items WHERE category_id = ${existing.id} AND active LIMIT 1`;
        if (activeItem) throw new ApiError(409, 'Nhóm vẫn còn món; hãy xóa hoặc chuyển món sang nhóm khác trước');
        const [saved] = await tx`UPDATE menu_categories SET active = false WHERE id = ${existing.id} RETURNING id`;
        return saved;
      });
      return json(response, 200, deleted);
    }
    if (path === '/shop/categories' && request.method === 'GET') {
      const userId = await requireMerchant(request.headers.authorization);
      return json(response, 200, await sql`
        SELECT c.id, c.name,
          (SELECT count(*)::int FROM menu_items i WHERE i.category_id = c.id AND i.active) AS "itemCount"
        FROM menu_categories c JOIN shops s ON s.id = c.shop_id
        WHERE s.owner_id = ${userId} AND c.active ORDER BY c.position, c.id`);
    }
    if (path === '/shop/categories' && request.method === 'POST') {
      const userId = await requireMerchant(request.headers.authorization);
      const name = parseCategory(await readObject(request));
      const [shop] = await sql`SELECT id FROM shops WHERE owner_id = ${userId} ORDER BY id LIMIT 1`;
      if (!shop) throw new ApiError(403, 'Tài khoản chưa có quán');
      const [category] = await sql`
        INSERT INTO menu_categories (id, shop_id, name, position)
        VALUES (${randomUUID()}, ${shop.id}, ${name},
          (SELECT COALESCE(MAX(position), 0) + 1 FROM menu_categories WHERE shop_id = ${shop.id}))
        ON CONFLICT (shop_id, name) WHERE active DO NOTHING RETURNING id, name, 0 AS "itemCount"`;
      if (!category) throw new ApiError(409, 'Nhóm món đã tồn tại');
      return json(response, 201, category);
    }
    if (path === '/shop/pickup' && (request.method === 'GET' || request.method === 'PUT')) {
      const userId = await requireMerchant(request.headers.authorization);
      if (request.method === 'GET') {
        const [shop] = await sql`SELECT address FROM shops WHERE owner_id = ${userId} ORDER BY id LIMIT 1`;
        if (!shop) throw new ApiError(404, 'Tài khoản chưa có quán');
        return json(response, 200, { address: shop.address ?? '' });
      }
      const address = parsePickupAddress(await readObject(request));
      const [shop] = await sql`UPDATE shops SET address = ${address} WHERE owner_id = ${userId}
        RETURNING address`;
      if (!shop) throw new ApiError(404, 'Tài khoản chưa có quán');
      return json(response, 200, { address: shop.address });
    }
    if (path === '/shop/items' && request.method === 'POST') {
      const userId = await requireMerchant(request.headers.authorization);
      const item = parseItem(await readObject(request, 16_384));
      const created = await sql.begin(async tx => {
        const [dish] = await tx`
          INSERT INTO menu_items (id, category_id, name, description, price, image_url, max_toppings, position)
          SELECT ${randomUUID()}, c.id, ${item.name}, ${item.description}, ${item.price}, ${item.imageUrl},
            ${item.maxToppings},
            (SELECT COALESCE(MAX(position), 0) + 1 FROM menu_items WHERE category_id = c.id)
          FROM menu_categories c JOIN shops s ON s.id = c.shop_id
          WHERE c.id = ${item.categoryId} AND c.active AND s.owner_id = ${userId}
          RETURNING id, category_id AS "categoryId", name, description, price,
            image_url AS "imageUrl", max_toppings AS "maxToppings"`;
        if (!dish) throw new ApiError(404, 'Không tìm thấy nhóm món trong quán của bạn');
        const createdSizes: Array<{ id: string; name: string; extraPrice: number }> = [];
        const createdToppings: Array<{ id: string; name: string; extraPrice: number }> = [];
        for (const [kind, options, bucket] of [
          ['size', item.sizes, createdSizes],
          ['topping', item.toppings, createdToppings]
        ] as const) {
          for (const [index, option] of options.entries()) {
            const optionId = randomUUID();
            await tx`
              INSERT INTO menu_options (item_id, kind, id, name, extra_price, position)
              VALUES (${dish.id}, ${kind}, ${optionId}, ${option.name}, ${option.extraPrice}, ${index + 1})`;
            bucket.push({ id: optionId, name: option.name, extraPrice: option.extraPrice });
          }
        }
        return { ...dish, sizes: createdSizes, toppings: createdToppings };
      });
      return json(response, 201, created);
    }
    if (path === '/shop/status' && request.method === 'PUT') {
      const userId = await requireMerchant(request.headers.authorization);
      const status = parseShopStatus(await readObject(request));
      const [shop] = await sql`
        UPDATE shops SET manual_status = ${status.status}, busy_until = ${status.busyUntil}
        WHERE owner_id = ${userId} RETURNING id, manual_status, busy_until`;
      if (!shop) throw new ApiError(403, 'Tài khoản chưa có quán');
      return json(response, 200, await effectiveShopStatus(shop as ShopStatus & { id: string }));
    }
    if (path === '/shop/schedule' && (request.method === 'GET' || request.method === 'PUT')) {
      const userId = await requireMerchant(request.headers.authorization);
      const [shop] = await sql`SELECT id FROM shops WHERE owner_id = ${userId} ORDER BY id LIMIT 1`;
      if (!shop) throw new ApiError(403, 'Tài khoản chưa có quán');
      if (request.method === 'GET') return json(response, 200, await sql`
        SELECT weekday, is_open AS "isOpen", to_char(open_time, 'HH24:MI') AS "openTime",
          to_char(close_time, 'HH24:MI') AS "closeTime"
        FROM shop_schedules WHERE shop_id = ${shop.id} ORDER BY weekday`);
      const hours = parseSchedule(await readObject(request));
      await sql`INSERT INTO shop_schedules (shop_id, weekday, is_open, open_time, close_time)
        VALUES (${shop.id}, ${hours.weekday}, ${hours.isOpen}, ${hours.openTime}::time, ${hours.closeTime}::time)
        ON CONFLICT (shop_id, weekday) DO UPDATE SET is_open = EXCLUDED.is_open,
          open_time = EXCLUDED.open_time, close_time = EXCLUDED.close_time`;
      return json(response, 200, hours);
    }
    if (path === '/shop/overrides' && (request.method === 'GET' || request.method === 'PUT')) {
      const userId = await requireMerchant(request.headers.authorization);
      const [shop] = await sql`SELECT id FROM shops WHERE owner_id = ${userId} ORDER BY id LIMIT 1`;
      if (!shop) throw new ApiError(403, 'Tài khoản chưa có quán');
      if (request.method === 'GET') return json(response, 200, await sql`
        SELECT date::text, is_open AS "isOpen", to_char(open_time, 'HH24:MI') AS "openTime",
          to_char(close_time, 'HH24:MI') AS "closeTime"
        FROM shop_overrides WHERE shop_id = ${shop.id} AND date >= ${shopClock(new Date()).date}::date
        ORDER BY date LIMIT 50`);
      const hours = parseOverride(await readObject(request));
      await sql`INSERT INTO shop_overrides (shop_id, date, is_open, open_time, close_time)
        VALUES (${shop.id}, ${hours.date}::date, ${hours.isOpen}, ${hours.openTime}::time, ${hours.closeTime}::time)
        ON CONFLICT (shop_id, date) DO UPDATE SET is_open = EXCLUDED.is_open,
          open_time = EXCLUDED.open_time, close_time = EXCLUDED.close_time`;
      return json(response, 200, hours);
    }
    const overrideDelete = /^\/shop\/overrides\/(\d{4}-\d{2}-\d{2})$/.exec(path);
    if (overrideDelete && request.method === 'DELETE') {
      const userId = await requireMerchant(request.headers.authorization);
      const date = parseOverride({ date: overrideDelete[1], isOpen: false }).date;
      const [deleted] = await sql`DELETE FROM shop_overrides o USING shops s
        WHERE o.shop_id = s.id AND s.owner_id = ${userId} AND o.date = ${date}::date
        RETURNING o.date::text`;
      if (!deleted) throw new ApiError(404, 'Không tìm thấy ngày tùy chỉnh của quán');
      return json(response, 200, { date });
    }
    if (path === '/shop/vouchers' && request.method === 'GET') {
      const userId = await requireMerchant(request.headers.authorization);
      return json(response, 200, await sql`
        SELECT v.code, v.type, v.value, v.min_order AS "minOrder",
               v.starts_on::text AS "startsOn", v.expires_on::text AS "expiresOn",
               v.max_uses AS "maxUses", v.used_count AS "usedCount"
        FROM vouchers v JOIN shops s ON s.id = v.shop_id
        WHERE s.owner_id = ${userId} AND v.active ORDER BY v.id DESC`);
    }
    if (path === '/shop/vouchers' && request.method === 'POST') {
      const userId = await requireMerchant(request.headers.authorization);
      const voucher = parseVoucher(await readObject(request));
      const [shop] = await sql`SELECT id FROM shops WHERE owner_id = ${userId} ORDER BY id LIMIT 1`;
      if (!shop) throw new ApiError(403, 'Tài khoản chưa có quán');
      const [created] = await sql`
        INSERT INTO vouchers (shop_id, code, type, value, min_order, starts_on, expires_on, max_uses)
        VALUES (${shop.id}, ${voucher.code}, ${voucher.type}, ${voucher.value}, ${voucher.minOrder},
                ${voucher.startsOn}, ${voucher.expiresOn}, ${voucher.maxUses})
        ON CONFLICT (shop_id, code) DO NOTHING RETURNING code`;
      if (!created) throw new ApiError(409, 'Mã giảm giá đã tồn tại');
      return json(response, 201, { ...voucher, usedCount: 0 });
    }
    const voucherRoute = /^\/shop\/vouchers\/([A-Z0-9_-]{3,20})$/.exec(path);
    if (voucherRoute && request.method === 'PATCH') {
      const userId = await requireMerchant(request.headers.authorization);
      const voucher = parseVoucher(await readObject(request));
      if (voucher.code !== voucherRoute[1]) throw new ApiError(400, 'Không thể đổi mã voucher');
      const [updated] = await sql`
        UPDATE vouchers v SET type = ${voucher.type}, value = ${voucher.value},
          min_order = ${voucher.minOrder}, starts_on = ${voucher.startsOn}::date,
          expires_on = ${voucher.expiresOn}::date, max_uses = ${voucher.maxUses}
        FROM shops s WHERE v.shop_id = s.id AND s.owner_id = ${userId}
          AND v.code = ${voucherRoute[1]} AND v.active AND v.used_count <= ${voucher.maxUses}
        RETURNING v.used_count AS "usedCount"`;
      if (!updated) {
        const [existing] = await sql`SELECT v.id FROM vouchers v JOIN shops s ON s.id = v.shop_id
          WHERE s.owner_id = ${userId} AND v.code = ${voucherRoute[1]} AND v.active`;
        throw existing ? new ApiError(409, 'Số lượt tối đa thấp hơn số lượt đã dùng')
          : new ApiError(404, 'Không tìm thấy voucher của quán bạn');
      }
      return json(response, 200, { ...voucher, usedCount: updated.usedCount });
    }
    if (voucherRoute && request.method === 'DELETE') {
      const userId = await requireMerchant(request.headers.authorization);
      const [deleted] = await sql`UPDATE vouchers v SET active = false FROM shops s
        WHERE v.shop_id = s.id AND s.owner_id = ${userId} AND v.code = ${voucherRoute[1]} AND v.active
        RETURNING v.code`;
      if (!deleted) throw new ApiError(404, 'Không tìm thấy voucher của quán bạn');
      return json(response, 200, deleted);
    }
    if (path === '/vouchers/validate' && request.method === 'POST') {
      const { shopId, code, subtotal } = await readObject(request);
      if (typeof shopId !== 'string' || !/^[a-z0-9-]+$/.test(shopId) ||
          typeof code !== 'string' || !/^[A-Z0-9_-]{3,20}$/.test(code) ||
          typeof subtotal !== 'number' || !Number.isSafeInteger(subtotal) || subtotal < 0 || subtotal > 2147483647) {
        throw new ApiError(400, 'Thông tin kiểm tra voucher không hợp lệ');
      }
      const [voucher] = await sql`
        SELECT code, type, value, min_order AS "minOrder", starts_on::text AS "startsOn",
               expires_on::text AS "expiresOn", max_uses AS "maxUses", used_count AS "usedCount"
        FROM vouchers WHERE shop_id = ${shopId} AND code = ${code} AND active`;
      const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
      // shortcut: validation is a preview; recalculate subtotal and reserve a use in the order transaction when checkout exists.
      return json(response, 200, { discount: validateVoucher(voucher as Voucher | undefined, subtotal, today) });
    }
    if (path === '/quotes' && request.method === 'POST') {
      const { shopId, address, codSubtotal, prepaid } = await readObject(request);
      if (typeof shopId !== 'string' || !/^[a-z0-9-]+$/.test(shopId) ||
          typeof address !== 'string' || address.trim().length < 10 || address.length > 200 ||
          (prepaid !== undefined && typeof prepaid !== 'boolean')) {
        throw new ApiError(400, 'Địa chỉ nhận không hợp lệ');
      }
      const isPrepaid = prepaid === true;
      const [shop] = await sql`SELECT s.id, s.name, s.address, s.manual_status, s.busy_until,
        u.phone AS owner_phone FROM shops s LEFT JOIN users u ON u.id = s.owner_id WHERE s.id = ${shopId}`;
      if (!shop) throw new ApiError(404, 'Không tìm thấy quán');
      if ((await effectiveShopStatus(shop as ShopStatus & { id: string })).status !== 'OPEN') {
        throw new ApiError(409, 'Quán hiện không nhận đơn');
      }
      const quoteId = randomUUID();
      const partner = ahamoveStagingEnabled() ? 'AHAMOVE_STAGING' : 'DEMO';
      if (partner === 'AHAMOVE_STAGING' && !isPrepaid && (!Number.isSafeInteger(codSubtotal) ||
          (codSubtotal as number) < 0 || (codSubtotal as number) > 2147483647)) {
        throw new ApiError(400, 'Cần tiền món sau giảm để báo phí AhaMove');
      }
      const estimated = partner === 'AHAMOVE_STAGING'
        ? await estimateAhamove({ address: shop.address ?? '', name: shop.name,
          mobile: ahamoveConfig().mobile }, address.trim(), isPrepaid ? 0 : (codSubtotal as number), isPrepaid)
        : { fee: 20000, serviceId: null, quotedCod: isPrepaid ? 0 : null };
      const shippingFee = estimated.fee;
      const expiresAt = new Date(Date.now() + 10 * 60_000);
      await sql`INSERT INTO delivery_quotes (id, shop_id, address, fee, expires_at, partner, service_id, quoted_cod)
        VALUES (${quoteId}, ${shopId}, ${address.trim()}, ${shippingFee}, ${expiresAt},
          ${partner}, ${estimated.serviceId}, ${estimated.quotedCod})`;
      return json(response, 201, {
        quoteId, shippingFee, expiresAt, simulated: partner === 'DEMO'
      });
    }
    if (path === '/orders' && request.method === 'POST') {
      // Keep existing guest COD orders working; signed-in customers own their new orders.
      const customerId = request.headers.authorization ? await requireCustomer(request.headers.authorization) : null;
      const order = parseOrder(await readObject(request));
      const prepaidDemo = order.paymentMethod === 'PREPAID_DEMO';
      const walletOrder = order.paymentMethod === 'WALLET';
      if (prepaidDemo && (!customerId || process.env.DEMO_PREPAID_ENABLED !== 'true')) {
        throw new ApiError(403, 'Thanh toán trước giả lập chưa được bật cho tài khoản này');
      }
      if (walletOrder && !customerId) {
        throw new ApiError(401, 'Cần đăng nhập để thanh toán bằng ví ảo');
      }
      const result = await sql.begin(async tx => {
        const [quote] = await tx`SELECT * FROM delivery_quotes WHERE id = ${order.quoteId} FOR UPDATE`;
        if (!quote || quote.shop_id !== order.shopId || quote.address !== order.address ||
            quote.used || quote.expires_at <= new Date()) throw new ApiError(409, 'Báo giá đã hết hạn hoặc không khớp địa chỉ');
        const [shop] = await tx`SELECT id, manual_status, busy_until FROM shops WHERE id = ${order.shopId} FOR UPDATE`;
        if (!shop || (await effectiveShopStatus(shop as ShopStatus & { id: string })).status !== 'OPEN') {
          throw new ApiError(409, 'Quán hiện không nhận đơn');
        }
        let subtotal = 0;
        const items = [];
        for (const line of order.lines) {
          const [dish] = await tx`SELECT i.name, i.price, i.max_toppings FROM menu_items i
            JOIN menu_categories c ON c.id = i.category_id
            WHERE i.id = ${line.itemId} AND i.active AND c.active AND c.shop_id = ${order.shopId}`;
          if (!dish) throw new ApiError(400, `Món ${line.itemId} không còn trong thực đơn`);
          const options = await tx`SELECT kind, id, name, extra_price FROM menu_options WHERE item_id = ${line.itemId}`;
          const size = options.find(option => option.kind === 'size' && option.id === line.sizeId);
          const toppings = line.toppingIds.map(id => options.find(option => option.kind === 'topping' && option.id === id));
          if (!size || toppings.some(option => !option)) throw new ApiError(400, `Tùy chọn của ${dish.name} không còn`);
          if (line.toppingIds.length > dish.max_toppings) {
            throw new ApiError(400, `Món ${dish.name} chỉ cho chọn tối đa ${dish.max_toppings} topping`);
          }
          const selected = [size, ...toppings].map(option => ({ id: option!.id, name: option!.name, extraPrice: option!.extra_price }));
          subtotal += line.quantity * (dish.price + selected.reduce((sum, option) => sum + option.extraPrice, 0));
          if (!Number.isSafeInteger(subtotal) || subtotal > 2147483647) throw new ApiError(400, 'Tiền món vượt giới hạn');
          items.push({ ...line, name: dish.name, price: dish.price, options: selected });
        }
        let discount = 0;
        let voucherId: number | null = null;
        if (order.voucherCode) {
          const [voucher] = await tx`SELECT id, code, type, value, min_order AS "minOrder",
            starts_on::text AS "startsOn", expires_on::text AS "expiresOn", max_uses AS "maxUses",
            used_count AS "usedCount" FROM vouchers
            WHERE shop_id = ${order.shopId} AND code = ${order.voucherCode} AND active FOR UPDATE`;
          const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
          discount = validateVoucher(voucher as Voucher | undefined, subtotal, today);
          voucherId = voucher.id;
          await tx`UPDATE vouchers SET used_count = used_count + 1 WHERE id = ${voucherId}`;
        }
        const total = orderTotal(subtotal, discount, quote.fee);
        if (quote.partner === 'AHAMOVE_STAGING') {
          const expectedCod = order.paymentMethod === 'COD' ? total : 0;
          if (quote.quoted_cod !== expectedCod) {
            throw new ApiError(409, 'Báo giá AhaMove không khớp phương thức thanh toán hoặc tổng tiền; hãy báo giá lại');
          }
        }
        if (total !== order.expectedTotal) throw new ApiError(409, 'Giá món hoặc voucher đã đổi; hãy cập nhật giỏ và báo giá lại');
        const id = randomUUID();
        const paid = prepaidDemo || walletOrder;
        let walletBalance: number | null = null;
        if (walletOrder && customerId) {
          const [user] = await tx`SELECT wallet_balance FROM users WHERE id = ${customerId} FOR UPDATE`;
          if (!user) throw new ApiError(404, 'Không tìm thấy tài khoản');
          walletBalance = nextWalletBalance(user.wallet_balance as number, -total);
          await tx`UPDATE users SET wallet_balance = ${walletBalance} WHERE id = ${customerId}`;
        }
        await tx`INSERT INTO orders (id, shop_id, quote_id, status, customer_id, customer_name, customer_phone,
          address, delivery_note, voucher_id, subtotal, discount, shipping_fee, total, payment_method, paid)
          VALUES (${id}, ${order.shopId}, ${order.quoteId}, 'PENDING', ${customerId}, ${order.customerName},
            ${order.customerPhone}, ${order.address}, ${order.deliveryNote}, ${voucherId}, ${subtotal}, ${discount},
            ${quote.fee}, ${total}, ${order.paymentMethod}, ${paid})`;
        if (walletOrder && customerId && walletBalance !== null && total > 0) {
          await tx`INSERT INTO wallet_transactions (id, user_id, order_id, type, amount, balance_after, note)
            VALUES (${randomUUID()}, ${customerId}, ${id}, 'PAYMENT', ${total}, ${walletBalance},
              ${`Thanh toán đơn #${id.slice(0, 8)}`})`;
        }
        for (const item of items) {
          await tx`INSERT INTO order_items (order_id, item_id, item_name, unit_price, quantity, note, selected_options)
            VALUES (${id}, ${item.itemId}, ${item.name}, ${item.price}, ${item.quantity}, ${item.note},
              ${sql.json(item.options)})`;
        }
        await tx`UPDATE delivery_quotes SET used = true WHERE id = ${order.quoteId}`;
        await tx`INSERT INTO order_events (order_id, status) VALUES (${id}, 'PENDING')`;
        return { id, status: 'PENDING', subtotal, discount, shippingFee: quote.fee, total,
          paymentMethod: order.paymentMethod, paid, refunded: false, walletBalance };
      });
      scheduleOrderPush(result.id, result.status);
      return json(response, 201, result);
    }
    const orderAction = /^\/orders\/([a-f0-9-]{36})\/(accept|reject|call-shipper)$/.exec(path);
    if (orderAction && request.method === 'POST') {
      const userId = await requireMerchant(request.headers.authorization);
      let reason: string | null = null;
      if (orderAction[2] === 'reject') {
        const body = await readObject(request);
        reason = typeof body.reason === 'string' ? body.reason.trim() : '';
        if (!reason || reason.length > 200) throw new ApiError(400, 'Cần lý do từ chối từ 1 đến 200 ký tự');
      }
      const result = await sql.begin(async tx => {
        const [order] = await tx`SELECT o.id, o.status, o.voucher_id, o.customer_id, o.address, o.delivery_note,
          o.customer_name, o.customer_phone, o.total, o.subtotal, o.discount, o.shipping_fee,
          o.payment_method, o.paid,
          s.address AS pickup_address, s.name AS pickup_name, u.phone AS pickup_phone,
          q.partner AS quote_partner, q.service_id AS quote_service_id FROM orders o
          JOIN shops s ON s.id = o.shop_id JOIN users u ON u.id = s.owner_id
          JOIN delivery_quotes q ON q.id = o.quote_id
          WHERE o.id = ${orderAction[1]} AND s.owner_id = ${userId}
          FOR UPDATE OF o`;
        if (!order) throw new ApiError(404, 'Không tìm thấy đơn trong quán của bạn');
        const status = nextOrderStatus(order.status, orderAction[2] as 'accept' | 'reject' | 'call-shipper');
        if (status === 'SEARCHING_DRIVER') {
          if (!order.pickup_address) throw new ApiError(409, 'Quán chưa có địa chỉ lấy hàng');
          if (order.quote_partner === 'AHAMOVE_STAGING' && !ahamoveStagingEnabled()) {
            throw new ApiError(503, 'Báo giá AhaMove cần bật lại tích hợp staging trước khi gọi shipper');
          }
          const partnerRequest = { id: order.id, pickupAddress: order.pickup_address,
            pickupName: order.pickup_name,
            pickupPhone: order.quote_partner === 'AHAMOVE_STAGING'
              ? ahamoveConfig().mobile : order.pickup_phone,
            address: order.address, customerName: order.customer_name,
            customerPhone: order.customer_phone, deliveryNote: order.delivery_note,
            cod: order.paid ? 0 : order.total, itemValue: order.subtotal - order.discount,
            serviceId: order.quote_service_id };
          if (order.quote_partner === 'AHAMOVE_STAGING') {
            ahamoveConfig();
            createPayload(partnerRequest);
            const latest = await estimateAhamove({ address: order.pickup_address,
              name: order.pickup_name, mobile: partnerRequest.pickupPhone },
              order.address, order.subtotal - order.discount, Boolean(order.paid));
            if (latest.fee !== order.shipping_fee || latest.serviceId !== order.quote_service_id) {
              throw new ApiError(409, 'Phí AhaMove đã đổi; hãy từ chối đơn và yêu cầu khách đặt lại');
            }
            // Persist before the external call so a timeout cannot lead to a duplicate dispatch on retry.
            const [attempt] = await sql`INSERT INTO ahamove_dispatch_attempts (order_id)
              VALUES (${order.id}) ON CONFLICT DO NOTHING RETURNING order_id`;
            if (!attempt) throw new ApiError(409,
              'Đã gửi yêu cầu AhaMove trước đó; kiểm tra portal bằng mã đơn trước khi thử lại');
          }
          const partnerOrderId = order.quote_partner === 'AHAMOVE_STAGING'
            ? await createAhamoveOrder(partnerRequest)
            : `demo-${order.id}`;
          await tx`INSERT INTO deliveries (order_id, partner, partner_order_id,
            pickup_address, dropoff_address, cod_amount, delivery_note, status)
            VALUES (${order.id}, ${order.quote_partner}, ${partnerOrderId}, ${order.pickup_address},
              ${order.address}, ${order.paid ? 0 : order.total}, ${order.delivery_note}, ${status})`;
          if (order.quote_partner === 'AHAMOVE_STAGING') {
            await tx`UPDATE ahamove_dispatch_attempts SET partner_order_id = ${partnerOrderId},
              finished_at = now() WHERE order_id = ${order.id}`;
          }
        }
        const refunded = status === 'REJECTED' && Boolean(order.paid);
        let refundNote: string | null = null;
        if (refunded && order.payment_method === 'WALLET' && order.customer_id && order.total > 0) {
          const [customer] = await tx`SELECT wallet_balance FROM users WHERE id = ${order.customer_id} FOR UPDATE`;
          if (customer) {
            const nextBalance = nextWalletBalance(customer.wallet_balance as number, order.total as number);
            await tx`UPDATE users SET wallet_balance = ${nextBalance} WHERE id = ${order.customer_id}`;
            await tx`INSERT INTO wallet_transactions (id, user_id, order_id, type, amount, balance_after, note)
              VALUES (${randomUUID()}, ${order.customer_id}, ${order.id}, 'REFUND', ${order.total}, ${nextBalance},
                ${`Hoàn tiền đơn #${(order.id as string).slice(0, 8)} (${reason})`})`;
            refundNote = 'Đã hoàn tiền vào ví ảo của khách.';
          }
        } else if (refunded) {
          refundNote = 'Đã hoàn tiền (giả lập).';
        }
        await tx`UPDATE orders SET status = ${status}, reject_reason = ${reason},
          refunded = ${refunded}, refund_note = ${refundNote} WHERE id = ${order.id}`;
        if (status === 'REJECTED' && order.voucher_id) {
          await tx`UPDATE vouchers SET used_count = used_count - 1
            WHERE id = ${order.voucher_id} AND used_count > 0`;
        }
        await tx`INSERT INTO order_events (order_id, status) VALUES (${order.id}, ${status})`;
        return { id: order.id, status, rejectReason: reason, refunded, refundNote,
          simulated: (status === 'SEARCHING_DRIVER' && order.quote_partner === 'DEMO') ||
            (refunded && order.payment_method === 'PREPAID_DEMO') };
      });
      scheduleOrderPush(result.id, result.status);
      if (result.status === 'SEARCHING_DRIVER') {
        const [delivery] = await sql`SELECT partner_order_id FROM deliveries
          WHERE order_id = ${result.id} AND partner = 'AHAMOVE_STAGING'`;
        if (delivery) void applyAhamoveEvents(delivery.partner_order_id).catch(error =>
          console.error('AhaMove callback replay failed:', error instanceof Error ? error.message : 'unknown error'));
      }
      return json(response, 200, result);
    }
    const demoDelivery = /^\/orders\/([a-f0-9-]{36})\/demo-next$/.exec(path);
    if (demoDelivery && request.method === 'POST') {
      if (process.env.DEMO_DELIVERY_ENABLED !== 'true') throw new ApiError(404, 'Không tìm thấy đường dẫn');
      const userId = await requireMerchant(request.headers.authorization);
      const result = await sql.begin(async tx => {
        const [order] = await tx`SELECT o.id, o.status FROM orders o
          JOIN shops s ON s.id = o.shop_id
          JOIN deliveries d ON d.order_id = o.id
          WHERE o.id = ${demoDelivery[1]} AND s.owner_id = ${userId} AND d.partner = 'DEMO'
          FOR UPDATE OF o, d`;
        if (!order) throw new ApiError(404, 'Không tìm thấy đơn giao hàng giả lập của quán');
        const status = nextDemoDeliveryStatus(order.status);
        await tx`UPDATE deliveries SET status = ${status},
          driver_name = COALESCE(driver_name, ${status === 'DRIVER_ASSIGNED' ? 'Tài xế demo' : null}),
          driver_phone = COALESCE(driver_phone, ${status === 'DRIVER_ASSIGNED' ? '0900000003' : null}),
          plate = COALESCE(plate, ${status === 'DRIVER_ASSIGNED' ? '59A-12345' : null})
          WHERE order_id = ${order.id}`;
        await tx`UPDATE orders SET status = ${status} WHERE id = ${order.id}`;
        await tx`INSERT INTO order_events (order_id, status) VALUES (${order.id}, ${status})`;
        return { id: order.id, status, simulated: true };
      });
      scheduleOrderPush(result.id, result.status);
      return json(response, 200, result);
    }
    if (path === '/webhooks/ahamove' && request.method === 'POST') {
      if (!ahamoveWebhookSecret || ahamoveWebhookSecret.length < 32) {
        throw new ApiError(503, 'Webhook AhaMove chưa được cấu hình');
      }
      verifyPartnerSecret(request.headers['x-ahamove-webhook-secret'], ahamoveWebhookSecret);
      const event = parseAhamoveEvent(await readObject(request, 16_384));
      const hash = createHash('sha256').update(JSON.stringify(event)).digest('hex');
      const [inserted] = await sql`INSERT INTO ahamove_webhook_events
        (event_hash, partner_order_id, status, sub_status, dropoff_statuses, driver_name, driver_phone)
        VALUES (${hash}, ${event.partnerOrderId}, ${event.status}, ${event.subStatus},
          ${sql.json(event.dropoffStatuses)}, ${event.driverName}, ${event.driverPhone})
        ON CONFLICT (event_hash) DO NOTHING RETURNING event_hash`;
      void applyAhamoveEvents(event.partnerOrderId).catch(error =>
        console.error('AhaMove callback processing failed:', error instanceof Error ? error.message : 'unknown error'));
      return json(response, 200, { received: true, duplicate: !inserted });
    }
    if (path === '/webhooks/partner' && request.method === 'POST') {
      if (!partnerWebhookSecret) throw new ApiError(503, 'Webhook demo chưa được cấu hình');
      verifyPartnerSecret(request.headers['x-partner-secret'], partnerWebhookSecret);
      const event = parsePartnerEvent(await readObject(request));
      const hash = createHash('sha256').update(JSON.stringify(event)).digest('hex');
      const result = await sql.begin(async tx => {
        const [order] = await tx`SELECT id, status FROM orders WHERE id = ${event.orderId} FOR UPDATE`;
        if (!order) throw new ApiError(404, 'Không tìm thấy đơn');
        const [previous] = await tx`SELECT order_id, status, partner_event_hash FROM order_events
          WHERE partner_event_id = ${event.eventId}`;
        if (previous) {
          if (previous.order_id !== event.orderId || previous.status !== event.status || previous.partner_event_hash !== hash) {
            throw new ApiError(409, 'Mã sự kiện đã được dùng cho nội dung khác');
          }
          return { id: order.id, status: order.status, duplicate: true };
        }
        const [delivery] = await tx`SELECT order_id FROM deliveries
          WHERE order_id = ${order.id} AND partner = 'DEMO' FOR UPDATE`;
        if (!delivery) throw new ApiError(409, 'Đơn chưa gọi shipper');
        nextDeliveryStatus(order.status, event.status);
        await tx`UPDATE deliveries SET status = ${event.status},
          driver_name = COALESCE(${event.driverName}, driver_name),
          driver_phone = COALESCE(${event.driverPhone}, driver_phone),
          plate = COALESCE(${event.plate}, plate) WHERE order_id = ${order.id}`;
        await tx`UPDATE orders SET status = ${event.status} WHERE id = ${order.id}`;
        await tx`INSERT INTO order_events (order_id, status, partner_event_id, partner_event_hash)
          VALUES (${order.id}, ${event.status}, ${event.eventId}, ${hash})`;
        return { id: order.id, status: event.status, duplicate: false };
      });
      if (!result.duplicate) scheduleOrderPush(result.id, result.status);
      return json(response, 200, result);
    }
    if (path === '/shop/orders' && request.method === 'GET') {
      const userId = await requireMerchant(request.headers.authorization);
      return json(response, 200, await sql`SELECT o.id, o.status, o.reject_reason AS "rejectReason",
        o.customer_name AS "customerName", o.customer_phone AS "customerPhone",
        o.address, o.delivery_note AS "deliveryNote",
        o.total, o.payment_method AS "paymentMethod", o.paid, o.refunded, o.refund_note AS "refundNote",
        o.created_at AS "createdAt",
        (SELECT MIN(e.at) FROM order_events e WHERE e.order_id = o.id AND e.status = 'SEARCHING_DRIVER')
          AS "deliveryStartedAt",
        d.driver_name AS "driverName", d.driver_phone AS "driverPhone", d.plate,
        COALESCE(d.partner, '') AS "deliveryPartner",
        COALESCE((SELECT jsonb_agg(
          jsonb_build_object('itemName', i.item_name, 'quantity', i.quantity, 'note', i.note,
            'options', i.selected_options) ORDER BY i.id) FROM order_items i WHERE i.order_id = o.id), '[]') AS items
        FROM orders o JOIN shops s ON s.id = o.shop_id
        LEFT JOIN deliveries d ON d.order_id = o.id
        WHERE s.owner_id = ${userId}
        ORDER BY o.created_at DESC LIMIT 50`);
    }
    const afterSale = /^\/orders\/([a-f0-9-]{36})\/(review|reorder)$/.exec(path);
    if (afterSale && request.method === 'POST') {
      const customerId = await requireCustomer(request.headers.authorization);
      const [order] = await sql`SELECT id, shop_id, status FROM orders
        WHERE id = ${afterSale[1]} AND customer_id = ${customerId}`;
      if (!order) throw new ApiError(404, 'Không tìm thấy đơn của bạn');
      if (order.status !== 'COMPLETED') throw new ApiError(409, 'Chỉ dùng được sau khi giao thành công');
      if (afterSale[2] === 'review') {
        const review = parseReview(await readObject(request));
        const [created] = await sql`INSERT INTO reviews (order_id, rating, comment)
          VALUES (${order.id}, ${review.rating}, ${review.comment})
          ON CONFLICT (order_id) DO NOTHING RETURNING order_id`;
        if (!created) throw new ApiError(409, 'Đơn này đã được đánh giá');
        return json(response, 201, review);
      }
      const oldItems = await sql`SELECT item_id, item_name, quantity, note, selected_options
        FROM order_items WHERE order_id = ${order.id} ORDER BY id`;
      const lines = [];
      for (const old of oldItems) {
        const [item] = await sql`SELECT i.name, i.price, i.max_toppings FROM menu_items i
          JOIN menu_categories c ON c.id = i.category_id
          WHERE i.id = ${old.item_id} AND i.active AND c.active AND c.shop_id = ${order.shop_id}`;
        if (!item) throw new ApiError(409, `Món không còn trong thực đơn: ${old.item_name}`);
        const options = await sql<CurrentOption[]>`SELECT id, kind, name, extra_price FROM menu_options
          WHERE item_id = ${old.item_id}`;
        const selected = currentSelection(old.selected_options, options, old.item_name);
        if (selected.toppings.length > item.max_toppings) {
          throw new ApiError(409, `Món ${item.name} đã giảm giới hạn topping; hãy chọn lại`);
        }
        lines.push({ itemId: old.item_id, itemName: item.name, basePrice: item.price,
          size: selected.size, toppings: selected.toppings, note: old.note, quantity: old.quantity });
      }
      return json(response, 200, { shopId: order.shop_id, lines });
    }
    if (request.method !== 'GET') {
      response.setHeader('Allow', path === '/me' ? 'GET, PATCH' : path === '/shop/status' ? 'PUT' : path === '/shop/schedule' || path === '/shop/overrides' || path === '/shop/pickup' ? 'GET, PUT' : overrideDelete ? 'DELETE' : path === '/auth/login' || path === '/auth/register' || path === '/auth/change-password' || path === '/wallet/topup' || path === '/vouchers/validate' || path === '/shop/items' || path === '/quotes' || path === '/orders' || orderAction || demoDelivery || afterSale ? 'POST' : itemRoute || categoryRoute || voucherRoute ? 'PATCH, DELETE' : path === '/shop/vouchers' || path === '/shop/categories' ? 'GET, POST' : 'GET');
      throw new ApiError(405, 'Phương thức không được hỗ trợ');
    }
    if (path === '/orders') {
      const customerId = await requireCustomer(request.headers.authorization);
      return json(response, 200, await sql`
        SELECT o.id, o.shop_id AS "shopId", s.name AS "shopName", o.status,
          o.reject_reason AS "rejectReason", o.total,
          o.payment_method AS "paymentMethod", o.paid, o.refunded, o.refund_note AS "refundNote",
          o.created_at AS "createdAt", r.rating, r.comment AS "reviewComment",
          d.driver_name AS "driverName", d.driver_phone AS "driverPhone", d.plate
        FROM orders o JOIN shops s ON s.id = o.shop_id
        LEFT JOIN reviews r ON r.order_id = o.id
        LEFT JOIN deliveries d ON d.order_id = o.id
        WHERE o.customer_id = ${customerId} ORDER BY o.created_at DESC LIMIT 50`);
    }
    const orderDetail = /^\/orders\/([a-f0-9-]{36})$/.exec(path);
    if (orderDetail) {
      const [order] = await sql`SELECT o.id, o.customer_id, o.shop_id AS "shopId", s.name AS "shopName",
        o.status, o.reject_reason AS "rejectReason",
        o.address, o.delivery_note AS "deliveryNote",
        o.subtotal, o.discount, o.shipping_fee AS "shippingFee", o.total,
        o.payment_method AS "paymentMethod", o.paid, o.refunded, o.refund_note AS "refundNote",
        o.created_at AS "createdAt",
        r.rating, r.comment AS "reviewComment",
        d.partner AS "deliveryPartner", d.partner_order_id AS "partnerOrderId",
        d.driver_name AS "driverName", d.driver_phone AS "driverPhone", d.plate,
        COALESCE((SELECT jsonb_agg(
          jsonb_build_object('itemName', i.item_name, 'unitPrice', i.unit_price,
            'quantity', i.quantity, 'note', i.note, 'options', i.selected_options)
          ORDER BY i.id) FROM order_items i WHERE i.order_id = o.id), '[]') AS items,
        COALESCE((SELECT jsonb_agg(
          jsonb_build_object('status', e.status, 'at', e.at)
          ORDER BY e.at, e.id) FROM order_events e WHERE e.order_id = o.id), '[]') AS events
        FROM orders o
        JOIN shops s ON s.id = o.shop_id
        LEFT JOIN reviews r ON r.order_id = o.id
        LEFT JOIN deliveries d ON d.order_id = o.id
        WHERE o.id = ${orderDetail[1]}`;
      if (!order) return json(response, 404, { error: 'Không tìm thấy đơn' });
      if (order.customer_id && order.customer_id !== await requireCustomer(request.headers.authorization)) {
        return json(response, 404, { error: 'Không tìm thấy đơn' });
      }
      // shortcut: legacy guest orders remain readable by UUID until the old APKs are retired.
      const { customer_id, ...detail } = order;
      return json(response, 200, detail);
    }
    if (path === '/shops') {
      return json(response, 200, await sql`SELECT id, name FROM shops ORDER BY id`);
    }
    const statusRoute = /^\/shops\/([a-z0-9-]+)\/status$/.exec(path);
    if (statusRoute) {
      const [shop] = await sql`SELECT id, manual_status, busy_until FROM shops WHERE id = ${statusRoute[1]}`;
      return shop ? json(response, 200, await effectiveShopStatus(shop as ShopStatus & { id: string }))
        : json(response, 404, { error: 'Không tìm thấy quán' });
    }
    const shopVouchers = /^\/shops\/([a-z0-9-]+)\/vouchers$/.exec(path);
    if (shopVouchers) {
      const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
      return json(response, 200, await sql`
        SELECT code, type, value, min_order AS "minOrder",
               starts_on::text AS "startsOn", expires_on::text AS "expiresOn",
               max_uses AS "maxUses", used_count AS "usedCount"
        FROM vouchers
        WHERE shop_id = ${shopVouchers[1]} AND active
          AND starts_on <= ${today}::date AND expires_on >= ${today}::date
          AND used_count < max_uses
        ORDER BY min_order, id DESC LIMIT 20`);
    }
    const match = /^\/shops\/([a-z0-9-]+)\/menu$/.exec(path);
    if (match) {
      const [menu] = await sql.file(menuQuery, [match[1]]);
      return menu ? json(response, 200, menu) : json(response, 404, { error: 'Không tìm thấy quán' });
    }
    json(response, 404, { error: 'Không tìm thấy đường dẫn' });
  } catch (error) {
    if (error instanceof ApiError) return json(response, error.status, { error: error.message });
    console.error('Lỗi PostgreSQL', error);
    json(response, 503, { error: 'Tạm thời không thể đọc dữ liệu' });
  }
});
await sql.begin(tx => tx.file(new URL('./migrations/02-merchant.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/03-vouchers.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/04-shop-status.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/05-orders.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/06-delivery.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/07-user-name.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/08-order-customer.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/09-order-option-json.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/10-reviews.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/11-shop-schedules.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/12-customer-profile.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/13-menu-active.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/14-voucher-active.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/15-demo-payment.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/16-menu-image.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/17-max-toppings.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/18-ahamove-webhook.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/19-device-tokens.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/20-ahamove-delivery.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/21-category-active.sql', import.meta.url)).simple());
await sql.begin(tx => tx.file(new URL('./migrations/22-wallet.sql', import.meta.url)).simple());
const pendingAhamove = await sql`SELECT DISTINCT partner_order_id FROM ahamove_webhook_events
  WHERE processed_at IS NULL ORDER BY partner_order_id LIMIT 100`;
for (const event of pendingAhamove) {
  try { await applyAhamoveEvents(event.partner_order_id); }
  catch (error) {
    console.error('AhaMove callback recovery failed:', error instanceof Error ? error.message : 'unknown error');
  }
}
server.listen(3000, '0.0.0.0');
