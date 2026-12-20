package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.NumberSetting;
import org.lwjgl.opengl.GL11;

/**
 * Lunar-style Fog Control: removes or pushes back distance/underwater fog for crisp clarity.
 */
public final class FogControlModule extends Module {
    private final BooleanSetting disableFog = addSetting(
            new BooleanSetting("disable_fog", "Desativar neblina totalmente", true));
    private final NumberSetting distanceMultiplier = addSetting(
            new NumberSetting("distance_mul", "Multiplicador de distância", 2.5f, 1.0f, 6.0f, 0.25f));

    public FogControlModule() {
        super("fog_control", "ClearFog", "Remove ou afasta a neblina para maior visibilidade no mapa.", Category.VISUAL, false);
    }

    public void onPostSetupFog(int startCoords) {
        if (!isEnabled()) {
            return;
        }
        if (disableFog.isEnabled()) {
            GL11.glFogf(GL11.GL_FOG_START, 10000.0f);
            GL11.glFogf(GL11.GL_FOG_END, 20000.0f);
            GL11.glDisable(GL11.GL_FOG);
        } else {
            float mul = distanceMultiplier.getFloat();
            GL11.glFogf(GL11.GL_FOG_START, 64.0f * mul);
            GL11.glFogf(GL11.GL_FOG_END, 192.0f * mul);
        }
    }
}
