package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;
import org.lwjgl.opengl.GL11;

/**
 * Customizes the 3D targeted block selection box color, opacity, and line width.
 */
public final class BlockOutlineModule extends Module {
    private final ModeSetting colorMode = addSetting(
            new ModeSetting("color", "Cor do contorno", "Tema Pluma", "Tema Pluma", "Branco", "Ciano", "Chroma", "Preto"));
    private final NumberSetting lineWidth = addSetting(
            new NumberSetting("line_width", "Espessura da linha", 2.5f, 1.0f, 6.0f, 0.5f));
    private final NumberSetting opacity = addSetting(
            new NumberSetting("opacity", "Opacidade", 0.85f, 0.15f, 1.0f, 0.05f));

    public BlockOutlineModule() {
        super("block_outline", "BlockOutline", "Personaliza cor, espessura e opacidade da borda de blocos.", Category.VISUAL, false);
    }

    public void applyOutline(float defaultWidth) {
        if (!isEnabled()) {
            GL11.glLineWidth(defaultWidth);
            return;
        }
        int argb = resolveColor();
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        MinecraftBridge.get().setGlStateColor(r, g, b, opacity.getFloat());
        GL11.glLineWidth(lineWidth.getFloat());
    }

    private int resolveColor() {
        if (colorMode.is("Branco")) return 0xFFFFFFFF;
        if (colorMode.is("Ciano")) return 0xFF38BDF8;
        if (colorMode.is("Preto")) return 0xFF000000;
        if (colorMode.is("Chroma")) return Animation.chromaColor(1.0f, 0.75f, 1.0f, 0L);
        return Render2D.getAccent();
    }
}
