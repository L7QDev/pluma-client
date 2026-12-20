package clara.client.module.impl;

import clara.client.module.HudModule;
import clara.client.module.setting.BooleanSetting;

public final class CpsModule extends HudModule {
    private final BooleanSetting showRightClick = addSetting(
            new BooleanSetting("right_cps", "Mostrar RMB CPS", true));

    private int lastLmb = -1;
    private int lastRmb = -1;
    private boolean lastShowRight;
    private String cachedText = "0 | 0 CPS";

    public CpsModule() {
        super("cps", "CPS", "Contador de cliques por segundo com janela deslizante de 1000 ms.", true, 8.0f, 30.0f);
    }

    @Override
    protected void renderHud(boolean previewMode) {
        int lmb = ClickTracker.getLeftCps();
        int rmb = ClickTracker.getRightCps();
        boolean showR = showRightClick.isEnabled();
        if (lmb != lastLmb || rmb != lastRmb || showR != lastShowRight) {
            lastLmb = lmb;
            lastRmb = rmb;
            lastShowRight = showR;
            cachedText = showR ? (lmb + " | " + rmb + " CPS") : (lmb + " CPS");
        }
        renderPill(cachedText);
    }
}
