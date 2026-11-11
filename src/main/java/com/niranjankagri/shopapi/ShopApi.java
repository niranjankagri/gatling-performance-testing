package com.niranjankagri.shopapi;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The system under test: a small shop API on the JDK's built-in HTTP server, no dependencies.
 *
 * <pre>
 *   GET  /health          200 {"status":"UP"}
 *   POST /login           {"email","password"} -> 200 {"token"} or 401
 *   GET  /products        200 [{"sku","name","priceCents"}, ...]
 *   POST /orders          Bearer token; {"sku","quantity"} -> 201 {"id","totalCents"}; 400, 401
 *   GET  /orders/{id}     Bearer token; 200 {"id","sku","quantity","totalCents"} or 404
 *   GET  /stats           orders placed and the payment queue (peak since the last reset)
 *   POST /stats/reset     resets the peak, so each test reads its own
 * </pre>
 *
 * <p>Browsing and logging in are fast. Placing an order goes through {@link PaymentGateway}, which allows about 80
 * orders per second: that limit is what the load tests probe. JSON is read with small regular expressions to keep the
 * app dependency-free; it only has to understand what the tests send.
 */
public final class ShopApi {

    /** 100 test customers, customer001@example.com to customer100@example.com; see src/test/resources/data. */
    static final String PASSWORD = "Load#2026";
    private static final int CUSTOMERS = 100;

    private static final List<Product> PRODUCTS = List.of(
            new Product("SKU-001", "Torque wrench", 4_900),
            new Product("SKU-002", "Socket set", 3_550),
            new Product("SKU-003", "Spirit level", 1_225),
            new Product("SKU-004", "Cordless drill", 8_999),
            new Product("SKU-005", "Safety glasses", 799),
            new Product("SKU-006", "Tape measure", 1_050),
            new Product("SKU-007", "Work gloves", 650),
            new Product("SKU-008", "Utility knife", 899));
    private static final Map<String, Product> BY_SKU = PRODUCTS.stream()
            .collect(Collectors.toMap(Product::sku, p -> p));
    private static final String PRODUCTS_JSON = PRODUCTS.stream()
            .map(p -> "{\"sku\":\"%s\",\"name\":\"%s\",\"priceCents\":%d}".formatted(p.sku(), p.name(), p.priceCents()))
            .collect(Collectors.joining(",", "[", "]"));

    private final Map<String, String> tokens = new ConcurrentHashMap<>();
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final AtomicLong ordersPlaced = new AtomicLong();
    private final PaymentGateway payments = new PaymentGateway(Long.parseLong(
            System.getenv().getOrDefault("PAYMENT_MILLIS", String.valueOf(PaymentGateway.DEFAULT_PAYMENT_MILLIS))));
    private HttpServer server;

    record Product(String sku, String name, long priceCents) {
    }

    record Order(String id, String sku, int quantity, long totalCents) {
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8088;
        new ShopApi().start(port);
        System.out.println("Shop API on http://localhost:" + port);
    }

    /**
     * Starts the server with a virtual thread per request: the server's own threads are never the limit, so every
     * wait the tests measure is the payment queue, and {@code /stats} sees all of it.
     */
    public ShopApi start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 1_024);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::route);
        server.start();
        return this;
    }

    public void stop() {
        server.stop(0);
    }

    private void route(HttpExchange ex) throws IOException {
        try (ex) {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if (method.equals("GET") && path.equals("/health")) {
                send(ex, 200, "{\"status\":\"UP\"}");
            } else if (method.equals("POST") && path.equals("/login")) {
                login(ex);
            } else if (method.equals("GET") && path.equals("/products")) {
                send(ex, 200, PRODUCTS_JSON);
            } else if (method.equals("POST") && path.equals("/orders")) {
                placeOrder(ex);
            } else if (method.equals("GET") && path.startsWith("/orders/")) {
                readOrder(ex, path.substring("/orders/".length()));
            } else if (method.equals("GET") && path.equals("/stats")) {
                send(ex, 200, "{\"ordersPlaced\":%d,\"paymentQueue\":%d,\"peakPaymentQueue\":%d}"
                        .formatted(ordersPlaced.get(), payments.waiting(), payments.peakWaiting()));
            } else if (method.equals("POST") && path.equals("/stats/reset")) {
                payments.resetPeak();
                send(ex, 204, null);
            } else {
                send(ex, 404, "{\"error\":\"not found\"}");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void login(HttpExchange ex) throws IOException {
        String body = body(ex);
        Optional<String> email = field(body, "email");
        boolean known = email.filter(ShopApi::isCustomer).isPresent();
        if (!known || !field(body, "password").filter(PASSWORD::equals).isPresent()) {
            send(ex, 401, "{\"error\":\"wrong email or password\"}");
            return;
        }
        String token = UUID.randomUUID().toString();
        tokens.put(token, email.get());
        send(ex, 200, "{\"token\":\"" + token + "\"}");
    }

    private void placeOrder(HttpExchange ex) throws IOException, InterruptedException {
        if (customerOf(ex).isEmpty()) {
            send(ex, 401, "{\"error\":\"log in first\"}");
            return;
        }
        String body = body(ex);
        Product product = field(body, "sku").map(BY_SKU::get).orElse(null);
        int quantity = number(body, "quantity").orElse(0);
        if (product == null || quantity < 1 || quantity > 10) {
            send(ex, 400, "{\"error\":\"unknown sku or quantity not 1-10\"}");
            return;
        }
        payments.charge();
        Order order = new Order(UUID.randomUUID().toString(), product.sku(), quantity, product.priceCents() * quantity);
        orders.put(order.id(), order);
        ordersPlaced.incrementAndGet();
        send(ex, 201, "{\"id\":\"%s\",\"totalCents\":%d}".formatted(order.id(), order.totalCents()));
    }

    private void readOrder(HttpExchange ex, String id) throws IOException {
        if (customerOf(ex).isEmpty()) {
            send(ex, 401, "{\"error\":\"log in first\"}");
            return;
        }
        Order order = orders.get(id);
        if (order == null) {
            send(ex, 404, "{\"error\":\"no such order\"}");
            return;
        }
        send(ex, 200, "{\"id\":\"%s\",\"sku\":\"%s\",\"quantity\":%d,\"totalCents\":%d}"
                .formatted(order.id(), order.sku(), order.quantity(), order.totalCents()));
    }

    private Optional<String> customerOf(HttpExchange ex) {
        String header = ex.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return Optional.empty();
        }
        return Optional.ofNullable(tokens.get(header.substring("Bearer ".length())));
    }

    private static boolean isCustomer(String email) {
        Matcher m = Pattern.compile("customer(\\d{3})@example\\.com").matcher(email);
        return m.matches() && Integer.parseInt(m.group(1)) >= 1 && Integer.parseInt(m.group(1)) <= CUSTOMERS;
    }

    private static String body(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Optional<String> field(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }

    private static Optional<Integer> number(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(-?\\d{1,9})").matcher(json);
        return m.find() ? Optional.of(Integer.parseInt(m.group(1))) : Optional.empty();
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        if (json == null) {
            ex.sendResponseHeaders(status, -1);
            return;
        }
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
