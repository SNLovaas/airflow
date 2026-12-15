package com.airflow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Airflow menu in the SkyHanni (MoulConfig) look: light-gray Minecraft panels with a black outline,
 * category tabs on the left and green/red ON/OFF switches. Drawn by hand, no vanilla widgets.
 */
public final class AirflowScreen extends Screen {
    // ---- Palette ----
    private static final int BLACK = 0xFF000000, FILL = 0xFFC6C6C6, LIGHT = 0xFFFFFFFF, SHADE = 0xFF555555;
    private static final int HOVER = 0xFFD9D9D9, TAB_OFF = 0xFFA4A4A4, TAB_ON = 0xFFE4E4E4, CARD = 0xFFB9B9B9;
    private static final int TEXT = 0xFF404040, MUTED = 0xFF6A6A6A, GOOD = 0xFF1E7A2E, BAD = 0xFFB02020;
    private static final int ON = 0xFF5AC54F, ON_IN = 0xFF33984B, OFF = 0xFFC42430, OFF_IN = 0xFF891E2B, EDGE = 0xFF151517;
    private static final int DIM = 0x8C000000;

    private static final long[] MIN_PRESETS = {1_000_000L, 2_000_000L, 5_000_000L, 10_000_000L, 20_000_000L, 50_000_000L, 100_000_000L};

    private enum Tab {
        TRACKER("Archfiend Tracker"), FUSION_ORDER("Fusion: Buy Order"), FUSION_INSTA("Fusion: Insta Buy"), SETTINGS("Settings");
        final String label;
        Tab(String l) { label = l; }
    }

    private record Hit(int x, int y, int w, int h, Runnable action) { }

    private static Tab tab = Tab.TRACKER;
    private static int scroll = 0;

    private final List<Hit> hits = new ArrayList<>();
    private int mx, my;
    private int visibleRows = 1, totalRows = 0;

    public AirflowScreen() { super(Component.literal("Airflow")); }

    @Override public boolean isPauseScreen() { return false; }

    // ===================================================================== render
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        mx = mouseX; my = mouseY;
        g.fill(0, 0, width, height, DIM);

        int ww = Math.min(width - 16, 470), wh = Math.min(height - 16, 290);
        int wx = (width - ww) / 2, wy = (height - wh) / 2;
        bevel(g, wx, wy, ww, wh, FILL);

        text(g, "Airflow", wx + 10, wy + 8, TEXT);
        text(g, "Hypixel SkyBlock profit tools", wx + 16 + font.width("Airflow"), wy + 8, MUTED);
        smallButton(g, wx + ww - 20, wy + 5, 14, 14, "x", this::onClose);

        // Category tabs (left)
        int tx = wx + 8, ty = wy + 26, tw = 108;
        for (Tab t : Tab.values()) {
            categoryTab(g, t, tx, ty, tw, 22);
            ty += 25;
        }
        text(g, "Open: /airflow", tx, wy + wh - 22, MUTED);
        text(g, "Move HUD: /airflow move", tx - 0, wy + wh - 12, MUTED);

        // Content
        int cx = wx + 124, cy = wy + 26, cw = ww - 132, ch = wh - 34;
        switch (tab) {
            case TRACKER -> drawTracker(g, cx, cy, cw, ch);
            case FUSION_ORDER -> drawFusion(g, cx, cy, cw, ch, Fusion.BuyMode.BUY_ORDER);
            case FUSION_INSTA -> drawFusion(g, cx, cy, cw, ch, Fusion.BuyMode.INSTA_BUY);
            case SETTINGS -> drawSettings(g, cx, cy, cw, ch);
        }
    }

    // ===================================================================== tabs
    private void drawTracker(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Config c = AirflowClient.config;
        heading(g, "High Class Archfiend Tracker", "Profit and loss from doubled and deleted drops", x, y);
        int ty = y + 24;
        int half = (w - 6) / 2;
        compactToggle(g, x, ty, half, "Tracker", c.trackerEnabled, v -> c.trackerEnabled = v);
        compactToggle(g, x + half + 6, ty, half, "Show on screen", c.hudVisible, v -> c.hudVisible = v);
        ty += 26;
        int bw = (w - 9) / 4;
        button(g, x, ty, bw, 18, "Move HUD", () -> Minecraft.getInstance().gui.setScreen(new HudPositionScreen(this)));
        button(g, x + (bw + 3), ty, bw, 18, "View: " + (c.showTotalMode ? "All time" : "Session"),
                () -> { c.showTotalMode = !c.showTotalMode; c.save(); });
        button(g, x + 2 * (bw + 3), ty, bw, 18, "Reset session", () -> AirflowClient.tracker.resetSession());
        button(g, x + 3 * (bw + 3), ty, bw, 18, "Reset all", () -> AirflowClient.tracker.resetTotal());
        ty += 24;

        // Live preview: exactly what the on-screen box shows
        int ph = y + h - ty;
        bevel(g, x, ty, w, ph, 0xFF1B1B1B);
        if (!c.trackerEnabled) {
            text(g, "Tracker is turned off.", x + 8, ty + 8, 0xFFFFFFFF);
            return;
        }
        List<String> lines = TrackerHud.lines();
        int tw = TrackerHud.width(font, lines) + 6, th = lines.size() * TrackerHud.LINE + 6;
        float scale = Math.min(1.0f, Math.min((ph - 8) / (float) th, (w - 8) / (float) tw));
        scale = Math.max(0.5f, scale);
        TrackerHud.draw(g, Minecraft.getInstance(), x + 7, ty + 7, scale, lines, false);
    }

    private void drawFusion(GuiGraphicsExtractor g, int x, int y, int w, int h, Fusion.BuyMode mode) {
        Config c = AirflowClient.config;
        boolean order = mode == Fusion.BuyMode.BUY_ORDER;
        heading(g, order ? "Best Fusion Flips: Buy Order" : "Best Fusion Flips: Insta Buy",
                "Ranked by profit per hour, limited by Bazaar buy and sell volume", x, y);
        button(g, x + w - 58, y, 58, 18, "Refresh", () -> AirflowClient.bazaar.refresh());
        int top = y + 26;
        if (!c.fusionEnabled) { banner(g, x, top, w, "Fusion list is turned off. Enable it in Settings."); return; }

        Bazaar bz = AirflowClient.bazaar;
        Fusion fu = AirflowClient.fusion;
        text(g, trim(bz.status + "  |  " + fu.status, w), x, top, MUTED);
        top += 12;
        text(g, trim("Buy: " + (order ? "buy orders" : "insta buy") + "   Sell: " + (c.sellInstantly ? "insta sell" : "sell offer")
                + "   Tax " + c.bazaarTaxPercent + "%   Market share " + Math.round(c.marketShare * 100) + "%", w), x, top, MUTED);
        top += 14;

        List<Fusion.Result> res = fu.results(mode);
        totalRows = res.size();
        int rowH = 34;
        visibleRows = Math.max(1, (h - (top - y) - 12) / rowH);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, totalRows - visibleRows)));

        if (res.isEmpty()) {
            banner(g, x, top, w, bz.lastUpdate() == 0 || !fu.ready()
                    ? "Waiting for Bazaar prices and recipes..." : "No profitable flips with enough volume right now.");
            return;
        }
        for (int i = 0; i < visibleRows && scroll + i < totalRows; i++) {
            Fusion.Result r = res.get(scroll + i);
            int ry = top + i * rowH;
            bevel(g, x, ry, w, rowH - 3, CARD);
            String perHour = "+" + TrackerHud.coins(r.profitPerHour()) + "/h";
            int pw = font.width(perHour);
            String l1 = (scroll + i + 1) + ". " + r.aQty() + "x " + r.a() + " + " + r.bQty() + "x " + r.b()
                    + " > " + r.outQty() + "x " + r.output();
            text(g, trim(l1, w - pw - 20), x + 7, ry + 5, TEXT);
            text(g, perHour, x + w - 7 - pw, ry + 5, GOOD);
            text(g, trim("Cost " + TrackerHud.coins(r.cost()) + "  Profit +" + TrackerHud.coins(r.profit())
                    + "  ROI " + String.format("%.1f", r.roi()) + "%  ~" + String.format("%.1f", r.fusionsPerHour())
                    + "/h  (limit: " + r.limit() + ")", w - 14), x + 7, ry + 17, MUTED);
        }
        text(g, "Showing " + (scroll + 1) + "-" + Math.min(totalRows, scroll + visibleRows) + " of " + totalRows
                + "  (scroll for more)", x, y + h - 8, MUTED);
    }

    private void drawSettings(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Config c = AirflowClient.config;
        heading(g, "Settings", "Turn features on or off", x, y);
        int ry = y + 24;
        ry = toggle(g, x, ry, w, "Archfiend Tracker", "Count doubled and deleted drops from chat.", c.trackerEnabled, v -> c.trackerEnabled = v);
        ry = toggle(g, x, ry, w, "Show tracker on screen", "Draw the tracker box on your HUD.", c.hudVisible, v -> c.hudVisible = v);
        ry = toggle(g, x, ry, w, "Fusion Flip List", "Load Bazaar prices and rank fusion flips.", c.fusionEnabled, v -> c.fusionEnabled = v);
        ry = toggle(g, x, ry, w, "Only on Hypixel", "Pause everything when not on Hypixel.", c.onlyOnHypixel, v -> c.onlyOnHypixel = v);
        ry = toggle(g, x, ry, w, "Insta sell fusion outputs", "Off = price outputs as a Sell Offer.", c.sellInstantly, v -> c.sellInstantly = v);
        ry = toggle(g, x, ry, w, "Debug chat logging", "Log doubled/deleted chat lines to latest.log.", c.debugChatLog, v -> c.debugChatLog = v);
        int bw = (w - 6) / 3;
        button(g, x, ry + 2, bw, 18, "Min item: " + TrackerHud.coins(c.minItemValue), this::cycleMinValue);
        button(g, x + bw + 3, ry + 2, bw, 18, "Share: " + Math.round(c.marketShare * 100) + "%", this::cycleShare);
        button(g, x + 2 * (bw + 3), ry + 2, bw, 18, "Min flips/h: " + trimNum(c.minFusionsPerHour), this::cycleMinFlips);
        text(g, trim(AirflowClient.pricing.itemsStatus + "  |  " + AirflowClient.pricing.binStatus, w), x, ry + 26, MUTED);
    }

    private static String trimNum(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v); }

    private void cycleShare() {
        Config c = AirflowClient.config;
        double[] presets = {0.05, 0.10, 0.25, 0.50, 1.0};
        double next = presets[0];
        for (double p : presets) if (p > c.marketShare + 1e-9) { next = p; break; }
        c.marketShare = next;
        c.save();
    }

    private void cycleMinFlips() {
        Config c = AirflowClient.config;
        double[] presets = {0.5, 1, 2, 5, 10};
        double next = presets[0];
        for (double p : presets) if (p > c.minFusionsPerHour + 1e-9) { next = p; break; }
        c.minFusionsPerHour = next;
        c.save();
    }

    private void cycleMinValue() {
        Config c = AirflowClient.config;
        long next = MIN_PRESETS[0];
        for (long p : MIN_PRESETS) if (p > c.minItemValue) { next = p; break; }
        c.minItemValue = next;
        c.save();
    }

    // ===================================================================== widgets
    private void heading(GuiGraphicsExtractor g, String title, String sub, int x, int y) {
        text(g, title, x, y, TEXT);
        text(g, trim(sub, Math.max(40, width)), x, y + 11, MUTED);
    }

    private void banner(GuiGraphicsExtractor g, int x, int y, int w, String msg) {
        bevel(g, x, y, w, 20, CARD);
        text(g, trim(msg, w - 12), x + 6, y + 6, TEXT);
    }

    private void categoryTab(GuiGraphicsExtractor g, Tab t, int x, int y, int w, int h) {
        boolean sel = t == tab, hover = over(x, y, w, h);
        bevel(g, x, y, w, h, sel ? TAB_ON : (hover ? HOVER : TAB_OFF));
        text(g, trim(t.label, w - 12), x + 6, y + (h - 8) / 2, sel ? 0xFF000000 : TEXT);
        hits.add(new Hit(x, y, w, h, () -> { tab = t; scroll = 0; }));
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, Runnable action) {
        bevel(g, x, y, w, h, over(x, y, w, h) ? HOVER : FILL);
        String s = trim(label, w - 6);
        text(g, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, TEXT);
        hits.add(new Hit(x, y, w, h, action));
    }

    private void smallButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, Runnable action) {
        button(g, x, y, w, h, label, action);
    }

    private void drawSwitch(GuiGraphicsExtractor g, int x, int y, boolean on) {
        g.fill(x, y, x + 12, y + 14, EDGE);
        g.fill(x + 1, y + 1, x + 11, y + 13, on ? ON_IN : OFF_IN);
        g.fill(x + 2, y + 2, x + 10, y + 11, on ? ON : OFF);
    }

    private void compactToggle(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean value, Consumer<Boolean> set) {
        boolean hover = over(x, y, w, 22);
        bevel(g, x, y, w, 22, hover ? HOVER : CARD);
        text(g, trim(label, w - 54), x + 6, y + 7, TEXT);
        String state = value ? "ON" : "OFF";
        text(g, state, x + w - 20 - font.width(state), y + 7, value ? GOOD : BAD);
        drawSwitch(g, x + w - 16, y + 4, value);
        hits.add(new Hit(x, y, w, 22, () -> { set.accept(!value); AirflowClient.config.save(); }));
    }

    private int toggle(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, boolean value, Consumer<Boolean> set) {
        boolean hover = over(x, y, w, 26);
        bevel(g, x, y, w, 26, hover ? HOVER : CARD);
        text(g, label, x + 7, y + 5, TEXT);
        text(g, trim(desc, w - 70), x + 7, y + 15, MUTED);
        String state = value ? "ON" : "OFF";
        text(g, state, x + w - 24 - font.width(state), y + 9, value ? GOOD : BAD);
        drawSwitch(g, x + w - 20, y + 6, value);
        hits.add(new Hit(x, y, w, 26, () -> { set.accept(!value); AirflowClient.config.save(); }));
        return y + 29;
    }

    // ===================================================================== input
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (event.x() >= h.x && event.x() < h.x + h.w && event.y() >= h.y && event.y() < h.y + h.h) {
                    h.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (tab == Tab.FUSION_ORDER || tab == Tab.FUSION_INSTA) {
            scroll = Math.max(0, Math.min(scroll - (int) Math.signum(scrollY), Math.max(0, totalRows - visibleRows)));
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    // ===================================================================== helpers
    private boolean over(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    /** Vanilla-style raised panel: black outline, white top/left edge, dark bottom/right edge. */
    private void bevel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, BLACK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, LIGHT);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, SHADE);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, SHADE);
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Component.literal(s).getVisualOrderText(), x, y, color, false);
    }

    private String trim(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        while (s.length() > 1 && font.width(s + "...") > maxW) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static String name(String id) {
        if (id == null) return "?";
        String s = id.startsWith("SHARD_") ? id.substring(6) : id;
        StringBuilder b = new StringBuilder();
        for (String w : s.split("_"))
            if (!w.isEmpty()) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase()).append(' ');
        return b.toString().trim();
    }

    private static String coins(long v) { return TrackerHud.coins(v); }
}
