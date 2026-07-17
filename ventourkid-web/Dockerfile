# ── Stage 1: install deps (cached unless package*.json changes) ──────────────
FROM node:22-alpine AS deps
WORKDIR /app
COPY package*.json ./
RUN npm ci --ignore-scripts

# ── Stage 2: build ───────────────────────────────────────────────────────────
FROM deps AS build
ARG PRERENDER_API_BASE_URL=
ARG PRERENDER_SITE_URL=
ENV PRERENDER_API_BASE_URL=$PRERENDER_API_BASE_URL \
    PRERENDER_SITE_URL=$PRERENDER_SITE_URL
COPY . .
RUN npm run build

# ── Stage 3: minimal nginx runtime ───────────────────────────────────────────
FROM nginx:alpine AS runtime
# Remove default nginx config
RUN rm /etc/nginx/conf.d/default.conf

COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY docker-entrypoint.sh /docker-entrypoint.d/40-ventourkid-runtime-env.sh
RUN chmod +x /docker-entrypoint.d/40-ventourkid-runtime-env.sh

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
