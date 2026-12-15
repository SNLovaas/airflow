package com.airflow;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** High Class Archfiend profit/loss tracker, fed by chat messages. */
public final class Tracker {
    public static final class Stats {
        public long rolls, cost, coinIncome, helmets, helmetValue;
        public long profit() { return coinIncome + helmetValue - cost; }
    }

    private static final Gson GSON = new Gson();
    private static final Path FILE = Config.DIR.resolve("tracker.json");
    // Skip normal player chat like "Name: message" so people can't spoof lines.
    private static final Pattern PLAYER_CHAT = Pattern.compile("^(\\[[^\\]]+\\] )*\\w{1,16}: ");

    public Stats session = new Stats();
    public Stats total = new Stats();
    private final Config cfg;
    private String cachedFor = "";
    private Pattern roll, coins, helmet;

    public Tracker(Config cfg) {
        this.cfg = cfg;
        try { if (Files.exists(FILE)) total = GSON.fromJson(Files.readString(FILE), Stats.class); }
        catch (Exception ignored) { }
    }

    private void compile() {
        String key = cfg.rollRegex + "|" + cfg.coinsRegex + "|" + cfg.helmetRegex;
        if (key.equals(cachedFor)) return;
        cachedFor = key;
        roll = safe(cfg.rollRegex); coins = safe(cfg.coinsRegex); helmet = safe(cfg.helmetRegex);
    }
    private static Pattern safe(String r) {
        try { return Pattern.compile(r); } catch (Exception e) { return null; }
    }

    public void onChat(String line) {
        if (!cfg.trackerEnabled) return;
        line = line.strip();
        String low = line.toLowerCase();
        if (cfg.debugChatLog && (low.contains("archfiend") || low.contains("dice")))
            AirflowClient.LOGGER.info("[tracker-debug] {}", line);
        if (PLAYER_CHAT.matcher(line).find()) return;
        compile();

        if (roll != null && roll.matcher(line).find()) add(s -> { s.rolls++; s.cost += cfg.rollCost; });
        if (coins != null) {
            Matcher m = coins.matcher(line);
            if (m.find()) {
                try { long v = Long.parseLong(m.group(1).replace(",", "")); add(s -> s.coinIncome += v); }
                catch (NumberFormatException ignored) { }
            }
        }
        if (helmet != null && helmet.matcher(line).find()) add(s -> { s.helmets++; s.helmetValue += cfg.helmetValue; });
        save();
    }

    private void add(java.util.function.Consumer<Stats> f) { f.accept(session); f.accept(total); }

    public void resetSession() { session = new Stats(); }
    public void resetTotal() { total = new Stats(); session = new Stats(); save(); }

    public void save() {
        try { Files.createDirectories(Config.DIR); Files.writeString(FILE, GSON.toJson(total)); }
        catch (Exception ignored) { }
    }
}
