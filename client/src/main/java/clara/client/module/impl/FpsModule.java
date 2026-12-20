package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;

public final class FpsModule extends HudModule {
    private int lastFps = Integer.MIN_VALUE;
    private String cachedText = "0 FPS";

    public FpsModule() {
        super("fps", "FPS", "Exibe a taxa de quadros por segundo em tempo real.", true, 8.0f, 8.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        int raw = MinecraftBridge.get().getFps();
        int fps = raw > 0 ? raw : (previewMode ? 240 : 0);
        if (fps != lastFps) {
            lastFps = fps;
            cachedText = fps + " FPS";
        }
        renderPill(cachedText);
    }
}
