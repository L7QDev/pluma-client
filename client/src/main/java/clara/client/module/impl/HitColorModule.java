package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

import java.nio.FloatBuffer;

/**
 * Lunar-style HitColor: customizes the tint color and opacity of damaged entities in RendererLivingEntity.
 */
public final class HitColorModule extends Module {
    private final ModeSetting colorPreset = addSetting(
            new ModeSetting("color", "Cor do impacto", "Tema Pluma", "Tema Pluma", "Vermelho", "Ciano", "Roxo", "Branco", "Chroma"));
    private final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Opacidade do flash", 0.38f, 0.10f, 0.85f, 0.05f));

    public HitColorModule() {
        super("hit_color", "HitColor", "Personaliza a cor e opacidade do flash ao acertar inimigos.", Category.PVP, false);
    }

    public void applyToTexEnvBuffer(FloatBuffer buf) {
        if (!isEnabled() || buf == null || buf.capacity() < 4) {
            return;
        }
        int argb = resolveColor();
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        float a = opacity.getFloat();
        buf.clear();
        buf.put(r);
        buf.put(g);
        buf.put(b);
        buf.put(a);
        buf.flip();
    }

    private int resolveColor() {
        if (colorPreset.is("Vermelho")) return 0xFFFF2A3C;
        if (colorPreset.is("Ciano")) return 0xFF22D3EE;
        if (colorPreset.is("Roxo")) return 0xFFC084FC;
        if (colorPreset.is("Branco")) return 0xFFFFFFFF;
        if (colorPreset.is("Chroma")) return Animation.chromaColor(1.0f, 0.75f, 1.0f, 0L);
        return Render2D.getAccent();
    }
}
