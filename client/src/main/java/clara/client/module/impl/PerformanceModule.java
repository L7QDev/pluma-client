package clara.client.module.impl;

import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;

/**
 * Core 1.8.9 zero-visual-loss rendering & network optimizations:
 * Async Entity Occlusion Culling, Behind-Camera Particle Culling, Netty TCP_NODELAY, Custom Main Menu.
 * Strictly preserves all vanilla 1.8.9 gameplay, physics, and combat mechanics untouched.
 */
public final class PerformanceModule extends Module {
    private final BooleanSetting entityCulling = addSetting(
            new BooleanSetting("entity_culling", "Entity Occlusion Culling ass\u00edncrono", true));
    private final BooleanSetting particleCulling = addSetting(
            new BooleanSetting("particle_culling", "Culling de part\u00edculas fora da c\u00e2mera", true));
    private final BooleanSetting tcpNoDelay = addSetting(
            new BooleanSetting("tcp_no_delay", "Netty TCP_NODELAY (menor lat\u00eancia)", true));
    private final BooleanSetting customMainMenu = addSetting(
            new BooleanSetting("custom_main_menu", "Menu Principal Pluma Client", true));

    public PerformanceModule() {
        super("performance_core", "Pluma Engine Boost", "Entity & Particle Culling ass\u00edncrono sem perda visual e TCP_NODELAY.", Category.PERFORMANCE, true);
    }

    public boolean isEntityCullingActive() {
        return isEnabled() && entityCulling.isEnabled();
    }

    public boolean isParticleCullingActive() {
        return isEnabled() && particleCulling.isEnabled();
    }

    public boolean isHitDelayFixActive() {
        return false;
    }

    public boolean isTcpNoDelayActive() {
        return isEnabled() && tcpNoDelay.isEnabled();
    }

    public boolean isCustomMainMenuActive() {
        return isEnabled() && customMainMenu.isEnabled();
    }
}
