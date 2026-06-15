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
# Patch OS packages (e.g. libcrypto3/libssl3) and drop the bundled npm CLI: it isn't needed to run
# the app and ships vulnerable transitive deps (tar/glob/cross-spawn) that trip the image scanner.
RUN apk --no-cache upgrade \
    && rm -rf /usr/local/lib/node_modules/npm /usr/local/bin/npm /usr/local/bin/npx
COPY --from=deps /app/node_modules ./node_modules
COPY --from=builder /app/dist ./dist
COPY package.json ./
# node:20-alpine ships a non-root `node` user.
USER 1000
EXPOSE 3000
CMD ["node", "dist/index.js"]
