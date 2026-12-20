package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;

/**
 * Displays the currently equipped Minecraft 1.8.9 Resource Pack name (polled at 1 Hz).
 */
public final class PackDisplayModule extends HudModule {
    private int tickCounter;
    private String lastRaw = "";
    private String cachedText = "Pack: Default";

    public PackDisplayModule() {
        super("pack_display", "PackDisplay", "Mostra o nome do Resource Pack atualmente equipado.", false, 154.0f, 184.0f);
    }

    @Override
    public void onTick() {
        if ((tickCounter++ % 20) == 0) {
            String pack = MinecraftBridge.get().getActiveResourcePackName();
            if (!pack.equals(lastRaw)) {
                lastRaw = pack;
                String trimmed = pack.length() > 24 ? (pack.substring(0, 22) + "..") : pack;
                cachedText = "Pack: " + trimmed;
            }
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        renderPill(cachedText);
    }
}
