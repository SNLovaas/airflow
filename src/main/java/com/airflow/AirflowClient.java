package com.airflow;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AirflowClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("airflow");

    public static Config config;
    public static Tracker tracker;
    public static Bazaar bazaar;
    public static Fusion fusion;

    private static volatile boolean openRequested = false;
    private long nextRefresh = 0;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        tracker = new Tracker(config);
        bazaar = new Bazaar();
        fusion = new Fusion();
        fusion.loadFromDisk();
        fusion.downloadRecipes(config.recipesUrl);

        // /airflow opens the UI. The screen is opened on the next tick because the chat
        // screen closes right after a command runs and would otherwise replace it.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(ClientCommands.literal("airflow").executes(ctx -> {
                    openRequested = true;
                    return 1;
                })));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (openRequested) {
                openRequested = false;
                mc.gui.setScreen(new AirflowScreen());
            }
            if (config.fusionEnabled && active(mc) && System.currentTimeMillis() >= nextRefresh) {
                nextRefresh = System.currentTimeMillis() + Math.max(30, config.refreshSeconds) * 1000L;
                bazaar.refresh();
            }
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && active(Minecraft.getInstance())) tracker.onChat(message.getString());
        });
    }

    /** True when features should run (always, unless "Only on Hypixel" is on). */
    public static boolean active(Minecraft mc) {
        if (!config.onlyOnHypixel) return true;
        var server = mc.getCurrentServer();
        return server != null && server.ip != null && server.ip.toLowerCase().contains("hypixel");
    }
}
