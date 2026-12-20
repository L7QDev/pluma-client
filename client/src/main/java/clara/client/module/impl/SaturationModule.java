package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;

/**
 * Displays live player hunger level and hidden saturation value (polled on tick, cached text).
 */
public final class SaturationModule extends HudModule {
    private int liveFood = 20;
    private int liveSatTenths = 60;
    private int lastFood = -1;
    private int lastSatTenths = -1;
    private String cachedText = "Fome 20 \u2022 Sat 6.0";

    public SaturationModule() {
        super("saturation", "Saturation", "Exibe fome e n\u00edvel real de satura\u00e7\u00e3o do personagem.", false, 154.0f, 140.0f);
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        if (b.hasPlayer()) {
            liveFood = b.getFoodLevel();
            liveSatTenths = Math.round(b.getFoodSaturation() * 10.0f);
        } else {
            liveFood = 20;
            liveSatTenths = 60;
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        if (liveFood != lastFood || liveSatTenths != lastSatTenths) {
            lastFood = liveFood;
            lastSatTenths = liveSatTenths;
            cachedText = "Fome " + liveFood + " \u2022 Sat " + (liveSatTenths / 10) + "." + Math.abs(liveSatTenths % 10);
        }
        renderPill(cachedText);
    }
}
