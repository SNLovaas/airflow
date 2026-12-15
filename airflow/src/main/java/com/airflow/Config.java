package com.airflow;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** All user settings. Saved as config/airflow/config.json. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("airflow");
    private static final Path FILE = DIR.resolve("config.json");

    // Feature toggles
    public boolean trackerEnabled = true;
    public boolean fusionEnabled = true;
    public boolean onlyOnHypixel = true;
    public boolean debugChatLog = false;

    // Fusion flip settings
    public boolean sellInstantly = true;       // true = Insta Sell, false = Sell Offer
    public double bazaarTaxPercent = 1.25;     // lower if you have the Bazaar Flipper upgrades
    public int refreshSeconds = 60;
    public String recipesUrl = "";             // optional URL returning the recipe JSON array

    // Archfiend tracker settings
    public long rollCost = 666_000L;           // coins per roll - set to your dice's real cost
    public long helmetValue = 4_500_000_000L;  // what you count the helmet as worth
    public String rollRegex = "(?i)archfiend dice.*(rolled|landed)";
    public String coinsRegex = "(?i)archfiend.*?([\\d,]{5,}) coins";
    public String helmetRegex = "(?i)high class archfiend helmet";

    public static Config load() {
        try {
            if (Files.exists(FILE)) return GSON.fromJson(Files.readString(FILE), Config.class);
        } catch (Exception e) { AirflowClient.LOGGER.warn("Could not read config, using defaults", e); }
        Config c = new Config();
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(DIR);
            Files.writeString(FILE, GSON.toJson(this));
        } catch (Exception e) { AirflowClient.LOGGER.warn("Could not save config", e); }
    }
}
