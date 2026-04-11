package composer_test

import (
	"bytes"
	"compress/gzip"
	"context"
	"encoding/json"
	"testing"
)

// ─────────────────────────────────────────────
// BENCHMARKS
// ─────────────────────────────────────────────
// Run with: go test -bench=. -benchmem ./composer/...

// BenchmarkComposeHomeScreen measures full composition latency.
// Targets: p50 < 20ms, p99 < 50ms on commodity hardware.
func BenchmarkComposeHomeScreen(b *testing.B) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	ctx := context.Background()
	req := defaultRequest()

	b.ResetTimer()
	b.ReportAllocs()

	for i := 0; i < b.N; i++ {
		resp, err := uc.ComposeHomeScreen(ctx, req)
		if err != nil || resp == nil {
			b.Fatal("composition failed")
		}
	}
}

// BenchmarkComposeHomeScreen_Parallel simulates concurrent users.
// The composer uses sync.WaitGroup internally — this tests goroutine contention.
func BenchmarkComposeHomeScreen_Parallel(b *testing.B) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	ctx := context.Background()
	req := defaultRequest()

	b.ResetTimer()
	b.RunParallel(func(pb *testing.PB) {
		for pb.Next() {
			resp, err := uc.ComposeHomeScreen(ctx, req)
			if err != nil || resp == nil {
				b.Fatal("composition failed")
			}
		}
	})
}

// BenchmarkJSONMarshal measures serialization cost (included in HTTP response path).
func BenchmarkJSONMarshal(b *testing.B) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	if err != nil {
		b.Fatal(err)
	}

	b.ResetTimer()
	b.ReportAllocs()

	for i := 0; i < b.N; i++ {
		data, err := json.Marshal(resp)
		if err != nil || len(data) == 0 {
			b.Fatal("marshal failed")
		}
	}
}

// BenchmarkJSONUnmarshal measures deserialization cost.
// (Not in the server hot path, but useful to measure Android-equivalent cost)
func BenchmarkJSONUnmarshal(b *testing.B) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	data, _ := json.Marshal(resp)

	b.ResetTimer()
	b.ReportAllocs()

	for i := 0; i < b.N; i++ {
		var decoded interface{}
		if err := json.Unmarshal(data, &decoded); err != nil {
			b.Fatal(err)
		}
	}
}

// BenchmarkPayloadSize reports gzipped and uncompressed payload size.
// Run once (N=1) to get size reporting.
func BenchmarkPayloadSize(b *testing.B) {
	import_compress := func(data []byte) []byte {
		var buf bytes.Buffer
		w := gzip.NewWriter(&buf)
		w.Write(data)
		w.Close()
		return buf.Bytes()
	}

	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	data, _ := json.Marshal(resp)
	compressed := import_compress(data)

	b.ReportMetric(float64(len(data)), "bytes/uncompressed")
	b.ReportMetric(float64(len(compressed)), "bytes/gzipped")
	b.ReportMetric(float64(len(compressed))*100/float64(len(data)), "compression_%")

	// Fail if payload exceeds budget
	const maxGzippedBytes = 20 * 1024 // 20KB
	if len(compressed) > maxGzippedBytes {
		b.Errorf("gzipped payload %d bytes exceeds budget of %d bytes",
			len(compressed), maxGzippedBytes)
	}
}
