// Prints order/token linkage only. Never prints credentials, device tokens or customer details.
import postgres from 'postgres';

const sql = postgres(process.env.DATABASE_URL, { connect_timeout: 5 });
try {
  const devices = await sql`SELECT u.role, count(*)::int AS count FROM device_tokens d
    JOIN users u ON u.id = d.user_id GROUP BY u.role ORDER BY u.role`;
  const orders = await sql`SELECT left(o.id, 8) AS id_prefix, o.status,
    (o.customer_id IS NOT NULL) AS customer_linked,
    (SELECT count(*)::int FROM device_tokens d WHERE d.user_id = o.customer_id) AS customer_devices,
    (SELECT count(*)::int FROM device_tokens d WHERE d.user_id = s.owner_id) AS merchant_devices
    FROM orders o JOIN shops s ON s.id = o.shop_id
    ORDER BY o.created_at DESC LIMIT 5`;
  console.log('Registered devices by role:', devices);
  console.log('Recent order notification routes:', orders);
} catch (error) {
  console.error('FCM diagnosis failed:', error instanceof Error ? error.message : 'unknown error');
  process.exitCode = 1;
} finally {
  await sql.end();
}
