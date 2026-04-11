# ─────────────────────────────────────────────
# Dockerfile — multi-stage Go BFF build
# ─────────────────────────────────────────────
# Stage 1: Build (toolchain must satisfy go.mod "go" directive, currently 1.23)
FROM golang:1.23-alpine AS builder

RUN apk add --no-cache git

WORKDIR /app

# Cache dependencies separately (layer caching)
COPY go.mod go.sum ./
RUN go mod download

COPY . .
RUN CGO_ENABLED=0 GOOS=linux GOARCH=amd64 \
    go build -ldflags="-s -w -X main.version=$(git rev-parse --short HEAD 2>/dev/null || echo unknown)" \
    -o /sdui-bff ./cmd/sdui-bff

# Stage 2: Minimal runtime image
FROM gcr.io/distroless/static:nonroot

# Security: run as non-root user (distroless default uid=65532)
COPY --from=builder /sdui-bff /sdui-bff

# OTel collector address (override in k8s via env)
ENV OTLP_ENDPOINT=http://otel-collector:4318
ENV REDIS_ADDR=redis:6379
ENV REDIS_DB=0
ENV PORT=8080

EXPOSE 8080

# Health check — used by k8s liveness probe
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=3 \
    CMD ["/sdui-bff", "-health-check"] || exit 1

ENTRYPOINT ["/sdui-bff"]
