# Build stage: installs the locked dependencies and produces the static bundle in dist/.
FROM node:22-alpine AS build
WORKDIR /app

# Install dependencies first, so that this layer is reused as long as the lockfile does not change.
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY . .
RUN npm run build

# Runtime stage: Nginx serves the single-page app and proxies /api/ to the backend container.
FROM nginx:1.30-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80
