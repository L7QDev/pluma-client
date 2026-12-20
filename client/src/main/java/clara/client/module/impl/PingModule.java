package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;

public final class PingModule extends HudModule {
    private int tickCounter;
    private int livePing;
    private int lastDisplayed = Integer.MIN_VALUE;
    private String cachedText = "0 ms";

    public PingModule() {
        super("ping", "Ping", "Exibe a lat\u00eancia atual em milissegundos no servidor.", false, 82.0f, 8.0f);
    }

    @Override
    public void onTick() {
        if ((tickCounter++ % 10) == 0) {
            livePing = MinecraftBridge.get().getPing();
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        int ping = (livePing == 0 && previewMode) ? 22 : livePing;
        if (ping != lastDisplayed) {
            lastDisplayed = ping;
            cachedText = ping + " ms";
        }
        renderPill(cachedText);
    }
}
