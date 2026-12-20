package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.ModeSetting;
import clara.client.module.setting.NumberSetting;

/**
 * Client-side visual world time override (Day, Sunset, Night, Midnight, or Custom ticks).
 */
public final class TimeChangerModule extends Module {
    private final ModeSetting preset = addSetting(
            new ModeSetting("preset", "Horário", "Dia", "Dia", "Meio-Dia", "P\u00f4r do Sol", "Noite", "Meia-Noite", "Manual"));
    private final NumberSetting customTicks = addSetting(
            new NumberSetting("custom_ticks", "Ticks (modo Manual)", 6000.0f, 0.0f, 24000.0f, 500.0f));

    public TimeChangerModule() {
        super("time_changer", "TimeChanger", "Força o horário visual do céu sem alterar o servidor.", Category.VISUAL, false);
    }

    public long modifyWorldTime(long originalTime) {
        if (!isEnabled()) {
            return originalTime;
        }
        if (preset.is("Dia")) return 1000L;
        if (preset.is("Meio-Dia")) return 6000L;
        if (preset.is("P\u00f4r do Sol")) return 12500L;
        if (preset.is("Noite")) return 15000L;
        if (preset.is("Meia-Noite")) return 18000L;
        return Math.round(customTicks.getFloat());
    }
}
