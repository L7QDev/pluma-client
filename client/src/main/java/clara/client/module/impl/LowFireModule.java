package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.NumberSetting;

/**
 * Lowers the first-person burning fire overlay so combat visibility stays clear.
 */
public final class LowFireModule extends Module {
    private final NumberSetting heightOffset = addSetting(
            new NumberSetting("offset", "Rebaixamento do fogo", 0.30f, 0.05f, 0.55f, 0.05f));

    public LowFireModule() {
        super("low_fire", "LowFire", "Abaixa as chamas na tela para manter a visão limpa no PvP.", Category.VISUAL, true);
    }

    public float getYOffset() {
        return isEnabled() ? -heightOffset.getFloat() : 0.0f;
    }
}
