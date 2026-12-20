package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * Lunar-style PotionEffects HUD displaying active status effects, roman levels, and countdown timers.
 * Polls active effects on client tick (20 Hz) into pre-allocated buffers for zero per-frame reflection/allocation.
 */
public final class PotionEffectsModule extends HudModule {
    private static final List<MinecraftBridge.PotionInfo> PREVIEW_LIST = new ArrayList<MinecraftBridge.PotionInfo>(2);
    private static final String[] PREVIEW_LABELS = {"Velocidade II", "For\u00e7a"};

    static {
        PREVIEW_LIST.add(new MinecraftBridge.PotionInfo(1, "Velocidade", 1, 2400, "2:00", 0xFF7CAFC6));
        PREVIEW_LIST.add(new MinecraftBridge.PotionInfo(5, "For\u00e7a", 0, 1800, "1:30", 0xFF932423));
    }

    private final BooleanSetting blinkLow = addSetting(
            new BooleanSetting("blink_low", "Piscar abaixo de 10s", true));
    private final BooleanSetting colorDots = addSetting(
            new BooleanSetting("color_dots", "Indicador colorido da po\u00e7\u00e3o", true));

    private final List<MinecraftBridge.PotionInfo> livePotions = new ArrayList<MinecraftBridge.PotionInfo>(8);
    private final List<String> liveLabels = new ArrayList<String>(8);

    public PotionEffectsModule() {
        super("potion_effects", "PotionEffects", "Mostra efeitos de po\u00e7\u00e3o ativos, n\u00edvel e tempo restante.", false, 8.0f, 108.0f);
    }

    @Override
    public void onTick() {
        MinecraftBridge.get().fillActivePotions(livePotions);
        liveLabels.clear();
        for (int i = 0; i < livePotions.size(); i++) {
            MinecraftBridge.PotionInfo pi = livePotions.get(i);
            liveLabels.add(pi.amplifier > 0 ? (pi.name + " " + toRoman(pi.amplifier + 1)) : pi.name);
        }
    }

    @Override
    protected void renderHud(boolean previewMode) {
        List<MinecraftBridge.PotionInfo> list = livePotions;
        boolean usingPreview = false;
        if (list.isEmpty()) {
            if (!previewMode) {
                setDimensions(98.0f, 36.0f);
                return;
            }
            list = PREVIEW_LIST;
            usingPreview = true;
        }

        float rowH = 14.0f;
        float padX = 7.0f;
        float padY = 5.0f;
        float maxW = 94.0f;
        boolean dots = colorDots.isEnabled();
        int count = list.size();
        for (int i = 0; i < count; i++) {
            MinecraftBridge.PotionInfo pi = list.get(i);
            String label = usingPreview ? PREVIEW_LABELS[i] : liveLabels.get(i);
            float lineW = padX * 2.0f + (dots ? 9.0f : 0.0f)
                    + Render2D.textWidth(label) + 12.0f + Render2D.textWidth(pi.durationText);
            if (lineW > maxW) {
                maxW = lineW;
            }
        }

        float h = padY * 2.0f + count * rowH;
        setDimensions(maxW, h);

        if (showBackground.isEnabled()) {
            int bg = 0xAD081112;
            if (showBorder.isEnabled()) {
                int border = Animation.lerpColor(0x48EDFFF8, Animation.withAlpha(Render2D.getAccent(), 105), 0.35f);
                Render2D.drawRoundedRectBorder(0.0f, 0.0f, maxW, h, 4.0f, 0.75f, bg, border);
            } else {
                Render2D.drawRoundedRect(0.0f, 0.0f, maxW, h, 4.0f, bg);
            }
        }

        boolean blinkPhase = ((System.currentTimeMillis() / 350L) & 1L) == 0L;
        int textCol = resolveTextColor();
        int accent = Render2D.getAccent();
        for (int i = 0; i < count; i++) {
            MinecraftBridge.PotionInfo pi = list.get(i);
            String label = usingPreview ? PREVIEW_LABELS[i] : liveLabels.get(i);
            float ry = padY + i * rowH;
            float tx = padX;
            if (dots) {
                Render2D.drawRoundedRect(tx, ry + 3.0f, 5.0f, 5.0f, 2.5f, pi.color);
                tx += 9.0f;
            }
            Render2D.drawText(label, tx, ry + 2.0f, textCol);
            int timeCol = (blinkLow.isEnabled() && pi.durationTicks > 0 && pi.durationTicks <= 200 && blinkPhase)
                    ? 0xFFFF5C70
                    : accent;
            int tw = Render2D.textWidth(pi.durationText);
            Render2D.drawText(pi.durationText, maxW - padX - tw, ry + 2.0f, timeCol);
        }
    }

    private static String toRoman(int n) {
        switch (n) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            default: return String.valueOf(n);
        }
    }
}
