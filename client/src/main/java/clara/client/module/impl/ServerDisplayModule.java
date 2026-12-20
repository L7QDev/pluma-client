package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;

public final class ServerDisplayModule extends HudModule {
    private int tickCounter;
    private String cachedIp = "Singleplayer";

    public ServerDisplayModule() {
        super("server_ip", "Server IP", "Mostra o endere\u00e7o do servidor conectado no HUD.", false, 82.0f, 30.0f);
    }

    @Override
    public void onTick() {
        if ((tickCounter++ % 20) == 0) {
            cachedIp = MinecraftBridge.get().getServerAddress();
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        renderPill(cachedIp);
    }
}
