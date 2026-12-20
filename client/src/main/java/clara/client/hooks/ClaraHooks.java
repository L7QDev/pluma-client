package clara.client.hooks;

import clara.client.ClaraClient;
import clara.client.bridge.MinecraftBridge;
import clara.client.cosmetics.CosmeticsManager;
import clara.client.module.impl.BlockOutlineModule;
import clara.client.module.impl.BossbarModule;
import clara.client.module.impl.ChatModule;
import clara.client.module.impl.ColorSaturationModule;
import clara.client.module.impl.ComboCounterModule;
import clara.client.module.impl.CrosshairModule;
import clara.client.module.impl.FogControlModule;
import clara.client.module.impl.FovModifierModule;
import clara.client.module.impl.FreelookModule;
import clara.client.module.impl.HitColorModule;
import clara.client.module.impl.HurtCamModule;
import clara.client.module.impl.LowFireModule;
import clara.client.module.impl.OldVisualsModule;
import clara.client.module.impl.PerformanceModule;
import clara.client.module.impl.ReachDisplayModule;
import clara.client.module.impl.ScoreboardModule;
import clara.client.module.impl.TabListModule;
import clara.client.module.impl.TimeChangerModule;
import clara.client.module.impl.WeatherChangerModule;
import clara.client.module.impl.ZoomModule;
import clara.client.perf.EntityCullingEngine;
import clara.client.perf.ParticleCulling;
import clara.client.resources.ResourcePackFix;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * Static bytecode hook targets invoked directly by ClaraClassTransformer.
 */
public final class ClaraHooks {
    private ClaraHooks() {
    }

    public static void onPostInit() {
        try {
            ClaraClient.get().bootstrap();
        } catch (Throwable t) {
            System.err.println("[ClaraHooks] Bootstrap failure: " + t);
            t.printStackTrace();
        }
    }

    public static void onFrameStart(float partialTicks) {
        try {
            ClaraClient.get().onFrameStart(partialTicks);
        } catch (Throwable ignored) {
        }
    }

    public static void onClientTick() {
        try {
            ClaraClient.get().onClientTick();
        } catch (Throwable ignored) {
        }
    }

    public static void onPreRender2D(float partialTicks) {
        try {
            ColorSaturationModule sat = ClaraClient.get().getColorSaturationModule();
            if (sat != null) {
                sat.applyWorldPass();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onRender2D(float partialTicks) {
        try {
            ClaraClient.get().onRenderOverlay(partialTicks);
        } catch (Throwable ignored) {
        }
    }

    public static Object modifyPlayerSkin(Object originalLoc, Object playerObj) {
        try {
            CosmeticsManager cm = ClaraClient.get().getCosmeticsManager();
            if (cm != null) {
                return cm.resolvePlayerSkin(playerObj, originalLoc);
            }
        } catch (Throwable ignored) {
        }
        return originalLoc;
    }

    public static Object modifyPlayerCape(Object originalCape, Object playerObj) {
        try {
            CosmeticsManager cm = ClaraClient.get().getCosmeticsManager();
            if (cm != null) {
                return cm.resolvePlayerCape(playerObj, originalCape);
            }
        } catch (Throwable ignored) {
        }
        return originalCape;
    }

    public static String modifyPlayerSkinType(String originalType, Object playerObj) {
        try {
            CosmeticsManager cm = ClaraClient.get().getCosmeticsManager();
            if (cm != null) {
                return cm.resolvePlayerSkinType(playerObj, originalType);
            }
        } catch (Throwable ignored) {
        }
        return originalType;
    }

    public static boolean modifyHasPlayerInfo(boolean original, Object playerObj) {
        try {
            CosmeticsManager cm = ClaraClient.get().getCosmeticsManager();
            if (cm != null) {
                return cm.resolveHasPlayerInfo(playerObj, original);
            }
        } catch (Throwable ignored) {
        }
        return original;
    }

    public static boolean modifyShowCrosshair(boolean original) {
        try {
            CrosshairModule ch = ClaraClient.get().getCrosshairModule();
            if (ch != null && ch.shouldHideVanillaCrosshair()) {
                return false;
            }
        } catch (Throwable ignored) {
        }
        return original;
    }

    public static void onLeftClick() {
        // Strictly preserves vanilla 1.8.9 leftClickCounter combat timing (EULA / Fair-Play compliance).
    }

    public static void onAttackEntity(Object attacker, Object target) {
        try {
            ReachDisplayModule reach = ClaraClient.get().getReachDisplayModule();
            if (reach != null) {
                reach.onAttack(attacker, target);
            }
            ComboCounterModule combo = ClaraClient.get().getComboCounterModule();
            if (combo != null) {
                combo.onAttack(attacker, target);
            }
        } catch (Throwable ignored) {
        }
    }

    public static Object filterGuiScreen(Object screen) {
        try {
            return ClaraClient.get().filterGuiScreen(screen);
        } catch (Throwable t) {
            return screen;
        }
    }

    public static float modifyFov(float baseFov, boolean useSetting) {
        float fov = baseFov;
        try {
            FovModifierModule fm = ClaraClient.get().getFovModifierModule();
            if (fm != null) {
                fov = fm.applyFov(fov, useSetting);
            }
            ZoomModule zoom = ClaraClient.get().getZoomModule();
            if (zoom != null) {
                fov = zoom.applyFov(fov);
            }
        } catch (Throwable ignored) {
        }
        return fov;
    }

    public static void hurtCamRotate(float angle, float x, float y, float z) {
        float mult = 1.0f;
        try {
            HurtCamModule hc = ClaraClient.get().getHurtCamModule();
            if (hc != null) {
                mult = hc.getShakeMultiplier();
            }
        } catch (Throwable ignored) {
        }
        if (mult > 0.001f) {
            GL11.glRotatef(angle * mult, x, y, z);
        }
    }

    public static void onPostSetupFog(int startCoords) {
        try {
            FogControlModule fog = ClaraClient.get().getFogControlModule();
            if (fog != null) {
                fog.onPostSetupFog(startCoords);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void lowFireTranslate(float x, float y, float z) {
        float offset = 0.0f;
        try {
            LowFireModule lf = ClaraClient.get().getLowFireModule();
            if (lf != null) {
                offset = lf.getYOffset();
            }
        } catch (Throwable ignored) {
        }
        GL11.glTranslatef(x, y + offset, z);
    }

    public static float resolveOldAnimSwing(float originalSwing, float liveSwing) {
        try {
            OldVisualsModule ov = ClaraClient.get().getOldVisualsModule();
            if (ov != null) {
                return ov.resolveSwingProgress(originalSwing, liveSwing);
            }
        } catch (Throwable ignored) {
        }
        return originalSwing;
    }

    public static void applyBlockOutline(float defaultWidth) {
        try {
            BlockOutlineModule bo = ClaraClient.get().getBlockOutlineModule();
            if (bo != null) {
                bo.applyOutline(defaultWidth);
                return;
            }
        } catch (Throwable ignored) {
        }
        GL11.glLineWidth(defaultWidth);
    }

    public static void applyHitColorTexEnv(int target, int pname, FloatBuffer params) {
        try {
            if (pname == GL11.GL_TEXTURE_ENV_COLOR) {
                HitColorModule hc = ClaraClient.get().getHitColorModule();
                if (hc != null) {
                    hc.applyToTexEnvBuffer(params);
                }
            }
        } catch (Throwable ignored) {
        }
        GL11.glTexEnv(target, pname, params);
    }

    public static long modifyWorldTime(long originalTime) {
        try {
            TimeChangerModule tc = ClaraClient.get().getTimeChangerModule();
            if (tc != null) {
                return tc.modifyWorldTime(originalTime);
            }
        } catch (Throwable ignored) {
        }
        return originalTime;
    }

    public static float modifyRainStrength(float original) {
        try {
            WeatherChangerModule wc = ClaraClient.get().getWeatherChangerModule();
            if (wc != null) {
                return wc.modifyRainStrength(original);
            }
        } catch (Throwable ignored) {
        }
        return original;
    }

    public static float modifyThunderStrength(float original) {
        try {
            WeatherChangerModule wc = ClaraClient.get().getWeatherChangerModule();
            if (wc != null) {
                return wc.modifyThunderStrength(original);
            }
        } catch (Throwable ignored) {
        }
        return original;
    }

    public static void onOrientCameraPre() {
        try {
            FreelookModule fl = ClaraClient.get().getFreelookModule();
            if (fl != null) {
                fl.onOrientCameraPre();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onOrientCameraPost() {
        try {
            FreelookModule fl = ClaraClient.get().getFreelookModule();
            if (fl != null) {
                fl.onOrientCameraPost();
            }
        } catch (Throwable ignored) {
        }
    }

    public static float resolveCameraEyeHeight(Object entity) {
        try {
            OldVisualsModule ov = ClaraClient.get().getOldVisualsModule();
            if (ov != null) {
                return ov.resolveCameraEyeHeight(entity);
            }
        } catch (Throwable ignored) {
        }
        return MinecraftBridge.get().getEntityEyeHeight(entity);
    }

    public static boolean modifyTabShowHeads(boolean original) {
        try {
            TabListModule tl = ClaraClient.get().getTabListModule();
            if (tl != null) {
                return tl.modifyShowHeads(original);
            }
        } catch (Throwable ignored) {
        }
        return original;
    }

    public static int getTabPingColumnWidth(int vanillaWidth) {
        try {
            TabListModule tl = ClaraClient.get().getTabListModule();
            if (tl != null) {
                return tl.getPingColumnWidth(vanillaWidth);
            }
        } catch (Throwable ignored) {
        }
        return vanillaWidth;
    }

    public static Object modifyTabPlayerSkin(Object playerInfo, Object originalLoc) {
        try {
            CosmeticsManager cm = ClaraClient.get().getCosmeticsManager();
            if (cm != null) {
                return cm.resolveTabPlayerSkin(playerInfo, originalLoc);
            }
        } catch (Throwable ignored) {
        }
        return originalLoc;
    }

    public static void renderTabPing(Object tabOverlay, int colWidth, int rowX, int rowY, Object playerInfo) {
        try {
            TabListModule tl = ClaraClient.get().getTabListModule();
            if (tl != null) {
                tl.renderPing(tabOverlay, colWidth, rowX, rowY, playerInfo);
                return;
            }
            MinecraftBridge.get().invokeVanillaTabDrawPing(tabOverlay, colWidth, rowX, rowY, playerInfo);
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeChatBegin(Object guiNewChat) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                cm.onNativeBegin(guiNewChat);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeChatTranslate(float x, float y, float z) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                cm.onNativeTranslate(x, y, z);
                return;
            }
            MinecraftBridge.get().glTranslatefVanilla(x, y, z);
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeChatRect(int left, int top, int right, int bottom, int color) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                cm.onNativeRect(left, top, right, bottom, color);
                return;
            }
            MinecraftBridge.get().drawVanillaRect(left, top, right, bottom, color);
        } catch (Throwable ignored) {
        }
    }

    public static int onNativeChatText(Object font, String text, float x, float y, int color) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                return cm.onNativeText(font, text, x, y, color);
            }
            return MinecraftBridge.get().drawVanillaStringShadow(font, text, x, y, color);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void onNativeChatEnd() {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                cm.onNativeEnd();
            }
        } catch (Throwable ignored) {
        }
    }

    public static int adjustChatMouseY(int rawMouseY) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                return cm.adjustChatMouseY(rawMouseY);
            }
        } catch (Throwable ignored) {
        }
        return rawMouseY;
    }

    public static int getChatMaxHistory(int vanillaMax) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                return cm.getMaxHistory(vanillaMax);
            }
        } catch (Throwable ignored) {
        }
        return vanillaMax;
    }

    public static void onChatLineAdded(Object guiNewChat, Object chatComponent, int updateCounter) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                cm.onChatLineAdded(guiNewChat, chatComponent, updateCounter);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onChatClearList(List<?> list) {
        if (list == null) {
            return;
        }
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null && cm.shouldKeepHistoryOnClear()) {
                return;
            }
        } catch (Throwable ignored) {
        }
        list.clear();
    }

    public static void onChatMouseClicked(Object guiChat, int mouseX, int mouseY, int mouseButton) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                cm.onChatMouseClicked(guiChat, mouseX, mouseY, mouseButton);
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean dispatchChatKeyTyped(Object textField, char typedChar, int keyCode) {
        try {
            ChatModule cm = ClaraClient.get().getChatModule();
            if (cm != null) {
                return cm.handleChatKeyTyped(textField, typedChar, keyCode);
            }
            return MinecraftBridge.get().invokeTextFieldKeyTyped(textField, typedChar, keyCode);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static float consumeFreelookYaw(Object entity, float deltaYaw, float deltaPitch) {
        try {
            FreelookModule fl = ClaraClient.get().getFreelookModule();
            if (fl != null && fl.isFreelookingOn(entity)) {
                fl.consumeDelta(deltaYaw, deltaPitch);
                return 0.0f;
            }
        } catch (Throwable ignored) {
        }
        return deltaYaw;
    }

    public static float consumeFreelookPitch(Object entity, float deltaPitch) {
        try {
            FreelookModule fl = ClaraClient.get().getFreelookModule();
            if (fl != null && fl.isFreelookingOn(entity)) {
                return 0.0f;
            }
        } catch (Throwable ignored) {
        }
        return deltaPitch;
    }

    public static void onChannelActive(Object ctxObj) {
        try {
            PerformanceModule perf = ClaraClient.get().getPerformanceModule();
            if ((perf == null || perf.isTcpNoDelayActive()) && ctxObj instanceof ChannelHandlerContext) {
                ChannelHandlerContext ctx = (ChannelHandlerContext) ctxObj;
                ctx.channel().config().setOption(ChannelOption.TCP_NODELAY, Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeScoreboardBegin(Object guiIngame, Object scoreObjective, Object scaledRes) {
        try {
            ScoreboardModule sm = ClaraClient.get().getScoreboardModule();
            if (sm != null) {
                sm.onNativeBegin(guiIngame, scoreObjective, scaledRes);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeScoreboardRect(int left, int top, int right, int bottom, int color, int role) {
        try {
            ScoreboardModule sm = ClaraClient.get().getScoreboardModule();
            if (sm != null) {
                sm.onNativeRect(left, top, right, bottom, color, role);
                return;
            }
            MinecraftBridge.get().drawVanillaRect(left, top, right, bottom, color);
        } catch (Throwable ignored) {
        }
    }

    public static int onNativeScoreboardText(Object font, String text, int x, int y, int color, int role) {
        try {
            ScoreboardModule sm = ClaraClient.get().getScoreboardModule();
            if (sm != null) {
                return sm.onNativeText(font, text, x, y, color, role);
            }
            return MinecraftBridge.get().drawVanillaStringPlain(font, text, x, y, color);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void onNativeScoreboardEnd() {
        try {
            ScoreboardModule sm = ClaraClient.get().getScoreboardModule();
            if (sm != null) {
                sm.onNativeEnd();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeBossbarBegin(Object guiIngame) {
        try {
            BossbarModule bm = ClaraClient.get().getBossbarModule();
            if (bm != null) {
                bm.onNativeBegin(guiIngame);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onNativeBossbarBar(Object guiIngame, int x, int y, int u, int v, int w, int h, int callIdx) {
        try {
            BossbarModule bm = ClaraClient.get().getBossbarModule();
            if (bm != null) {
                bm.onNativeBar(guiIngame, x, y, u, v, w, h, callIdx);
                return;
            }
            MinecraftBridge.get().drawVanillaTexturedModalRect(guiIngame, x, y, u, v, w, h);
        } catch (Throwable ignored) {
        }
    }

    public static int onNativeBossbarText(Object font, String text, float x, float y, int color) {
        try {
            BossbarModule bm = ClaraClient.get().getBossbarModule();
            if (bm != null) {
                return bm.onNativeText(font, text, x, y, color);
            }
            return MinecraftBridge.get().drawVanillaStringShadow(font, text, x, y, color);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void onNativeBossbarEnd() {
        try {
            BossbarModule bm = ClaraClient.get().getBossbarModule();
            if (bm != null) {
                bm.onNativeEnd();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean filterEntityRender(boolean originalResult, Object entity) {
        if (!originalResult) {
            return false;
        }
        try {
            return EntityCullingEngine.filterEntityRender(true, entity);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void dispatchEntityDoRender(Object renderer, Object entity, double x, double y, double z,
                                              float entityYaw, float partialTicks) {
        try {
            if (EntityCullingEngine.isBodyOccludedNametagOnly(entity)) {
                MinecraftBridge.get().invokeEntityRenderName(renderer, entity, x, y, z);
                return;
            }
            MinecraftBridge.get().invokeEntityDoRender(renderer, entity, x, y, z, entityYaw, partialTicks);
        } catch (Throwable ignored) {
        }
    }

    public static void dispatchEntityPostRender(Object renderer, Object entity, double x, double y, double z,
                                                float entityYaw, float partialTicks) {
        try {
            if (EntityCullingEngine.isBodyOccludedNametagOnly(entity)) {
                return;
            }
            MinecraftBridge.get().invokeEntityPostRender(renderer, entity, x, y, z, entityYaw, partialTicks);
        } catch (Throwable ignored) {
        }
    }

    public static void onContainerMouseClicked(Object guiContainer, int mouseX, int mouseY, int mouseButton) {
        try {
            if (mouseButton >= 2) {
                MinecraftBridge.get().handleContainerMouseBind(guiContainer, mouseX, mouseY, mouseButton);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onBeginRenderParticles(Object viewEntity, float partialTicks) {
        try {
            ParticleCulling.onBeginRenderParticles(viewEntity, partialTicks);
        } catch (Throwable ignored) {
        }
    }

    public static void dispatchParticleRender(Object fx, Object worldRenderer, Object entity,
                                              float partialTicks, float rx, float rxz, float rz, float ryz, float rxy) {
        try {
            ParticleCulling.dispatchParticleRender(fx, worldRenderer, entity, partialTicks, rx, rxz, rz, ryz, rxy);
        } catch (Throwable ignored) {
        }
    }

    public static List<File> expandResourcePackFiles(List<File> original, Object repoObj) {
        try {
            File dir = MinecraftBridge.get().getResourcePackDir(repoObj);
            return ResourcePackFix.expandResourcePackFiles(original, dir);
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static void onShutdown() {
        try {
            ClaraClient.get().onShutdown();
        } catch (Throwable ignored) {
        }
    }
}
