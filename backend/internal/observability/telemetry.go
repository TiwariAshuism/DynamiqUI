package observability

import (
	"context"
	"log/slog"
	"net/http"
	"time"

	"github.com/gin-gonic/gin"
	"go.opentelemetry.io/otel"
	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/codes"
	"go.opentelemetry.io/otel/exporters/otlp/otlptrace/otlptracehttp"
	"go.opentelemetry.io/otel/metric"
	"go.opentelemetry.io/otel/propagation"
	"go.opentelemetry.io/otel/sdk/resource"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	semconv "go.opentelemetry.io/otel/semconv/v1.26.0"
	"go.opentelemetry.io/otel/trace"
)

const serviceName = "sdui-bff"

// ─────────────────────────────────────────────
// BOOTSTRAP
// ─────────────────────────────────────────────

// Provider holds the SDK providers so they can be shut down gracefully.
type Provider struct {
	tracer   *sdktrace.TracerProvider
	meter    metric.Meter
	Tracer   trace.Tracer
	Counters Counters
	Histos   Histograms
}

type Counters struct {
	ScreenRequests  metric.Int64Counter
	CacheHits       metric.Int64Counter
	CacheMisses     metric.Int64Counter
	CircuitBreaks   metric.Int64Counter
	PartialFailures metric.Int64Counter
}

type Histograms struct {
	RequestLatency   metric.Float64Histogram
	CompositionTime  metric.Float64Histogram
	PayloadSizeBytes metric.Int64Histogram
}

// Init sets up OTel trace + metric providers.
// otlpEndpoint example: "http://localhost:4318"  (OTLP/HTTP)
func Init(ctx context.Context, otlpEndpoint string) (*Provider, func(context.Context), error) {
	res, err := resource.New(ctx,
		resource.WithAttributes(
			semconv.ServiceName(serviceName),
			semconv.ServiceVersion("2.1.0"),
		),
	)
	if err != nil {
		return nil, nil, err
	}

	// ── Trace exporter ───────────────────────────────────────────────────
	traceExporter, err := otlptracehttp.New(ctx,
		otlptracehttp.WithEndpoint(otlpEndpoint),
		otlptracehttp.WithInsecure(),
	)
	if err != nil {
		return nil, nil, err
	}

	tp := sdktrace.NewTracerProvider(
		sdktrace.WithBatcher(traceExporter),
		sdktrace.WithResource(res),
		sdktrace.WithSampler(sdktrace.ParentBased(
			sdktrace.TraceIDRatioBased(0.1), // 10% sampling in production
		)),
	)
	otel.SetTracerProvider(tp)
	otel.SetTextMapPropagator(propagation.NewCompositeTextMapPropagator(
		propagation.TraceContext{},
		propagation.Baggage{},
	))

	tracer := tp.Tracer(serviceName)

	// ── Metrics ──────────────────────────────────────────────────────────
	// In production: use OTLP metric exporter (Prometheus pull or push)
	mp := otel.GetMeterProvider()
	meter := mp.Meter(serviceName)

	screenReqs, _ := meter.Int64Counter("sdui.screen.requests_total",
		metric.WithDescription("Total SDUI screen requests"))
	cacheHits, _ := meter.Int64Counter("sdui.cache.hits_total")
	cacheMisses, _ := meter.Int64Counter("sdui.cache.misses_total")
	circuitBreaks, _ := meter.Int64Counter("sdui.circuit_breaker.open_total")
	partialFails, _ := meter.Int64Counter("sdui.composer.partial_failures_total")

	reqLatency, _ := meter.Float64Histogram("sdui.request.duration_ms",
		metric.WithDescription("End-to-end request latency in milliseconds"),
		metric.WithExplicitBucketBoundaries(5, 10, 25, 50, 100, 200, 500, 1000),
	)
	compTime, _ := meter.Float64Histogram("sdui.composition.duration_ms",
		metric.WithDescription("UI composition time (fan-out to response)"),
		metric.WithExplicitBucketBoundaries(5, 10, 25, 50, 100, 250),
	)
	payloadSize, _ := meter.Int64Histogram("sdui.response.payload_bytes",
		metric.WithDescription("Uncompressed JSON payload size"),
		metric.WithExplicitBucketBoundaries(1024, 4096, 8192, 16384, 32768),
	)

	p := &Provider{
		tracer: tp,
		meter:  meter,
		Tracer: tracer,
		Counters: Counters{
			ScreenRequests:  screenReqs,
			CacheHits:       cacheHits,
			CacheMisses:     cacheMisses,
			CircuitBreaks:   circuitBreaks,
			PartialFailures: partialFails,
		},
		Histos: Histograms{
			RequestLatency:   reqLatency,
			CompositionTime:  compTime,
			PayloadSizeBytes: payloadSize,
		},
	}

	shutdown := func(ctx context.Context) {
		if err := tp.Shutdown(ctx); err != nil {
			slog.Error("Trace provider shutdown failed", "error", err)
		}
	}

	return p, shutdown, nil
}

// ─────────────────────────────────────────────
// GIN MIDDLEWARE
// ─────────────────────────────────────────────

// TracingMiddleware injects a span into every request context.
// Downstream service calls can pull the span with otel.Tracer().Start(ctx, ...).
func TracingMiddleware(tracer trace.Tracer) gin.HandlerFunc {
	return func(c *gin.Context) {
		// Extract upstream trace context (e.g., from Android app or CDN)
		ctx := otel.GetTextMapPropagator().Extract(
			c.Request.Context(),
			propagation.HeaderCarrier(c.Request.Header),
		)

		spanName := c.FullPath()
		if spanName == "" {
			spanName = c.Request.URL.Path
		}

		ctx, span := tracer.Start(ctx, spanName,
			trace.WithSpanKind(trace.SpanKindServer),
			trace.WithAttributes(
				semconv.HTTPRequestMethodKey.String(c.Request.Method),
				semconv.HTTPRouteKey.String(c.FullPath()),
				attribute.String("user.id", c.GetHeader("X-User-ID")),
				attribute.String("app.platform", c.GetHeader("X-Platform")),
				attribute.String("app.version", c.GetHeader("X-App-Version")),
			),
		)
		defer span.End()

		// Store span in context so handlers can add attributes
		c.Request = c.Request.WithContext(ctx)
		c.Set("otel_span", span)

		c.Next()

		// Record response attributes after handler runs
		span.SetAttributes(
			semconv.HTTPResponseStatusCodeKey.Int(c.Writer.Status()),
			attribute.Int("response.bytes", c.Writer.Size()),
		)
		if c.Writer.Status() >= 500 {
			span.SetStatus(codes.Error, "server error")
		}
	}
}

// MetricsMiddleware records per-request latency and payload size.
func MetricsMiddleware(p *Provider) gin.HandlerFunc {
	return func(c *gin.Context) {
		start := time.Now()
		c.Next()
		latency := float64(time.Since(start).Milliseconds())

		attrs := []attribute.KeyValue{
			attribute.String("route", c.FullPath()),
			attribute.Int("status", c.Writer.Status()),
			attribute.String("platform", c.GetHeader("X-Platform")),
		}

		p.Histos.RequestLatency.Record(c.Request.Context(), latency, metric.WithAttributes(attrs...))
		p.Counters.ScreenRequests.Add(c.Request.Context(), 1, metric.WithAttributes(attrs...))
		p.Histos.PayloadSizeBytes.Record(c.Request.Context(),
			int64(c.Writer.Size()),
			metric.WithAttributes(attrs...),
		)
	}
}

// ─────────────────────────────────────────────
// SPAN HELPERS — used inside the composer
// ─────────────────────────────────────────────

// StartServiceSpan creates a child span for a downstream service call.
// Usage:
//
//	ctx, span := observability.StartServiceSpan(ctx, "UserService.GetProfile", tracer)
//	defer span.End()
func StartServiceSpan(ctx context.Context, name string, tracer trace.Tracer) (context.Context, trace.Span) {
	return tracer.Start(ctx, name,
		trace.WithSpanKind(trace.SpanKindClient),
		trace.WithAttributes(attribute.String("component", "downstream_service")),
	)
}

// RecordError marks a span as failed and records the error.
func RecordError(span trace.Span, err error) {
	span.RecordError(err)
	span.SetStatus(codes.Error, err.Error())
}

// ─────────────────────────────────────────────
// HEALTH ENDPOINT WITH DEPENDENCY STATUS
// ─────────────────────────────────────────────

type DependencyStatus struct {
	Name    string `json:"name"`
	Status  string `json:"status"` // "ok" | "degraded" | "down"
	Latency string `json:"latency_ms,omitempty"`
	Detail  string `json:"detail,omitempty"`
}

type HealthResponse struct {
	Status       string             `json:"status"` // "ok" | "degraded" | "down"
	Version      string             `json:"version"`
	Uptime       string             `json:"uptime"`
	Dependencies []DependencyStatus `json:"dependencies"`
}

var startTime = time.Now()

// HealthHandler returns detailed dependency health.
// Liveness probe: GET /health → 200 always (process is alive)
// Readiness probe: GET /ready → 503 if critical deps are down
func HealthHandler(redisCheck, userSvcCheck, contentSvcCheck func(context.Context) error) gin.HandlerFunc {
	return func(c *gin.Context) {
		ctx, cancel := context.WithTimeout(c.Request.Context(), 3*time.Second)
		defer cancel()

		deps := checkDependencies(ctx, map[string]func(context.Context) error{
			"redis":           redisCheck,
			"user-service":    userSvcCheck,
			"content-service": contentSvcCheck,
		})

		overall := "ok"
		httpStatus := http.StatusOK
		for _, d := range deps {
			if d.Status == "down" {
				overall = "degraded"
				httpStatus = http.StatusServiceUnavailable
				break
			}
			if d.Status == "degraded" {
				overall = "degraded"
			}
		}

		c.JSON(httpStatus, HealthResponse{
			Status:       overall,
			Version:      "2.1.0",
			Uptime:       time.Since(startTime).Round(time.Second).String(),
			Dependencies: deps,
		})
	}
}

func checkDependencies(ctx context.Context, checks map[string]func(context.Context) error) []DependencyStatus {
	type result struct {
		name   string
		status DependencyStatus
	}

	results := make(chan result, len(checks))
	for name, fn := range checks {
		go func(n string, check func(context.Context) error) {
			start := time.Now()
			err := check(ctx)
			latency := time.Since(start)
			s := "ok"
			detail := ""
			if err != nil {
				s = "down"
				detail = err.Error()
			} else if latency > 200*time.Millisecond {
				s = "degraded"
				detail = "high latency"
			}
			results <- result{n, DependencyStatus{
				Name: n, Status: s,
				Latency: latency.Round(time.Millisecond).String(),
				Detail:  detail,
			}}
		}(name, fn)
	}

	deps := make([]DependencyStatus, 0, len(checks))
	for range checks {
		r := <-results
		deps = append(deps, r.status)
	}
	return deps
}
