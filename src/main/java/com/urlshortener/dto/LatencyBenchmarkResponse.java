package com.urlshortener.dto;

/** Response DTO summarizing cache-hit vs direct-DB latency and throughput benchmark metrics. */
public class LatencyBenchmarkResponse {

    private int totalRequests;
    private BenchmarkStats withoutCache;
    private BenchmarkStats withCache;
    private double p95LatencyReductionPercent;
    private double throughputImprovementFactor;

    public LatencyBenchmarkResponse() {
    }

    public LatencyBenchmarkResponse(int totalRequests, BenchmarkStats withoutCache, BenchmarkStats withCache,
                                    double p95LatencyReductionPercent, double throughputImprovementFactor) {
        this.totalRequests = totalRequests;
        this.withoutCache = withoutCache;
        this.withCache = withCache;
        this.p95LatencyReductionPercent = p95LatencyReductionPercent;
        this.throughputImprovementFactor = throughputImprovementFactor;
    }

    public static class BenchmarkStats {
        private double meanLatencyMs;
        private double p50LatencyMs;
        private double p90LatencyMs;
        private double p95LatencyMs;
        private double p99LatencyMs;
        private double estimatedThroughputRps;

        public BenchmarkStats() {
        }

        public BenchmarkStats(double meanLatencyMs, double p50LatencyMs, double p90LatencyMs,
                              double p95LatencyMs, double p99LatencyMs, double estimatedThroughputRps) {
            this.meanLatencyMs = meanLatencyMs;
            this.p50LatencyMs = p50LatencyMs;
            this.p90LatencyMs = p90LatencyMs;
            this.p95LatencyMs = p95LatencyMs;
            this.p99LatencyMs = p99LatencyMs;
            this.estimatedThroughputRps = estimatedThroughputRps;
        }

        public double getMeanLatencyMs() {
            return meanLatencyMs;
        }

        public void setMeanLatencyMs(double meanLatencyMs) {
            this.meanLatencyMs = meanLatencyMs;
        }

        public double getP50LatencyMs() {
            return p50LatencyMs;
        }

        public void setP50LatencyMs(double p50LatencyMs) {
            this.p50LatencyMs = p50LatencyMs;
        }

        public double getP90LatencyMs() {
            return p90LatencyMs;
        }

        public void setP90LatencyMs(double p90LatencyMs) {
            this.p90LatencyMs = p90LatencyMs;
        }

        public double getP95LatencyMs() {
            return p95LatencyMs;
        }

        public void setP95LatencyMs(double p95LatencyMs) {
            this.p95LatencyMs = p95LatencyMs;
        }

        public double getP99LatencyMs() {
            return p99LatencyMs;
        }

        public void setP99LatencyMs(double p99LatencyMs) {
            this.p99LatencyMs = p99LatencyMs;
        }

        public double getEstimatedThroughputRps() {
            return estimatedThroughputRps;
        }

        public void setEstimatedThroughputRps(double estimatedThroughputRps) {
            this.estimatedThroughputRps = estimatedThroughputRps;
        }
    }

    public int getTotalRequests() {
        return totalRequests;
    }

    public void setTotalRequests(int totalRequests) {
        this.totalRequests = totalRequests;
    }

    public BenchmarkStats getWithoutCache() {
        return withoutCache;
    }

    public void setWithoutCache(BenchmarkStats withoutCache) {
        this.withoutCache = withoutCache;
    }

    public BenchmarkStats getWithCache() {
        return withCache;
    }

    public void setWithCache(BenchmarkStats withCache) {
        this.withCache = withCache;
    }

    public double getP95LatencyReductionPercent() {
        return p95LatencyReductionPercent;
    }

    public void setP95LatencyReductionPercent(double p95LatencyReductionPercent) {
        this.p95LatencyReductionPercent = p95LatencyReductionPercent;
    }

    public double getThroughputImprovementFactor() {
        return throughputImprovementFactor;
    }

    public void setThroughputImprovementFactor(double throughputImprovementFactor) {
        this.throughputImprovementFactor = throughputImprovementFactor;
    }
}
