package clara.client.module;

import clara.client.module.setting.BooleanSetting;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Animation;
import clara.client.render.Render2D;
import org.lwjgl.opengl.GL11;

/**
 * Draggable, scalable in-game HUD widget using normalized screen-relative anchors (normX, normY in [0,1]).
 * Preserves exact edge/center/proportional placement across F11 fullscreen <-> windowed transitions and GUI Scale changes
 * without destructively overwriting saved positions when the window shrinks.
 */
public abstract class HudModule extends Module {
    public static final float SCREEN_MARGIN = 4.0f;

    private final float defaultX;
    private final float defaultY;

    // Last known absolute position (for legacy JSON migration & initial render before first screen metrics)
    private float x;
    private float y;

    // Resolution-independent normalized coordinates [0.0 .. 1.0] across free travel space
    private float normX = -1.0f;
    private float normY = -1.0f;
    private boolean hasNormalized;

    private float width = 68.0f;
    private float height = 18.0f;

    protected final BooleanSetting showBackground = addSetting(
            new BooleanSetting("background", "Fundo translúcido", true));
    protected final BooleanSetting showBorder = addSetting(
            new BooleanSetting("border", "Borda suave", true));
    protected final BooleanSetting chromaText = addSetting(
            new BooleanSetting("chroma", "Texto Chroma RGB", false));
    protected final NumberSetting scale = addSetting(
            new NumberSetting("scale", "Escala do HUD", 1.0f, 0.30f, 2.00f, 0.05f));

    protected HudModule(String id, String name, String description, boolean defaultEnabled, float defaultX, float defaultY) {
        this(id, name, description, Category.HUD, defaultEnabled, defaultX, defaultY);
    }

    protected HudModule(String id, String name, String description, Category category,
                        boolean defaultEnabled, float defaultX, float defaultY) {
        super(id, name, description, category, defaultEnabled);
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.x = defaultX;
        this.y = defaultY;
    }

    public boolean hasNormalizedPosition() {
        return hasNormalized;
    }

    public float getNormX() {
        return hasNormalized ? normX : 0.0f;
    }

    public float getNormY() {
        return hasNormalized ? normY : 0.0f;
    }

    public void setNormalizedPosition(float nx, float ny) {
        this.normX = Animation.clamp(nx, 0.0f, 1.0f);
        this.normY = Animation.clamp(ny, 0.0f, 1.0f);
        this.hasNormalized = true;
    }

    public void setLegacyAbsolutePosition(float absX, float absY) {
        this.x = absX;
        this.y = absY;
        this.hasNormalized = false;
    }

    /**
     * Resolves non-destructive render X coordinate for the given scaled screen width.
     * Initializes normalized coordinates once from legacy absolute (x, y) if needed.
     */
    public float getRenderX(int screenWidth) {
        float availW = Math.max(0.0f, screenWidth - getScaledWidth() - SCREEN_MARGIN * 2.0f);
        if (!hasNormalized) {
            // Migrate legacy coordinates using standard 640x360 baseline or current screen
            float refW = Math.max(availW, 640.0f - getScaledWidth() - SCREEN_MARGIN * 2.0f);
            this.normX = Animation.clamp((this.x - SCREEN_MARGIN) / Math.max(1.0f, refW), 0.0f, 1.0f);
        }
        float rx = SCREEN_MARGIN + this.normX * availW;
        this.x = rx;
        return rx;
    }

    public float getRenderY(int screenHeight) {
        float availH = Math.max(0.0f, screenHeight - getScaledHeight() - SCREEN_MARGIN * 2.0f);
        if (!hasNormalized) {
            float refH = Math.max(availH, 360.0f - getScaledHeight() - SCREEN_MARGIN * 2.0f);
            this.normY = Animation.clamp((this.y - SCREEN_MARGIN) / Math.max(1.0f, refH), 0.0f, 1.0f);
            this.hasNormalized = true;
        }
        float ry = SCREEN_MARGIN + this.normY * availH;
        this.y = ry;
        return ry;
    }

    /**
     * Updates normalized position when the user explicitly drags the HUD in HudEditorScreen.
     */
    public void setPositionForScreen(float absX, float absY, int screenWidth, int screenHeight) {
        float availW = Math.max(1.0f, screenWidth - getScaledWidth() - SCREEN_MARGIN * 2.0f);
        float availH = Math.max(1.0f, screenHeight - getScaledHeight() - SCREEN_MARGIN * 2.0f);
        this.normX = Animation.clamp((absX - SCREEN_MARGIN) / availW, 0.0f, 1.0f);
        this.normY = Animation.clamp((absY - SCREEN_MARGIN) / availH, 0.0f, 1.0f);
        this.hasNormalized = true;
        this.x = SCREEN_MARGIN + this.normX * availW;
        this.y = SCREEN_MARGIN + this.normY * availH;
    }

    public float getX() {
        return x;
    }

    public float getY() {
        return y;
    }

    public void resetLayout(int screenWidth, int screenHeight) {
        this.scale.setFloat(1.0f);
        if ("bossbar".equals(getId())) {
            setNormalizedPosition(0.5f, 0.015f);
            return;
        }
        if ("scoreboard".equals(getId())) {
            setNormalizedPosition(1.0f, 0.45f);
            return;
        }
        float tx = "keystrokes".equals(getId())
                ? Math.max(SCREEN_MARGIN, screenWidth - getRawWidth() - 8.0f)
                : defaultX;
        float ty = "keystrokes".equals(getId()) ? 8.0f : defaultY;
        setPositionForScreen(tx, ty, screenWidth, screenHeight);
    }

    public float getScale() {
        return scale.getFloat();
    }

    public void setScale(float next) {
        scale.setFloat(next);
    }

    public float getRawWidth() {
        return width;
    }

    public float getRawHeight() {
        return height;
    }

    public float getScaledWidth() {
        return width * getScale();
    }

    public float getScaledHeight() {
        return height * getScale();
    }

    protected final void setDimensions(float width, float height) {
        this.width = width;
        this.height = height;
    }

    protected boolean isNativeLiveRendered() {
        return false;
    }

    /**
     * Renders the HUD at its non-destructive resolution-adapted coordinates.
     */
    public final void renderForScreen(int screenWidth, int screenHeight, boolean previewMode) {
        if (!previewMode && isNativeLiveRendered()) {
            return;
        }
        float rx = getRenderX(screenWidth);
        float ry = getRenderY(screenHeight);
        float s = getScale();
        GL11.glPushMatrix();
        GL11.glTranslatef(rx, ry, 0.0f);
        GL11.glScalef(s, s, 1.0f);
        renderHud(previewMode);
        GL11.glPopMatrix();
    }

    protected final void renderPill(String text) {
        int textW = Render2D.textWidth(text);
        float w = Math.max(54.0f, textW + 16.0f);
        float h = 18.0f;
        setDimensions(w, h);

        if (showBackground.isEnabled()) {
            int bg = 0xAD081112;
            if (showBorder.isEnabled()) {
                int border = Animation.lerpColor(0x48EDFFF8, Animation.withAlpha(Render2D.getAccent(), 105), 0.35f);
                Render2D.drawRoundedRectBorder(0.0f, 0.0f, w, h, 4.0f, 0.75f, bg, border);
            } else {
                Render2D.drawRoundedRect(0.0f, 0.0f, w, h, 4.0f, bg);
            }
        }
        int color = resolveTextColor();
        Render2D.drawCenteredText(text, w * 0.5f, 5.0f, color);
    }

    protected final int resolveTextColor() {
        if (chromaText.isEnabled()) {
            return 0xFF000000 | (Animation.chromaColor(1.0f, 0.65f, 0.98f, 0L) & 0x00FFFFFF);
        }
        return Render2D.TEXT_PRIMARY;
    }

    protected abstract void renderHud(boolean previewMode);
}
