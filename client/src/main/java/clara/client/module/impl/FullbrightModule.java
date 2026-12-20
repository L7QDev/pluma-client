package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;

public final class FullbrightModule extends Module {
    private float previousGamma = 1.0f;

    public FullbrightModule() {
        super("fullbright", "Fullbright", "Ilumina cavernas e ambientes escuros sem custo de iluminação dinâmica.", Category.VISUAL, true);
    }

    @Override
    protected void onEnable() {
        MinecraftBridge b = MinecraftBridge.get();
        if (b.isInitialized()) {
            float g = b.getGamma();
            if (g < 10.0f) {
                previousGamma = g;
            }
            b.setGamma(16.0f);
        }
    }

    @Override
    public void onTick() {
        MinecraftBridge b = MinecraftBridge.get();
        if (b.getGamma() < 15.0f) {
            b.setGamma(16.0f);
        }
    }

    @Override
    protected void onDisable() {
        MinecraftBridge b = MinecraftBridge.get();
        if (b.isInitialized()) {
            b.setGamma(Math.max(0.0f, Math.min(1.5f, previousGamma)));
        }
    }
}
