package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.KeybindSetting;
import clara.client.render.Animation;
import org.lwjgl.input.Keyboard;

/**
 * 360-degree Freelook / Perspective camera without mutating player server rotation packets.
 */
public final class FreelookModule extends Module {
    private final KeybindSetting holdKey = addSetting(
            new KeybindSetting("freelook_key", "Tecla do Perspective Mod", Keyboard.KEY_LMENU));
    private final BooleanSetting invertPitch = addSetting(
            new BooleanSetting("invert_pitch", "Inverter eixo vertical", false));

    private boolean active;
    private int savedPerspective;
    private float cameraYaw;
    private float cameraPitch;

    private float savedYaw;
    private float savedPitch;
    private float savedPrevYaw;
    private float savedPrevPitch;
    private boolean anglesSwapped;

    public FreelookModule() {
        super("freelook", "Perspective Mod", "Orbita a câmera em 360° mantendo a direção real do personagem intacta.", Category.VISUAL, true);
    }

    @Override
    public void onFrame(float partialTicks) {
        MinecraftBridge b = MinecraftBridge.get();
        boolean keyHeld = isEnabled()
                && holdKey.isDown()
                && b.hasPlayer()
                && b.inGameHasFocus();

        if (keyHeld && !active) {
            active = true;
            savedPerspective = b.getThirdPersonView();
            float[] angles = b.getPlayerAngles();
            cameraYaw = angles[0];
            cameraPitch = angles[1];
            b.setThirdPersonView(1);
        } else if (!keyHeld && active) {
            stopFreelook();
        }
    }

    @Override
    protected void onDisable() {
        if (active) {
            stopFreelook();
        }
    }

    private void stopFreelook() {
        active = false;
        MinecraftBridge.get().setThirdPersonView(savedPerspective);
    }

    public boolean isFreelookActive() {
        return active;
    }

    public boolean isFreelookingOn(Object entity) {
        return active && entity != null && entity == MinecraftBridge.get().getPlayer();
    }

    public void consumeDelta(float deltaYaw, float deltaPitch) {
        cameraYaw += deltaYaw * 0.15f;
        float pitchStep = deltaPitch * 0.15f;
        cameraPitch += invertPitch.isEnabled() ? pitchStep : -pitchStep;
        cameraPitch = Animation.clamp(cameraPitch, -90.0f, 90.0f);
    }

    public void onOrientCameraPre() {
        if (!active) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.hasPlayer()) {
            return;
        }
        float[] real = b.getPlayerAngles();
        savedYaw = real[0];
        savedPitch = real[1];
        savedPrevYaw = real[2];
        savedPrevPitch = real[3];
        b.setPlayerAnglesRaw(cameraYaw, cameraPitch, cameraYaw, cameraPitch);
        anglesSwapped = true;
    }

    public void onOrientCameraPost() {
        if (anglesSwapped) {
            MinecraftBridge.get().setPlayerAnglesRaw(savedYaw, savedPitch, savedPrevYaw, savedPrevPitch);
            anglesSwapped = false;
        }
    }
}
