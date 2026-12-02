package krs;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class MidtransClient {

    private static final boolean MOCK = "1".equals(System.getenv("MOCK_PAYMENT"));
    private static final boolean PRODUCTION = "production".equalsIgnoreCase(System.getenv("MIDTRANS_ENV"));
    private static final String BASE_URL = PRODUCTION
            ? "https://api.midtrans.com"
            : "https://api.sandbox.midtrans.com";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    // untuk mode simulasi: lunas otomatis 10 detik setelah pertama dicek
    private final Map<String, Long> mockStart = new HashMap<>();

    // BARU: URL gambar QR dari Midtrans (dipakai di simulator sandbox)
    public String lastQrUrl;

    private String authHeader() {
        String key = System.getenv("MIDTRANS_SERVER_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("MIDTRANS_SERVER_KEY belum diset.");
        }
        String token = Base64.getEncoder().encodeToString((key + ":").getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    /** Membuat transaksi QRIS dan mengembalikan string QR untuk di-render. */
    public String createQris(String orderId, long amount) throws Exception {
        lastQrUrl = null;
        if (MOCK) return "MOCK-QRIS-" + orderId + "-" + amount;

        JsonObject details = new JsonObject();
        details.addProperty("order_id", orderId);
        details.addProperty("gross_amount", amount);

        JsonObject qris = new JsonObject();
        qris.addProperty("acquirer", "gopay");

        JsonObject body = new JsonObject();
        body.addProperty("payment_type", "qris");
        body.add("transaction_details", details);
        body.add("qris", qris);

        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE_URL + "/v2/charge"))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", authHeader())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        JsonObject json = send(req);
        String code = json.has("status_code") ? json.get("status_code").getAsString() : "";
        if (!code.equals("200") && !code.equals("201")) {
            String msg = json.has("status_message") ? json.get("status_message").getAsString() : "tidak diketahui";
            throw new RuntimeException("Midtrans menolak transaksi: " + msg);
        }
        if (!json.has("qr_string")) {
            throw new RuntimeException("Respons Midtrans tidak berisi qr_string.");
        }

        // BARU: ambil URL gambar QR dari daftar actions
        if (json.has("actions")) {
            for (var el : json.getAsJsonArray("actions")) {
                JsonObject a = el.getAsJsonObject();
                if ("generate-qr-code".equals(a.get("name").getAsString())) {
                    lastQrUrl = a.get("url").getAsString();
                }
            }
        }

        return json.get("qr_string").getAsString();
    }

    /** Mengembalikan transaction_status: pending, settlement, expire, cancel, deny, dst. */
    public String checkStatus(String orderId) throws Exception {
        if (MOCK) {
            long start = mockStart.computeIfAbsent(orderId, k -> System.currentTimeMillis());
            return System.currentTimeMillis() - start > 10_000 ? "settlement" : "pending";
        }

        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE_URL + "/v2/" + orderId + "/status"))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Authorization", authHeader())
                .GET()
                .build();

        JsonObject json = send(req);
        return json.has("transaction_status") ? json.get("transaction_status").getAsString() : "pending";
    }

    private JsonObject send(HttpRequest req) throws Exception {
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }
}