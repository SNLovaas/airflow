package com.airflow;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Fusion recipes + profit calculation. */
public final class Fusion {
    /** JSON shape: {"output":"SHARD_X","outputQty":1,"a":"SHARD_A","aQty":2,"b":"SHARD_B","bQty":1} */
    public static final class Recipe {
        public String output, a, b;
        public int outputQty = 1, aQty = 1, bQty = 1;
    }

    public enum BuyMode { BUY_ORDER, INSTA_BUY }

    public record Result(Recipe r, double cost, double revenue) {
        public double profit() { return revenue - cost; }
        public double roi() { return cost <= 0 ? 0 : profit() / cost * 100; }
    }

    private static final Path FILE = Config.DIR.resolve("fusion_recipes.json");
    private final Gson gson = new Gson();
    public volatile List<Recipe> recipes = List.of();
    public volatile String status = "No recipes loaded";

    public void loadFromDisk() {
        try {
            Files.createDirectories(Config.DIR);
            if (!Files.exists(FILE)) Files.writeString(FILE, "[]");
            List<Recipe> list = gson.fromJson(Files.readString(FILE), new TypeToken<List<Recipe>>() { }.getType());
            recipes = list == null ? List.of() : list;
            status = recipes.isEmpty()
                    ? "Recipe file is empty - see config/airflow/fusion_recipes.json"
                    : recipes.size() + " recipes loaded";
        } catch (Exception e) { status = "Could not read recipes: " + e.getMessage(); }
    }

    public void downloadRecipes(String url) {
        if (url == null || url.isBlank()) return;
        HttpClient.newHttpClient().sendAsync(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
            try {
                gson.fromJson(r.body(), new TypeToken<List<Recipe>>() { }.getType()); // validate
                Files.writeString(FILE, r.body());
                loadFromDisk();
            } catch (Exception e) { status = "Recipe download failed: " + e.getMessage(); }
        }).exceptionally(e -> { status = "Recipe download failed: " + e.getMessage(); return null; });
    }

    public List<Result> compute(Map<String, Bazaar.Price> prices, BuyMode mode, Config cfg) {
        List<Result> out = new ArrayList<>();
        double keep = 1.0 - cfg.bazaarTaxPercent / 100.0;
        for (Recipe r : recipes) {
            Bazaar.Price a = prices.get(r.a), b = prices.get(r.b), o = prices.get(r.output);
            if (a == null || b == null || o == null) continue;
            double cost = r.aQty * (mode == BuyMode.BUY_ORDER ? a.buyOrder() : a.instaBuy())
                        + r.bQty * (mode == BuyMode.BUY_ORDER ? b.buyOrder() : b.instaBuy());
            double sell = cfg.sellInstantly ? o.instaSell() : o.sellOffer();
            out.add(new Result(r, cost, r.outputQty * sell * keep));
        }
        out.sort(Comparator.comparingDouble(Result::profit).reversed());
        return out;
    }
}
