package com.airflow;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Reads the public Hypixel Bazaar endpoint (no API key needed). */
public final class Bazaar {
    public record Price(double instaBuy, double instaSell) {
        /** Cost when placing a buy order: just above the best existing buy order. */
        public double buyOrder() { return instaSell + 0.1; }
        /** Revenue when placing a sell offer: just below the best existing sell offer. */
        public double sellOffer() { return Math.max(0, instaBuy - 0.1); }
    }

    private static final URI URL = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile Map<String, Price> prices = Map.of();
    private volatile long lastUpdate = 0;
    private volatile boolean loading = false;
    public volatile String status = "Not loaded yet";

    public Map<String, Price> prices() { return prices; }
    public long lastUpdate() { return lastUpdate; }

    public void refresh() {
        if (loading) return;
        loading = true;
        status = "Loading prices...";
        http.sendAsync(HttpRequest.newBuilder(URL).timeout(Duration.ofSeconds(20)).GET().build(),
                        HttpResponse.BodyHandlers.ofString())
                .thenAccept(resp -> {
                    try {
                        JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
                        if (!root.get("success").getAsBoolean()) throw new IllegalStateException("API said success=false");
                        Map<String, Price> out = new ConcurrentHashMap<>();
                        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("products").entrySet()) {
                            JsonObject p = e.getValue().getAsJsonObject();
                            // buy_summary = sell offers (what you pay on Insta Buy)
                            // sell_summary = buy orders (what you get on Insta Sell)
                            double buy = top(p.getAsJsonArray("buy_summary"));
                            double sell = top(p.getAsJsonArray("sell_summary"));
                            if (buy > 0 && sell > 0) out.put(e.getKey(), new Price(buy, sell));
                        }
                        prices = out;
                        lastUpdate = System.currentTimeMillis();
                        status = "Prices loaded (" + out.size() + " items)";
                    } catch (Exception ex) {
                        status = "Price update failed: " + ex.getMessage();
                    } finally { loading = false; }
                })
                .exceptionally(ex -> { status = "Price update failed: " + ex.getMessage(); loading = false; return null; });
    }

    private static double top(JsonArray a) {
        return (a == null || a.isEmpty()) ? 0 : a.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble();
    }
}
