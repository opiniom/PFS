import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;

/** Loopback-only gateway. Exposes ingestion, never the web app or personal ledger reads. */
public class IngestGateway {
    private static final int LIMIT = 16384;
    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8082;
        int upstream = args.length > 1 ? Integer.parseInt(args[1]) : 8081;
        if (port < 1024 || port > 65535 || upstream < 1024 || upstream > 65535 || port == upstream)
            throw new IllegalArgumentException("Use distinct ports between 1024 and 65535");
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 16);
        var workers = new ThreadPoolExecutor(4, 4, 0L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(16), new ThreadPoolExecutor.CallerRunsPolicy());
        server.setExecutor(workers);
        server.createContext("/", exchange -> {
            try {
                String path = exchange.getRequestURI().getRawPath();
                String method = exchange.getRequestMethod();
                boolean health = path.equals("/api/health") && method.equals("GET");
                boolean ingest = path.equals("/api/ingest") && method.equals("POST");
                if ((!health && !ingest) || exchange.getRequestURI().getRawQuery() != null) {
                    reply(exchange, 404, "{\"message\":\"Not found\"}".getBytes()); return;
                }
                var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + upstream + path))
                    .timeout(Duration.ofSeconds(35));
                if (ingest) {
                    String authorization = exchange.getRequestHeaders().getFirst("Authorization");
                    if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() >= 200) {
                        reply(exchange, 401, "{\"message\":\"Device token required\"}".getBytes()); return;
                    }
                    String type = exchange.getRequestHeaders().getFirst("Content-Type");
                    if (type == null || !type.split(";",2)[0].trim().equalsIgnoreCase("application/json")) {
                        reply(exchange, 415, "{\"message\":\"JSON required\"}".getBytes()); return;
                    }
                    byte[] body = exchange.getRequestBody().readNBytes(LIMIT + 1);
                    if (body.length > LIMIT) { reply(exchange, 413, "{}".getBytes()); return; }
                    builder.header("Authorization", authorization).header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body));
                } else builder.GET();
                var result = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
                result.headers().firstValue("Retry-After").ifPresent(value -> exchange.getResponseHeaders().set("Retry-After",value));
                reply(exchange, result.statusCode(), result.body());
            } catch (Exception ex) {
                // Never log authorization, request body, or upstream exception details.
                try { reply(exchange, 502, "{\"message\":\"PFS unavailable\"}".getBytes()); } catch(Exception ignored) { }
            } finally { exchange.close(); }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { server.stop(0); workers.shutdownNow(); }));
        server.start();
        System.out.println("Ingest gateway: 127.0.0.1:"+port+" -> PFS port "+upstream);
        System.out.println("Allowed: GET /api/health, POST /api/ingest. Stop with Ctrl+C.");
    }
    private static void reply(HttpExchange exchange, int status, byte[] body) throws java.io.IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
