FROM node:24-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev
COPY server.ts account.ts merchant.ts menu-admin.ts shop-status.ts voucher.ts wallet.ts checkout.ts delivery.ts ahamove.ts after-sales.ts push.ts menu.sql ./
COPY migrations ./migrations
COPY diagnose-fcm.mjs ./
USER node
CMD ["node", "server.ts"]
