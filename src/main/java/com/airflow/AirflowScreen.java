package com.airflow;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Airflow hub. Drawn by hand in the "SBO Dark" look: dark panels, cyan title, blue accent,
 * sidebar tabs, cards and switches. No vanilla widgets, so it looks the same at any GUI scale.
 */
public final class AirflowScreen extends Screen {
    // ---- Palette (same values as SBO Dark) ----
    private static final int BG = 0xFF1E1F22, PANEL = 0xFF2B2D31, CARD = 0xFF26282C, CARD_HOVER = 0xFF2A2C31;
    private static final int BORDER = 0xFF3F4147, BORDER_HOVER = 0xFF5A5D66;
    private static final int TEXT = 0xFFF2F3F5, SUBTLE = 0xFFB5BAC1, MUTED = 0xFF949BA4;
    private static final int TITLE = 0xFF55FFFF, ACCENT = 0xFF006EFA, ACCENT_SOFT = 0x4D006EFA;
    private static final int OK = 0xFF57C96B, BAD = 0xFFEE5C5C;
    private static final int CONTROL = 0xFF3C3F45, CONTROL_HOVER = 0xFF4A4E55, CONTROL_BORDER = 0xFF55595F;
    private static final int BACKDROP = 0x8C000000, WHITE = 0xFFFFFFFF;

    private enum Tab {
        TRACKER("Archfiend Tracker", "A", 0xFFF0B232),
        FUSION_ORDER("Fusion: Buy Order", "B", 0xFF57C96B),
        FUSION_INSTA("Fusion: Insta Buy", "I", 0xFF55FFFF),
        SETTINGS("Settings", "S", 0xFFB5BAC1);
        final String label, icon; final int color;
        Tab(String l, String i, int c) { label = l; icon = i; color = c; }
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
        g.fill(0, 0, width, height, BACKDROP);

        int ww = Math.min(width - 16, 440), wh = Math.min(height - 16, 270);
        int wx = (width - ww) / 2, wy = (height - wh) / 2;
        box(g, wx, wy, ww, wh, BG, BORDER);

        // Header
        g.fill(wx, wy, wx + ww, wy + 26, PANEL);
        g.fill(wx, wy + 26, wx + ww, wy + 27, BORDER);
        text(g, "Airflow", wx + 10, wy + 9, TITLE);
        text(g, "Hypixel SkyBlock profit tools", wx + 10 + font.width("Airflow") + 8, wy + 9, MUTED);
        closeButton(g, wx + ww - 22, wy + 5);

        // Sidebar
        int sbW = 112, sbTop = wy + 27;
        g.fill(wx, sbTop, wx + sbW, wy + wh, PANEL);
        g.fill(wx + sbW, sbTop, wx + sbW + 1, wy + wh, BORDER);
        int ty = sbTop + 8;
        for (Tab t : Tab.values()) {
            sidebarTab(g, t, wx + 6, ty, sbW - 12, 24);
            ty += 28;
        }
        text(g, "Open with /airflow", wx + 10, wy + wh - 14, MUTED);

        // Content
        int cx = wx + sbW + 10, cy = sbTop + 10, cw = ww - sbW - 20, ch = wh - 27 - 20;
        switch (tab) {
            case TRACKER -> drawTracker(g, cx, cy, cw, ch);
            case FUSION_ORDER -> drawFusion(g, cx, cy, cw, ch, Fusion.BuyMode.BUY_ORDER);
            case FUSION_INSTA -> drawFusion(g, cx, cy, cw, ch, Fusion.BuyMode.INSTA_BUY);
            case SETTINGS -> drawSettings(g, cx, cy, cw, ch);
        }
    }

    // ===================================================================== tabs
    private void drawTracker(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        heading(g, "Archfiend Tracker", "High Class Archfiend profit and loss", x, y);
        int top = y + 26;
        if (!AirflowClient.config.trackerEnabled) {
            banner(g, x, top, w, "Tracker is turned off. Enable it in Settings.");
            return;
        }
        Tracker t = AirflowClient.tracker;
        int cw = (w - 8) / 2, ch = Math.min(h - 26 - 28, 130);
        statCard(g, x, top, cw, ch, "This session", t.session);
        statCard(g, x + cw + 8, top, cw, ch, "All time", t.total);
        int by = top + ch + 8;
        button(g, x, by, 100, 18, "Reset session", () -> t.resetSession());
        button(g, x + 106, by, 100, 18, "Reset all time", () -> t.resetTotal());
    }

    private void statCard(GuiGraphicsExtractor g, int x, int y, int w, int h, String title, Tracker.Stats s) {
        box(g, x, y, w, h, CARD, BORDER);
        text(g, title, x + 8, y + 7, TITLE);
        int ry = y + 22;
        row(g, x + 8, ry, w - 16, "Rolls", String.valueOf(s.rolls), TEXT); ry += 12;
        row(g, x + 8, ry, w - 16, "Spent", coins(s.cost), TEXT); ry += 12;
        row(g, x + 8, ry, w - 16, "Coins won", coins(s.coinIncome), TEXT); ry += 12;
        row(g, x + 8, ry, w - 16, "Helmets", String.valueOf(s.helmets), TEXT); ry += 12;
        row(g, x + 8, ry, w - 16, "Helmet value", coins(s.helmetValue), TEXT); ry += 16;
        g.fill(x + 8, ry - 4, x + w - 8, ry - 3, BORDER);
        long p = s.profit();
        text(g, p >= 0 ? "Profit" : "Loss", x + 8, ry + 2, MUTED);
        String v = (p >= 0 ? "+" : "-") + coins(Math.abs(p));
        text(g, v, x + w - 8 - font.width(v), ry + 2, p >= 0 ? OK : BAD);
    }

    private void drawFusion(GuiGraphicsExtractor g, int x, int y, int w, int h, Fusion.BuyMode mode) {
        Config c = AirflowClient.config;
        boolean order = mode == Fusion.BuyMode.BUY_ORDER;
        heading(g, order ? "Fusion Flips: Buy Order" : "Fusion Flips: Insta Buy",
                "Inputs bought with " + (order ? "buy orders" : "insta buy") + ", sold by "
                        + (c.sellInstantly ? "insta sell" : "sell offer"), x, y);
        button(g, x + w - 60, y, 60, 18, "Refresh", () -> AirflowClient.bazaar.refresh());
        int top = y + 26;
        if (!c.fusionEnabled) { banner(g, x, top, w, "Fusion list is turned off. Enable it in Settings."); return; }

        Bazaar bz = AirflowClient.bazaar;
        Fusion fu = AirflowClient.fusion;
        text(g, trim(bz.status + "  |  " + fu.status, w), x, top, MUTED);
        top += 14;

        List<Fusion.Result> res = fu.compute(bz.prices(), mode, c);
        totalRows = res.size();
        int rowH = 32;
        visibleRows = Math.max(1, (h - (top - y) - 12) / rowH);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, totalRows - visibleRows)));

        if (res.isEmpty()) { banner(g, x, top, w, "Nothing to show yet. Waiting for prices or recipes."); return; }
        for (int i = 0; i < visibleRows && scroll + i < totalRows; i++) {
            Fusion.Result r = res.get(scroll + i);
            Fusion.Recipe rc = r.r();
            int ry = top + i * rowH;
            box(g, x, ry, w, rowH - 3, CARD, BORDER);
            String l1 = (scroll + i + 1) + ". " + rc.aQty + "x " + name(rc.a) + " + " + rc.bQty + "x " + name(rc.b)
                    + " > " + rc.outputQty + "x " + name(rc.output);
            String profit = (r.profit() >= 0 ? "+" : "-") + coins(Math.round(Math.abs(r.profit())));
            int pw = font.width(profit);
            text(g, trim(l1, w - pw - 24), x + 7, ry + 5, TEXT);
            text(g, "Cost " + coins(Math.round(r.cost())) + "  -  Revenue " + coins(Math.round(r.revenue()))
                    + "  -  ROI " + String.format("%.1f", r.roi()) + "%", x + 7, ry + 16, MUTED);
            text(g, profit, x + w - 7 - pw, ry + 5, r.profit() >= 0 ? OK : BAD);
        }
        String foot = "Showing " + (scroll + 1) + "-" + Math.min(totalRows, scroll + visibleRows) + " of " + totalRows + "  (scroll to see more)";
        text(g, foot, x, y + h - 8, MUTED);
    }

    private void drawSettings(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Config c = AirflowClient.config;
        heading(g, "Settings", "Turn features on or off", x, y);
        int ry = y + 26;
        ry = toggle(g, x, ry, w, "Archfiend Tracker", "Count dice rolls, coins and helmets from chat.", c.trackerEnabled, v -> c.trackerEnabled = v);
        ry = toggle(g, x, ry, w, "Fusion Flip List", "Load Bazaar prices and rank fusion flips.", c.fusionEnabled, v -> c.fusionEnabled = v);
        ry = toggle(g, x, ry, w, "Only on Hypixel", "Pause everything when not on Hypixel.", c.onlyOnHypixel, v -> c.onlyOnHypixel = v);
        ry = toggle(g, x, ry, w, "Insta sell outputs", "Off = price outputs as a Sell Offer.", c.sellInstantly, v -> c.sellInstantly = v);
        ry = toggle(g, x, ry, w, "Debug chat logging", "Log Archfiend/dice chat lines to latest.log.", c.debugChatLog, v -> c.debugChatLog = v);
        text(g, trim("More options (roll cost, tax, regex): config/airflow/config.json", w), x, ry + 2, MUTED);
    }

    // ===================================================================== widgets
    private void heading(GuiGraphicsExtractor g, String title, String sub, int x, int y) {
        text(g, title, x, y, TEXT);
        text(g, sub, x, y + 11, MUTED);
    }

    private void banner(GuiGraphicsExtractor g, int x, int y, int w, String msg) {
        g.fill(x, y, x + w, y + 20, 0x24006EFA);
        g.fill(x, y, x + w, y + 1, 0x80006EFA); g.fill(x, y + 19, x + w, y + 20, 0x80006EFA);
        g.fill(x, y, x + 1, y + 20, 0x80006EFA); g.fill(x + w - 1, y, x + w, y + 20, 0x80006EFA);
        text(g, trim(msg, w - 12), x + 6, y + 6, 0xFFBCD9FF);
    }

    private void row(GuiGraphicsExtractor g, int x, int y, int w, String label, String value, int color) {
        text(g, label, x, y, MUTED);
        text(g, value, x + w - font.width(value), y, color);
    }

    private void sidebarTab(GuiGraphicsExtractor g, Tab t, int x, int y, int w, int h) {
        boolean sel = t == tab, hover = over(x, y, w, h);
        if (sel) { g.fill(x, y, x + w, y + h, ACCENT_SOFT); g.fill(x, y, x + 2, y + h, ACCENT); }
        else if (hover) g.fill(x, y, x + w, y + h, CARD_HOVER);
        g.fill(x + 8, y + 5, x + 22, y + 19, t.color);
        text(g, t.icon, x + 8 + (14 - font.width(t.icon)) / 2, y + 8, 0xFF1A1206);
        text(g, trim(t.label, w - 32), x + 28, y + 8, sel ? WHITE : SUBTLE);
        hits.add(new Hit(x, y, w, h, () -> { tab = t; scroll = 0; }));
    }

    private void closeButton(GuiGraphicsExtractor g, int x, int y) {
        boolean hover = over(x, y, 16, 16);
        if (hover) g.fill(x, y, x + 16, y + 16, 0xFFDA373C);
        text(g, "x", x + 6, y + 4, hover ? WHITE : SUBTLE);
        hits.add(new Hit(x, y, 16, 16, this::onClose));
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, Runnable action) {
        box(g, x, y, w, h, over(x, y, w, h) ? CONTROL_HOVER : CONTROL, CONTROL_BORDER);
        text(g, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, TEXT);
        hits.add(new Hit(x, y, w, h, action));
    }

    private int toggle(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, boolean value, Consumer<Boolean> set) {
        boolean hover = over(x, y, w, 28);
        box(g, x, y, w, 28, hover ? CARD_HOVER : CARD, hover ? BORDER_HOVER : BORDER);
        text(g, label, x + 8, y + 5, TEXT);
        text(g, trim(desc, w - 60), x + 8, y + 16, MUTED);
        int sx = x + w - 34, sy = y + 8;
        g.fill(sx, sy, sx + 26, sy + 12, value ? ACCENT : CONTROL);
        int kx = value ? sx + 15 : sx + 1;
        g.fill(kx, sy + 1, kx + 10, sy + 11, WHITE);
        hits.add(new Hit(x, y, w, 28, () -> { set.accept(!value); AirflowClient.config.save(); }));
        return y + 32;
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

    private void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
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

    private static String coins(long v) {
        long a = Math.abs(v);
        String sign = v < 0 ? "-" : "";
        if (a >= 1_000_000_000L) return sign + String.format("%.2fB", a / 1e9);
        if (a >= 1_000_000L) return sign + String.format("%.2fM", a / 1e6);
        if (a >= 1_000L) return sign + String.format("%.1fk", a / 1e3);
        return sign + a;
    }
}
