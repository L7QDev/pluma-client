package clara.client.perf;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.module.impl.FreelookModule;
import clara.client.module.impl.PerformanceModule;

/**
 * Zero-visual-loss behind-camera particle frustum culling for EffectRenderer.renderParticles (bec.a).
 * Skips vertex emission for particles strictly behind the first-person camera plane beyond 3 blocks.
 */
public final class ParticleCulling {
    private static boolean frameActive;
    private static double camX;
    private static double camY;
    private static double camZ;
    private static double lookX;
    private static double lookY;
    private static double lookZ;

    private ParticleCulling() {
    }

    public static void onBeginRenderParticles(Object viewEntity, float partialTicks) {
        frameActive = false;
        PerformanceModule pm = ClaraClient.get().getPerformanceModule();
        if (pm != null && !pm.isParticleCullingActive()) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (b.getThirdPersonView() != 0) {
            return;
        }
        FreelookModule fl = ClaraClient.get().getFreelookModule();
        if (fl != null && fl.isFreelookActive()) {
            return;
        }
        if (viewEntity == null) {
            return;
        }
        camX = b.getEntityPosX(viewEntity);
        camY = b.getEntityPosY(viewEntity) + b.getPlayerEyeHeight();
        camZ = b.getEntityPosZ(viewEntity);

        float yaw = b.getPlayerYaw();
        float pitch = b.getPlayerPitch();
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        lookX = -Math.sin(yawRad) * cosPitch;
        lookY = -Math.sin(pitchRad);
        lookZ = Math.cos(yawRad) * cosPitch;
        frameActive = true;
    }

    public static void dispatchParticleRender(Object fx, Object worldRenderer, Object entity,
                                              float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
        MinecraftBridge b = MinecraftBridge.get();
        if (frameActive && fx != null) {
            double dx = b.getEntityPosX(fx) - camX;
            double dy = b.getEntityPosY(fx) - camY;
            double dz = b.getEntityPosZ(fx) - camZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > 9.0) {
                double dot = dx * lookX + dy * lookY + dz * lookZ;
                if (dot < -1.5) {
                    return;
                }
            }
        }
        b.invokeParticleRender(fx, worldRenderer, entity, partialTicks, rx, rxz, rz, ryz, rxy);
    }
}
