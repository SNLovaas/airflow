package com.airflow;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Shard fusion flips. Recipes come from SkyShards (skyshards.com, MIT): bundled in the jar and refreshed online.
 * Every recipe is priced from the Bazaar, then ranked by profit PER HOUR, where the hourly amount is limited by
 * how fast the market actually buys the inputs and sells the output (weekly trade volume).
 */
public final class Fusion {
    public enum BuyMode { BUY_ORDER, INSTA_BUY }

    public record Result(String output, String a, String b, int aQty, int bQty, int outQty,
                         double cost, double revenue, double fusionsPerHour, String limit) {
        public double profit() { return revenue - cost; }
        public double roi() { return cost <= 0 ? 0 : profit() / cost * 100; }
        public double profitPerHour() { return profit() * fusionsPerHour; }
    }

    /** Recipes flattened into arrays (about 130,000 combinations), so ranking them takes milliseconds. */
    private static final class Data {
        String[] id, name;
        int[] fuse;
        int[] rOut, rQty, rA, rB;
        int recipes;
        String source;
    }

    private static final Path CACHE = Config.DIR.resolve("fusion-data.json");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private volatile Data data;
    private volatile List<Result> orderResults = List.of(), instaResults = List.of();
    private volatile boolean computing = false, downloading = false;
    private volatile long lastStamp = 0, lastDownload = 0;
    private volatile int lastHash = 0;
    public volatile String status = "Loading fusion recipes...";

    public List<Result> results(BuyMode mode) { return mode == BuyMode.BUY_ORDER ? orderResults : instaResults; }
    public boolean ready() { return data != null; }

    // ================================================================ loading
    /** Loads the cached or bundled recipes (in the background), then tries to refresh them online. */
    public void load(Config cfg) {
        CompletableFuture.runAsync(() -> {
            try {
                Data d = null;
                if (Files.exists(CACHE)) {
                    try { d = parse(Files.readString(CACHE), "downloaded"); } catch (Exception ignored) { }
                }
                if (d == null) {
                    try (InputStream in = Fusion.class.getResourceAsStream("/assets/airflow/fusion-data.json")) {
                        if (in == null) throw new IllegalStateException("bundled recipes missing");
                        d = parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), "bundled");
                    }
                }
                data = d;
                status = d.recipes + " recipes for " + d.id.length + " shards (" + d.source + ")";
            } catch (Exception e) {
                status = "Could not load recipes: " + e.getMessage();
            }
            refreshOnline(cfg);
        });
    }

    /** Called from the tick: re-downloads the recipe list every 12 hours. */
    public void maybeRefresh(Config cfg) {
        if (System.currentTimeMillis() - lastDownload > 12L * 3600_000L) refreshOnline(cfg);
    }

    private void refreshOnline(Config cfg) {
        if (downloading || cfg.fusionDataUrl == null || cfg.fusionDataUrl.isBlank()) return;
        downloading = true;
        lastDownload = System.currentTimeMillis();
        http.sendAsync(HttpRequest.newBuilder(URI.create(cfg.fusionDataUrl)).timeout(Duration.ofSeconds(60))
                        .header("User-Agent", "Airflow-Mod").GET().build(), HttpResponse.BodyHandlers.ofString())
                .thenAccept(r -> {
                    try {
                        if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
                        Data d = parse(r.body(), "updated online");
                        Files.createDirectories(Config.DIR);
                        Files.writeString(CACHE, r.body());
                        data = d;
                        lastStamp = 0; // force a re-rank with the new recipes
                        status = d.recipes + " recipes for " + d.id.length + " shards (" + d.source + ")";
                    } catch (Exception e) {
                        AirflowClient.LOGGER.info("Recipe refresh skipped: {}", e.getMessage());
                    } finally { downloading = false; }
                })
                .exceptionally(e -> { downloading = false; return null; });
    }

    /** Parses the SkyShards fusion-data.json format: recipes[output][outputQuantity] = [[inputA, inputB], ...]. */
    static Data parse(String json, String source) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject shards = root.getAsJsonObject("shards");
        int n = shards.size();
        Data d = new Data();
        d.id = new String[n]; d.name = new String[n]; d.fuse = new int[n];
        Map<String, Integer> index = new HashMap<>();
        int i = 0;
        for (Map.Entry<String, JsonElement> e : shards.entrySet()) {
            JsonObject s = e.getValue().getAsJsonObject();
            d.id[i] = s.get("internal_id").getAsString();
            d.name[i] = s.get("name").getAsString();
            d.fuse[i] = s.has("fuse_amount") ? s.get("fuse_amount").getAsInt() : 1;
            index.put(e.getKey(), i++);
        }
        int cap = 1 << 16;
        int[] out = new int[cap], qty = new int[cap], ra = new int[cap], rb = new int[cap];
        int count = 0;
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("recipes").entrySet()) {
            Integer o = index.get(e.getKey());
            if (o == null) continue;
            for (Map.Entry<String, JsonElement> q : e.getValue().getAsJsonObject().entrySet()) {
                int quantity = Integer.parseInt(q.getKey());
                for (JsonElement pair : q.getValue().getAsJsonArray()) {
                    JsonArray p = pair.getAsJsonArray();
                    Integer a = index.get(p.get(0).getAsString()), b = index.get(p.get(1).getAsString());
                    if (a == null || b == null) continue;
                    if (count == out.length) {
                        out = Arrays.copyOf(out, count * 2); qty = Arrays.copyOf(qty, count * 2);
                        ra = Arrays.copyOf(ra, count * 2); rb = Arrays.copyOf(rb, count * 2);
                    }
                    out[count] = o; qty[count] = quantity; ra[count] = a; rb[count] = b; count++;
                }
            }
        }
        d.rOut = out; d.rQty = qty; d.rA = ra; d.rB = rb; d.recipes = count; d.source = source;
        if (count == 0) throw new IllegalStateException("no recipes in data");
        return d;
    }

    // ================================================================ ranking
    /** Re-ranks in the background when Bazaar prices or fusion settings changed. Cheap to call every tick. */
    public void update(Bazaar bazaar, Config cfg) {
        Data d = data;
        long stamp = bazaar.lastUpdate();
        if (d == null || stamp == 0 || computing) return;
        int hash = Objects.hash(cfg.bazaarTaxPercent, cfg.sellInstantly, cfg.marketShare, cfg.minFusionsPerHour);
        if (stamp == lastStamp && hash == lastHash) return;
        computing = true;
        Map<String, Bazaar.Price> prices = bazaar.prices();
        boolean sellInstantly = cfg.sellInstantly;
        double tax = cfg.bazaarTaxPercent, share = cfg.marketShare, minFph = cfg.minFusionsPerHour;
        CompletableFuture.runAsync(() -> {
            try {
                orderResults = rank(d, prices, BuyMode.BUY_ORDER, sellInstantly, tax, share, minFph);
                instaResults = rank(d, prices, BuyMode.INSTA_BUY, sellInstantly, tax, share, minFph);
                lastStamp = stamp; lastHash = hash;
            } catch (Exception e) {
                AirflowClient.LOGGER.warn("Fusion ranking failed", e);
            } finally { computing = false; }
        });
    }

    private static List<Result> rank(Data d, Map<String, Bazaar.Price> prices, BuyMode mode, boolean sellInstantly,
                                     double taxPercent, double share, double minFph) {
        int n = d.id.length;
        boolean[] ok = new boolean[n];
        double[] buy = new double[n], sell = new double[n], buyRate = new double[n], sellRate = new double[n];
        for (int i = 0; i < n; i++) {
            Bazaar.Price p = prices.get(d.id[i]);
            if (p == null) continue;
            ok[i] = true;
            buy[i] = mode == BuyMode.BUY_ORDER ? p.buyOrder() : p.instaBuy();
            sell[i] = sellInstantly ? p.instaSell() : p.sellOffer();
            // How fast the market takes our trades (only a share of it, since other players trade too):
            // buy orders fill from instant sells, instant buys drain sell offers; the output sells the same way.
            buyRate[i] = (mode == BuyMode.INSTA_BUY ? p.instantBuyPerHour() : p.instantSellPerHour()) * share;
            sellRate[i] = (sellInstantly ? p.instantSellPerHour() : p.instantBuyPerHour()) * share;
        }
        double keep = 1.0 - Math.min(Math.max(taxPercent, 0), 100) / 100.0;
        Result[] best = new Result[n];
        double[] bestScore = new double[n];
        for (int r = 0; r < d.recipes; r++) {
            int o = d.rOut[r], a = d.rA[r], b = d.rB[r], q = d.rQty[r];
            if (!ok[o] || !ok[a] || !ok[b]) continue;
            int fa = d.fuse[a], fb = d.fuse[b];
            double cost = fa * buy[a] + fb * buy[b];
            double revenue = q * sell[o] * keep;
            double profit = revenue - cost;
            if (profit <= 0) continue;
            double sellLimit = sellRate[o] / q;
            double buyLimit = a == b ? buyRate[a] / (fa + fb) : Math.min(buyRate[a] / fa, buyRate[b] / fb);
            double perHour = Math.min(sellLimit, buyLimit);
            if (perHour < minFph) continue;
            double score = profit * perHour;
            if (score > bestScore[o]) {
                bestScore[o] = score;
                String limit = sellLimit <= buyLimit ? "output demand"
                        : (a == b || buyRate[a] / fa <= buyRate[b] / fb ? d.name[a] : d.name[b]) + " supply";
                best[o] = new Result(d.name[o], d.name[a], d.name[b], fa, fb, q, cost, revenue, perHour, limit);
            }
        }
        List<Result> out = new ArrayList<>();
        for (Result r : best) if (r != null) out.add(r);
        out.sort(Comparator.comparingDouble(Result::profitPerHour).reversed());
        return List.copyOf(out);
    }
}
