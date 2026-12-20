package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.NumberSetting;

/**
 * Controls camera shake intensity on damage (NoHurtCam when intensity = 0.0).
 */
public final class HurtCamModule extends Module {
    private final NumberSetting intensity = addSetting(
            new NumberSetting("intensity", "Intensidade do tremor", 0.0f, 0.0f, 1.0f, 0.05f));

    public HurtCamModule() {
        super("hurt_cam", "NoHurtCam", "Reduz ou remove o tremor da câmera ao receber dano.", Category.VISUAL, false);
    }

    public float getShakeMultiplier() {
        return isEnabled() ? intensity.getFloat() : 1.0f;
    }
}
