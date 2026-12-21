FROM node:22-alpine AS build

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
RUN npm run build

FROM nginx:stable-alpine

RUN apk add --no-cache ca-certificates

ENV PORT=8080
ENV NGINX_ENVSUBST_FILTER=^(PORT|BACKEND_URL)$

COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 8080

CMD ["/bin/sh", "-c", "if [ -z \"${BACKEND_URL:-}\" ]; then echo 'BACKEND_URL must be set to the backend origin.' >&2; exit 1; fi; case \"$BACKEND_URL\" in https://*|http://*) ;; *) echo 'BACKEND_URL must start with http:// or https://' >&2; exit 1 ;; esac; exec nginx -g 'daemon off;'" ]
