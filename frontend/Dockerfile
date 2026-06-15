# ---- build the static bundle ----
FROM node:20-alpine AS builder
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# ---- serve with nginx (SPA history fallback) ----
FROM nginx:alpine AS runtime
# Patch OS packages (e.g. libcrypto3/libssl3/libxml2) beyond what the base image ships.
RUN apk --no-cache upgrade
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
