package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;

/**
 * Lunar-style Speedometer / Momentum HUD measuring live player speed in blocks per second.
 */
public final class MomentumModule extends HudModule {
    private final BooleanSetting includeY = addSetting(
            new BooleanSetting("include_y", "Incluir eixo vertical (3D)", false));

    private double smoothedBps;
    private int lastCents = -1;
    private String cachedText = "0.00 b/s";

    public MomentumModule() {
        super("momentum", "Speedometer", "Mede sua velocidade de movimento em blocos por segundo.", false, 154.0f, 118.0f);
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.hasPlayer()) {
            smoothedBps = 0.0;
            return;
        }
        double[] pos = b.getPlayerPos();
        double[] prev = b.getPlayerPrevPos();
        double dx = pos[0] - prev[0];
        double dy = includeY.isEnabled() ? (pos[1] - prev[1]) : 0.0;
        double dz = pos[2] - prev[2];
        double instBps = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0;
        smoothedBps = smoothedBps * 0.65 + instBps * 0.35;
    }

    @Override
    protected void renderHud(boolean previewMode) {
        double val = (previewMode && smoothedBps < 0.05) ? 5.61 : smoothedBps;
        int cents = (int) Math.round(val * 100.0);
        if (cents != lastCents) {
            lastCents = cents;
            cachedText = String.format("%.2f b/s", cents * 0.01);
        }
        renderPill(cachedText);
    }
}
