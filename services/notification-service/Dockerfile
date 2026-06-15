# ---- build: compile TypeScript -> dist ----
FROM node:20-alpine AS builder
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY tsconfig.json tsconfig.build.json ./
COPY src ./src
RUN npm run build

# ---- deps: production-only node_modules ----
FROM node:20-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev

# ---- runtime: minimal, non-root ----
FROM node:20-alpine AS runtime
WORKDIR /app
ENV NODE_ENV=production
# Patch OS packages (e.g. libcrypto3/libssl3) beyond what the base image ships.
RUN apk --no-cache upgrade
COPY --from=deps /app/node_modules ./node_modules
COPY --from=builder /app/dist ./dist
COPY package.json ./
# node:20-alpine ships a non-root `node` user.
USER 1000
EXPOSE 3000
CMD ["node", "dist/index.js"]
