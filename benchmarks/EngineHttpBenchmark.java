import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class EngineHttpBenchmark {
    private static final String ORDER = """
            {"orderId":"benchmark-order","bucket":"TOURS","items":[{"sku":"benchmark-tour",\
            "unitPrice":{"amount":19.00,"currency":"EUR"},"qty":1,"taxable":true}],\
            "promoPct":0,"fixedDiscount":null,"vatRate":0,"taxInclusive":false,\
            "fxQuote":null,"targetCurrency":"EUR"}
            """;

    private EngineHttpBenchmark() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            throw new IllegalArgumentException(
                    "Usage: EngineHttpBenchmark <url> <warmup> <requests> <concurrency>");
        }

        URI uri = URI.create(args[0]);
        int warmup = Integer.parseInt(args[1]);
        int requests = Integer.parseInt(args[2]);
        int concurrency = Integer.parseInt(args[3]);
        if (warmup < 0 || requests < 1 || concurrency < 1 || concurrency > requests) {
            throw new IllegalArgumentException("Invalid benchmark counts.");
        }

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(ORDER))
                .build();

        for (int i = 0; i < warmup; i++) {
            send(client, request);
        }

        long[] latencies = new long[requests];
        ExecutorService executor = Executors.newFixedThreadPool(concurrency);
        List<Future<Long>> futures = new ArrayList<>(requests);
        long wallStart = System.nanoTime();
        try {
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> send(client, request)));
            }
            for (int i = 0; i < requests; i++) {
                latencies[i] = futures.get(i).get();
            }
        } finally {
            executor.shutdownNow();
        }

        long wallNanos = System.nanoTime() - wallStart;
        Arrays.sort(latencies);
        double seconds = wallNanos / 1_000_000_000.0;
        System.out.printf(
                Locale.ROOT,
                "warmup=%d requests=%d concurrency=%d throughput=%.2f req/s "
                        + "p50=%.3f ms p95=%.3f ms p99=%.3f ms%n",
                warmup,
                requests,
                concurrency,
                requests / seconds,
                percentileMillis(latencies, 0.50),
                percentileMillis(latencies, 0.95),
                percentileMillis(latencies, 0.99));
    }

    private static long send(HttpClient client, HttpRequest request) throws IOException,
            InterruptedException {
        long start = System.nanoTime();
        HttpResponse<Void> response = client.send(
                request,
                HttpResponse.BodyHandlers.discarding());
        long elapsed = System.nanoTime() - start;
        if (response.statusCode() != 200) {
            throw new IOException("Unexpected response status: " + response.statusCode());
        }
        return elapsed;
    }

    private static double percentileMillis(long[] sortedNanos, double percentile) {
        int index = Math.max(0, (int) Math.ceil(percentile * sortedNanos.length) - 1);
        return sortedNanos[index] / 1_000_000.0;
    }
}
