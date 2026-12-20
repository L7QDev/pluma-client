package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

/**
 * Compact Coordinates + Cardinal Direction HUD widget with zero-allocation string caching.
 */
public final class CoordsModule extends HudModule {
    private static final String[] DIRS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private final BooleanSetting showDirection = addSetting(
            new BooleanSetting("direction", "Mostrar dire\u00e7\u00e3o cardeal", true));

    private int lastX = Integer.MIN_VALUE;
    private int lastY = Integer.MIN_VALUE;
    private int lastZ = Integer.MIN_VALUE;
    private String cachedLine = "X: 0  Y: 64  Z: 0";
    private int cachedLineW = 72;

    public CoordsModule() {
        super("coords", "Coordenadas", "Exibe posi\u00e7\u00e3o X, Y, Z e dire\u00e7\u00e3o cardeal atual.", true, 8.0f, 170.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        MinecraftBridge b = MinecraftBridge.get();
        boolean hasP = b.hasPlayer();
        int ix = hasP ? (int) Math.floor(b.getPlayerX()) : 124;
        int iy = hasP ? (int) Math.floor(b.getPlayerY()) : 64;
        int iz = hasP ? (int) Math.floor(b.getPlayerZ()) : -308;
        float yaw = hasP ? b.getPlayerYaw() : 180.0f;

        if (ix != lastX || iy != lastY || iz != lastZ) {
            lastX = ix;
            lastY = iy;
            lastZ = iz;
            cachedLine = "X: " + ix + "  Y: " + iy + "  Z: " + iz;
            cachedLineW = Render2D.textWidth(cachedLine);
        }

        float normYaw = ((yaw % 360.0f) + 360.0f) % 360.0f;
        String dir = DIRS[Math.round(normYaw / 45.0f) & 7];

        boolean showDir = showDirection.isEnabled();
        float w = Math.max(96.0f, cachedLineW + (showDir ? 32.0f : 16.0f));
        float h = 20.0f;
        setDimensions(w, h);

        if (showBackground.isEnabled()) {
            if (showBorder.isEnabled()) {
                int border = Animation.lerpColor(0x48EDFFF8, Animation.withAlpha(Render2D.getAccent(), 105), 0.35f);
                Render2D.drawRoundedRectBorder(0.0f, 0.0f, w, h, 4.0f, 0.75f, 0xAD081112, border);
            } else {
                Render2D.drawRoundedRect(0.0f, 0.0f, w, h, 4.0f, 0xAD081112);
            }
        }
        Render2D.drawText(cachedLine, 7.0f, 6.0f, resolveTextColor());
        if (showDir) {
            int dw = Render2D.textWidth(dir);
            Render2D.drawText(dir, w - dw - 7.0f, 6.0f, Render2D.getAccent());
        }
    }
}
