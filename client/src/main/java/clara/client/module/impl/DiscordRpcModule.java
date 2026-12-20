package clara.client.module.impl;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.discord.DiscordRpcManager;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;

/**
 * Displays live Pluma Client Rich Presence on the player's Discord profile
 * (Main Menu / Singleplayer / Multiplayer server IP + elapsed session timer).
 */
public final class DiscordRpcModule extends Module {
    private final BooleanSetting showServerIp = addSetting(
            new BooleanSetting("show_server", "Mostrar IP do servidor", true));
    private final BooleanSetting showElapsed = addSetting(
            new BooleanSetting("show_elapsed", "Mostrar tempo jogado", true));
    private final BooleanSetting showLoader = addSetting(
            new BooleanSetting("show_loader", "Mostrar loader (OptiFine/Forge)", true));

    private int tickCounter = 20;

    public DiscordRpcModule() {
        super("discord_rpc", "Discord RPC", "Exibe no seu perfil do Discord que você está jogando no Pluma Client.", Category.PERFORMANCE, true);
    }

    @Override
    protected void onEnable() {
        tickCounter = 20;
        pushSnapshot();
    }

    @Override
    protected void onDisable() {
        DiscordRpcManager rpc = ClaraClient.get().getDiscordRpcManager();
        if (rpc != null) {
            rpc.updatePresence(false, "", "", false);
        }
    }

    @Override
    public void onTick() {
        if (++tickCounter < 20) {
            return;
        }
        tickCounter = 0;
        pushSnapshot();
    }

    public void pushSnapshot() {
        DiscordRpcManager rpc = ClaraClient.get().getDiscordRpcManager();
        if (rpc == null) {
            return;
        }
        if (!isEnabled()) {
            rpc.updatePresence(false, "", "", false);
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        String details;
        if (!b.hasWorld()) {
            details = "No Menu Principal";
        } else {
            String server = b.getServerAddress();
            if ("Singleplayer".equals(server) || "Menu".equals(server) || server == null || server.isEmpty()) {
                details = "Jogando Singleplayer";
            } else if (showServerIp.isEnabled()) {
                details = "Jogando em " + server;
            } else {
                details = "Jogando Multiplayer";
            }
        }
        String state;
        if (showLoader.isEnabled()) {
            String loaderShort = b.isForgeLoaded() ? "Forge" : (b.isOptiFineLoaded() ? "OptiFine" : "Standalone");
            state = "Pluma Client 1.8.9 \u2022 " + loaderShort;
        } else {
            state = "Pluma Client 1.8.9";
        }
        rpc.updatePresence(true, details, state, showElapsed.isEnabled());
    }
}
