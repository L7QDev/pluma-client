package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.ModeSetting;

/**
 * Client-side weather override (Clear skies, Rain, or Storm).
 */
public final class WeatherChangerModule extends Module {
    private final ModeSetting weather = addSetting(
            new ModeSetting("weather", "Clima visual", "Limpo", "Limpo", "Chuva", "Tempestade"));

    public WeatherChangerModule() {
        super("weather_changer", "WeatherChanger", "Remove chuva e tempestades ou força o clima desejado.", Category.VISUAL, false);
    }

    public float modifyRainStrength(float original) {
        if (!isEnabled()) {
            return original;
        }
        return weather.is("Limpo") ? 0.0f : 1.0f;
    }

    public float modifyThunderStrength(float original) {
        if (!isEnabled()) {
            return original;
        }
        return weather.is("Tempestade") ? 1.0f : 0.0f;
    }
}
