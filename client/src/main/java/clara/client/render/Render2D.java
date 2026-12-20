package clara.client.render;

import clara.client.bridge.MinecraftBridge;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Hardware-accelerated 2D vector renderer using GLSL 120 signed-distance-field (SDF) shaders
 * for anti-aliased rounded rectangles, borders, and drop shadows.
 *
 * Uses a re-entrant Java-side GL state shadow cache (beginUiBatch / endUiBatch) to eliminate
 * per-element glIsEnabled / glGetInteger driver pipeline stalls and redundant glUseProgram switches,
 * while strictly restoring exact GL11 state at batch exit so 1.8.9 GlStateManager stays 100% synced.
 */
public final class Render2D {
    public static final int DEFAULT_ACCENT = 0xFF22FF7A;
    public static final int ESMERALDA = 0xFF065F46;
    public static final int EMERALD_ACTIVE = 0xA607754B;
    public static final int EMERALD_BORDER = 0xE651FFA8;
    public static final int MENTA = 0xFF8FFFB7;
    public static final int SALVIA = 0xFFA7CDB2;
    public static final int VERDE_CINZA = 0xFF2E3F36;
    public static final int CARVAO = 0xFF0F1412;
    public static final int ACCENT_CYAN = MENTA;
    public static final int ACCENT = DEFAULT_ACCENT;
    public static final int BG_DARK = 0xEB0B100E;
    public static final int PANEL_DARK = 0xF20F1412;
    public static final int CARD_DARK = 0xF0141B18;
    public static final int CARD_HOVER = 0xF41D2823;
    public static final int BORDER_SUBTLE = 0x552E3F36;
    public static final int TEXT_PRIMARY = 0xFFFFFFFF;
    public static final int TEXT_MUTED = 0xFFA7CDB2;

    private static int activeAccent = DEFAULT_ACCENT;

    private static final String VERTEX_SHADER =
            "#version 120\n"
            + "void main() {\n"
            + "    gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String ROUNDED_FRAGMENT_SHADER =
            "#version 120\n"
            + "uniform vec2 u_size;\n"
            + "uniform float u_radius;\n"
            + "uniform float u_softness;\n"
            + "uniform float u_inset;\n"
            + "uniform float u_borderThickness;\n"
            + "uniform vec4 u_fillColor;\n"
            + "uniform vec4 u_borderColor;\n"
            + "float roundedSdf(vec2 p, vec2 b, float r) {\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 halfSize = u_size * 0.5;\n"
            + "    vec2 pos = gl_TexCoord[0].xy * u_size - halfSize;\n"
            + "    if (u_inset > 0.0) {\n"
            + "        vec2 innerHalf = max(vec2(1.0), halfSize - vec2(u_inset));\n"
            + "        float dist = roundedSdf(pos, innerHalf, min(u_radius, min(innerHalf.x, innerHalf.y)));\n"
            + "        float t = 1.0 - smoothstep(-u_softness * 0.25, u_softness, dist);\n"
            + "        float alpha = t * t;\n"
            + "        gl_FragColor = vec4(u_fillColor.rgb, u_fillColor.a * alpha);\n"
            + "        return;\n"
            + "    }\n"
            + "    float dist = roundedSdf(pos, halfSize, u_radius);\n"
            + "    float outerAlpha = 1.0 - smoothstep(-u_softness, u_softness, dist);\n"
            + "    if (u_borderThickness > 0.0) {\n"
            + "        float innerAlpha = 1.0 - smoothstep(-u_softness, u_softness, dist + u_borderThickness);\n"
            + "        vec4 mixed = mix(u_borderColor, u_fillColor, innerAlpha);\n"
            + "        gl_FragColor = vec4(mixed.rgb, mixed.a * outerAlpha);\n"
            + "    } else {\n"
            + "        gl_FragColor = vec4(u_fillColor.rgb, u_fillColor.a * outerAlpha);\n"
            + "    }\n"
            + "}\n";

    private static boolean shaderChecked;
    private static int programId;
    private static int uSize;
    private static int uRadius;
    private static int uSoftness;
    private static int uInset;
    private static int uBorderThickness;
    private static int uFillColor;
    private static int uBorderColor;

    // Zero-allocation primitive scissor stack (max nesting depth 16)
    private static final int MAX_SCISSOR_DEPTH = 16;
    private static final int[] SCISSOR_X = new int[MAX_SCISSOR_DEPTH];
    private static final int[] SCISSOR_Y = new int[MAX_SCISSOR_DEPTH];
    private static final int[] SCISSOR_W = new int[MAX_SCISSOR_DEPTH];
    private static final int[] SCISSOR_H = new int[MAX_SCISSOR_DEPTH];
    private static int scissorDepth;

    // Re-entrant GL state batch cache (client render thread only)
    private static int batchDepth;
    private static boolean savedTex;
    private static boolean savedBlend;
    private static boolean savedAlpha;
    private static boolean savedLineSmooth;
    private static int savedShade;
    private static int savedBoundTex;

    private static boolean curTex;
    private static boolean curBlend;
    private static boolean curAlpha;
    private static boolean curLineSmooth;
    private static int curShade;
    private static int curBoundTex;
    private static int curProgram;

    // Precomputed 40-segment unit circle for radial glow
    private static final int GLOW_SEGS = 40;
    private static final float[] GLOW_COS = new float[GLOW_SEGS + 1];
    private static final float[] GLOW_SIN = new float[GLOW_SEGS + 1];

    static {
        for (int i = 0; i <= GLOW_SEGS; i++) {
            double ang = (i / (double) GLOW_SEGS) * Math.PI * 2.0;
            GLOW_COS[i] = (float) Math.cos(ang);
            GLOW_SIN[i] = (float) Math.sin(ang);
        }
    }

    private Render2D() {
    }

    public static int getAccent() {
        return activeAccent;
    }

    public static void setAccent(int argb) {
        activeAccent = 0xFF000000 | (argb & 0x00FFFFFF);
    }

    public static boolean isBatchActive() {
        return batchDepth > 0;
    }

    public static void beginUiBatch() {
        if (batchDepth++ == 0) {
            savedTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            savedBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            savedAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
            savedLineSmooth = GL11.glIsEnabled(GL11.GL_LINE_SMOOTH);
            savedShade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
            savedBoundTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            curTex = savedTex;
            curBlend = savedBlend;
            curAlpha = savedAlpha;
            curLineSmooth = savedLineSmooth;
            curShade = savedShade;
            curBoundTex = savedBoundTex;
            curProgram = 0;

            setBlendState(true);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            setAlphaTestState(false);
        }
    }

    public static void endUiBatch() {
        if (batchDepth <= 0) {
            batchDepth = 0;
            return;
        }
        if (--batchDepth == 0) {
            useProgramState(0);
            if (curShade != savedShade) {
                GL11.glShadeModel(savedShade);
            }
            if (curLineSmooth != savedLineSmooth) {
                restoreFlag(GL11.GL_LINE_SMOOTH, savedLineSmooth);
            }
            if (curBoundTex != savedBoundTex) {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, savedBoundTex);
            }
            if (curAlpha != savedAlpha) {
                restoreFlag(GL11.GL_ALPHA_TEST, savedAlpha);
            }
            if (curBlend != savedBlend) {
                restoreFlag(GL11.GL_BLEND, savedBlend);
            }
            if (curTex != savedTex) {
                restoreFlag(GL11.GL_TEXTURE_2D, savedTex);
            }
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    public static void useProgramState(int prog) {
        if (batchDepth > 0) {
            if (curProgram != prog) {
                GL20.glUseProgram(prog);
                curProgram = prog;
            }
        } else {
            GL20.glUseProgram(prog);
        }
    }

    public static void setTexture2DState(boolean enable) {
        if (batchDepth > 0) {
            if (curTex != enable) {
                restoreFlag(GL11.GL_TEXTURE_2D, enable);
                curTex = enable;
            }
        } else {
            restoreFlag(GL11.GL_TEXTURE_2D, enable);
        }
    }

    public static void setBlendState(boolean enable) {
        if (batchDepth > 0) {
            if (curBlend != enable) {
                restoreFlag(GL11.GL_BLEND, enable);
                curBlend = enable;
            }
        } else {
            restoreFlag(GL11.GL_BLEND, enable);
        }
    }

    public static void setAlphaTestState(boolean enable) {
        if (batchDepth > 0) {
            if (curAlpha != enable) {
                restoreFlag(GL11.GL_ALPHA_TEST, enable);
                curAlpha = enable;
            }
        } else {
            restoreFlag(GL11.GL_ALPHA_TEST, enable);
        }
    }

    public static void setLineSmoothState(boolean enable) {
        if (batchDepth > 0) {
            if (curLineSmooth != enable) {
                restoreFlag(GL11.GL_LINE_SMOOTH, enable);
                curLineSmooth = enable;
            }
        } else {
            restoreFlag(GL11.GL_LINE_SMOOTH, enable);
        }
    }

    public static void setShadeModelState(int mode) {
        if (batchDepth > 0) {
            if (curShade != mode) {
                GL11.glShadeModel(mode);
                curShade = mode;
            }
        } else {
            GL11.glShadeModel(mode);
        }
    }

    public static void bindTexture2DState(int texId) {
        if (batchDepth > 0) {
            if (curBoundTex != texId) {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
                curBoundTex = texId;
            }
        } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
        }
    }

    /**
     * Synchronizes GL state before invoking Minecraft's native FontRenderer or RenderItem inside a UI batch.
     */
    public static void prepareForMinecraftDraw() {
        if (batchDepth > 0) {
            useProgramState(0);
            setTexture2DState(true);
            setBlendState(true);
            setAlphaTestState(true);
            curBoundTex = -1;
        }
    }

    /**
     * Marks cached texture & GL state as externally mutated (e.g. after Panorama shader or RenderItem).
     */
    public static void notifyExternalGlMutated() {
        if (batchDepth > 0) {
            curProgram = 0;
            curBoundTex = -1;
            GL20.glUseProgram(0);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            curBlend = true;
            curAlpha = false;
            curTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        }
    }

    public static void drawUiText(String text, float x, float y, float size, boolean bold, int argb) {
        ClaraFontRenderer.of(size, bold).drawString(text, x, y, argb, true);
    }

    public static void drawUiCentered(String text, float centerX, float y, float size, boolean bold, int argb) {
        ClaraFontRenderer.of(size, bold).drawCenteredString(text, centerX, y, argb, true);
    }

    public static float uiTextWidth(String text, float size, boolean bold) {
        return ClaraFontRenderer.of(size, bold).getStringWidth(text);
    }

    public static float uiLineHeight(float size, boolean bold) {
        return ClaraFontRenderer.of(size, bold).getLineHeight();
    }

    public static void beginPhysicalPass(int displayW, int displayH) {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0, Math.max(1, displayW), Math.max(1, displayH), 0.0, 1000.0, 3000.0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0f, 0.0f, -2000.0f);
        beginUiBatch();
    }

    public static void endPhysicalPass() {
        endUiBatch();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
    }

    public static void drawPxText(String text, float x, float y, float pxSize, boolean bold, int argb, boolean shadow) {
        ClaraFontRenderer.ofPhysical(pxSize, bold).drawString(text, x, y, argb, shadow);
    }

    public static void drawPxCentered(String text, float centerX, float y, float pxSize, boolean bold, int argb, boolean shadow) {
        ClaraFontRenderer.ofPhysical(pxSize, bold).drawCenteredString(text, centerX, y, argb, shadow);
    }

    public static float pxTextWidth(String text, float pxSize, boolean bold) {
        return ClaraFontRenderer.ofPhysical(pxSize, bold).getStringWidth(text);
    }

    public static float pxLineHeight(float pxSize, boolean bold) {
        return ClaraFontRenderer.ofPhysical(pxSize, bold).getLineHeight();
    }

    public static float pxAscent(float pxSize, boolean bold) {
        return ClaraFontRenderer.ofPhysical(pxSize, bold).getAscent();
    }

    public static void drawRoundedRectPx(float x, float y, float width, float height, float radius, int argb) {
        drawRoundedBox(x, y, width, height, radius, 0.0f, argb, 0, 0.85f, 0.0f);
    }

    public static void drawRoundedRectBorderPx(float x, float y, float width, float height, float radius,
                                               float borderThickness, int fillArgb, int borderArgb) {
        drawRoundedBox(x, y, width, height, radius, borderThickness, fillArgb, borderArgb, 0.85f, 0.0f);
    }

    public static void drawDropShadowPx(float x, float y, float width, float height, float radius, float spread, int shadowArgb) {
        float s = Math.max(2.0f, spread);
        drawRoundedBox(x - s, y - s, width + s * 2.0f, height + s * 2.0f,
                radius, 0.0f, shadowArgb, 0, s, s);
    }

    /**
     * Restores core fixed-function GL state expected by Minecraft/Forge GlStateManager shadow cache
     * after custom shader and vector rendering (notably GL_TEXTURE_2D for Framebuffer blit).
     */
    public static void restoreMinecraftOverlayState() {
        GL20.glUseProgram(0);
        curProgram = 0;
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static void ensureShader() {
        if (shaderChecked) {
            return;
        }
        shaderChecked = true;
        int vs = 0;
        int fs = 0;
        try {
            vs = compileShader(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            fs = compileShader(GL20.GL_FRAGMENT_SHADER, ROUNDED_FRAGMENT_SHADER);
            if (vs == 0 || fs == 0) {
                return;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                System.err.println("[ClaraGL] Shader link error: " + GL20.glGetProgramInfoLog(prog, 1024));
                GL20.glDeleteProgram(prog);
                return;
            }
            programId = prog;
            uSize = GL20.glGetUniformLocation(prog, "u_size");
            uRadius = GL20.glGetUniformLocation(prog, "u_radius");
            uSoftness = GL20.glGetUniformLocation(prog, "u_softness");
            uInset = GL20.glGetUniformLocation(prog, "u_inset");
            uBorderThickness = GL20.glGetUniformLocation(prog, "u_borderThickness");
            uFillColor = GL20.glGetUniformLocation(prog, "u_fillColor");
            uBorderColor = GL20.glGetUniformLocation(prog, "u_borderColor");
        } catch (Throwable t) {
            programId = 0;
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    private static int compileShader(int type, String source) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, source);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            System.err.println("[ClaraGL] Shader compile error: " + GL20.glGetShaderInfoLog(id, 1024));
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }

    public static void drawRoundedRect(float x, float y, float width, float height, float radius, int argb) {
        drawRoundedBox(x, y, width, height, radius, 0.0f, argb, 0, 0.65f, 0.0f);
    }

    public static void drawRoundedRectBorder(float x, float y, float width, float height, float radius,
                                             float borderThickness, int fillArgb, int borderArgb) {
        drawRoundedBox(x, y, width, height, radius, borderThickness, fillArgb, borderArgb, 0.65f, 0.0f);
    }

    public static void drawDropShadow(float x, float y, float width, float height, float radius, float spread, int shadowArgb) {
        float s = Math.max(1.5f, spread);
        drawRoundedBox(x - s, y - s, width + s * 2.0f, height + s * 2.0f,
                radius, 0.0f, shadowArgb, 0, s, s);
    }

    private static void drawRoundedBox(float x, float y, float width, float height, float radius,
                                       float borderThickness, int fillArgb, int borderArgb, float softness, float inset) {
        if (width <= 0.0f || height <= 0.0f) {
            return;
        }
        ensureShader();
        if (batchDepth > 0) {
            setBlendState(true);
            setTexture2DState(false);
            setAlphaTestState(false);
            if (programId != 0) {
                float clampedR = inset > 0.0f ? Math.max(0.0f, radius) : Math.min(radius, Math.min(width, height) * 0.5f);
                useProgramState(programId);
                GL20.glUniform2f(uSize, width, height);
                GL20.glUniform1f(uRadius, clampedR);
                GL20.glUniform1f(uSoftness, softness);
                GL20.glUniform1f(uInset, inset);
                GL20.glUniform1f(uBorderThickness, borderThickness);
                setUniformColor(uFillColor, fillArgb);
                setUniformColor(uBorderColor, borderArgb);

                GL11.glBegin(GL11.GL_QUADS);
                GL11.glTexCoord2f(0.0f, 0.0f);
                GL11.glVertex2f(x, y);
                GL11.glTexCoord2f(0.0f, 1.0f);
                GL11.glVertex2f(x, y + height);
                GL11.glTexCoord2f(1.0f, 1.0f);
                GL11.glVertex2f(x + width, y + height);
                GL11.glTexCoord2f(1.0f, 0.0f);
                GL11.glVertex2f(x + width, y);
                GL11.glEnd();
            } else {
                useProgramState(0);
                drawFlatQuadImmediate(x, y, width, height, fillArgb);
            }
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        if (programId != 0) {
            float clampedR = inset > 0.0f ? Math.max(0.0f, radius) : Math.min(radius, Math.min(width, height) * 0.5f);
            GL20.glUseProgram(programId);
            GL20.glUniform2f(uSize, width, height);
            GL20.glUniform1f(uRadius, clampedR);
            GL20.glUniform1f(uSoftness, softness);
            GL20.glUniform1f(uInset, inset);
            GL20.glUniform1f(uBorderThickness, borderThickness);
            setUniformColor(uFillColor, fillArgb);
            setUniformColor(uBorderColor, borderArgb);

            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0f, 0.0f);
            GL11.glVertex2f(x, y);
            GL11.glTexCoord2f(0.0f, 1.0f);
            GL11.glVertex2f(x, y + height);
            GL11.glTexCoord2f(1.0f, 1.0f);
            GL11.glVertex2f(x + width, y + height);
            GL11.glTexCoord2f(1.0f, 0.0f);
            GL11.glVertex2f(x + width, y);
            GL11.glEnd();

            GL20.glUseProgram(0);
        } else {
            drawFlatQuadImmediate(x, y, width, height, fillArgb);
        }

        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        restoreFlag(GL11.GL_TEXTURE_2D, prevTex);
        restoreFlag(GL11.GL_BLEND, prevBlend);
        restoreFlag(GL11.GL_ALPHA_TEST, prevAlpha);
    }

    public static void drawRect(float x, float y, float width, float height, int argb) {
        if (width <= 0.0f || height <= 0.0f) {
            return;
        }
        if (batchDepth > 0) {
            useProgramState(0);
            setBlendState(true);
            setTexture2DState(false);
            setAlphaTestState(false);
            drawFlatQuadImmediate(x, y, width, height, argb);
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        drawFlatQuadImmediate(x, y, width, height, argb);

        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        restoreFlag(GL11.GL_TEXTURE_2D, prevTex);
        restoreFlag(GL11.GL_BLEND, prevBlend);
        restoreFlag(GL11.GL_ALPHA_TEST, prevAlpha);
    }

    public static void drawGradientV(float x, float y, float width, float height, int topArgb, int bottomArgb) {
        if (batchDepth > 0) {
            useProgramState(0);
            setBlendState(true);
            setTexture2DState(false);
            setAlphaTestState(false);
            setShadeModelState(GL11.GL_SMOOTH);

            GL11.glBegin(GL11.GL_QUADS);
            glColor(topArgb);
            GL11.glVertex2f(x + width, y);
            GL11.glVertex2f(x, y);
            glColor(bottomArgb);
            GL11.glVertex2f(x, y + height);
            GL11.glVertex2f(x + width, y + height);
            GL11.glEnd();
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        int prevShade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glBegin(GL11.GL_QUADS);
        glColor(topArgb);
        GL11.glVertex2f(x + width, y);
        GL11.glVertex2f(x, y);
        glColor(bottomArgb);
        GL11.glVertex2f(x, y + height);
        GL11.glVertex2f(x + width, y + height);
        GL11.glEnd();

        GL11.glShadeModel(prevShade);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        restoreFlag(GL11.GL_TEXTURE_2D, prevTex);
        restoreFlag(GL11.GL_BLEND, prevBlend);
        restoreFlag(GL11.GL_ALPHA_TEST, prevAlpha);
    }

    public static void drawGradientH(float x, float y, float width, float height, int leftArgb, int rightArgb) {
        if (width <= 0.0f || height <= 0.0f) {
            return;
        }
        if (batchDepth > 0) {
            useProgramState(0);
            setBlendState(true);
            setTexture2DState(false);
            setAlphaTestState(false);
            setShadeModelState(GL11.GL_SMOOTH);

            GL11.glBegin(GL11.GL_QUADS);
            glColor(leftArgb);
            GL11.glVertex2f(x, y);
            GL11.glVertex2f(x, y + height);
            glColor(rightArgb);
            GL11.glVertex2f(x + width, y + height);
            GL11.glVertex2f(x + width, y);
            GL11.glEnd();
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        int prevShade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glBegin(GL11.GL_QUADS);
        glColor(leftArgb);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x, y + height);
        glColor(rightArgb);
        GL11.glVertex2f(x + width, y + height);
        GL11.glVertex2f(x + width, y);
        GL11.glEnd();

        GL11.glShadeModel(prevShade);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        restoreFlag(GL11.GL_TEXTURE_2D, prevTex);
        restoreFlag(GL11.GL_BLEND, prevBlend);
        restoreFlag(GL11.GL_ALPHA_TEST, prevAlpha);
    }

    public static void drawRadialGlow(float cx, float cy, float rx, float ry, int centerArgb, int edgeArgb) {
        if (rx <= 0.0f || ry <= 0.0f) {
            return;
        }
        if (batchDepth > 0) {
            useProgramState(0);
            setBlendState(true);
            setTexture2DState(false);
            setAlphaTestState(false);
            setShadeModelState(GL11.GL_SMOOTH);

            GL11.glBegin(GL11.GL_TRIANGLE_FAN);
            glColor(centerArgb);
            GL11.glVertex2f(cx, cy);
            glColor(edgeArgb);
            for (int i = 0; i <= GLOW_SEGS; i++) {
                GL11.glVertex2f(cx + GLOW_COS[i] * rx, cy + GLOW_SIN[i] * ry);
            }
            GL11.glEnd();
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        int prevShade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glBegin(GL11.GL_TRIANGLE_FAN);
        glColor(centerArgb);
        GL11.glVertex2f(cx, cy);
        glColor(edgeArgb);
        for (int i = 0; i <= GLOW_SEGS; i++) {
            GL11.glVertex2f(cx + GLOW_COS[i] * rx, cy + GLOW_SIN[i] * ry);
        }
        GL11.glEnd();

        GL11.glShadeModel(prevShade);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        restoreFlag(GL11.GL_TEXTURE_2D, prevTex);
        restoreFlag(GL11.GL_BLEND, prevBlend);
        restoreFlag(GL11.GL_ALPHA_TEST, prevAlpha);
    }

    public static void drawLine(float x1, float y1, float x2, float y2, float lineWidth, int argb) {
        if (batchDepth > 0) {
            useProgramState(0);
            setBlendState(true);
            setTexture2DState(false);
            GL11.glLineWidth(lineWidth);
            glColor(argb);
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2f(x1, y1);
            GL11.glVertex2f(x2, y2);
            GL11.glEnd();
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glLineWidth(lineWidth);
        glColor(argb);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2f(x1, y1);
        GL11.glVertex2f(x2, y2);
        GL11.glEnd();
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        restoreFlag(GL11.GL_TEXTURE_2D, prevTex);
        restoreFlag(GL11.GL_BLEND, prevBlend);
    }

    public static void pushScissor(float x, float y, float width, float height) {
        MinecraftBridge bridge = MinecraftBridge.get();
        int factor = bridge.getScaleFactor();
        int displayH = bridge.getDisplayHeight();

        int sx = Math.round(x * factor);
        int sy = Math.round(displayH - (y + height) * factor);
        int sw = Math.max(0, Math.round(width * factor));
        int sh = Math.max(0, Math.round(height * factor));
        pushScissorRaw(sx, sy, sw, sh);
    }

    public static void pushScissorPx(float x, float y, float width, float height, int displayH) {
        int sx = Math.round(x);
        int sy = Math.round(displayH - (y + height));
        int sw = Math.max(0, Math.round(width));
        int sh = Math.max(0, Math.round(height));
        pushScissorRaw(sx, sy, sw, sh);
    }

    private static void pushScissorRaw(int sx, int sy, int sw, int sh) {
        if (scissorDepth > 0) {
            int p = scissorDepth - 1;
            int nx1 = Math.max(sx, SCISSOR_X[p]);
            int ny1 = Math.max(sy, SCISSOR_Y[p]);
            int nx2 = Math.min(sx + sw, SCISSOR_X[p] + SCISSOR_W[p]);
            int ny2 = Math.min(sy + sh, SCISSOR_Y[p] + SCISSOR_H[p]);
            sx = nx1;
            sy = ny1;
            sw = Math.max(0, nx2 - nx1);
            sh = Math.max(0, ny2 - ny1);
        }
        if (scissorDepth < MAX_SCISSOR_DEPTH) {
            SCISSOR_X[scissorDepth] = sx;
            SCISSOR_Y[scissorDepth] = sy;
            SCISSOR_W[scissorDepth] = sw;
            SCISSOR_H[scissorDepth] = sh;
            scissorDepth++;
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, sw, sh);
    }

    public static void popScissor() {
        if (scissorDepth > 0) {
            scissorDepth--;
        }
        if (scissorDepth == 0) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        } else {
            int p = scissorDepth - 1;
            GL11.glScissor(SCISSOR_X[p], SCISSOR_Y[p], SCISSOR_W[p], SCISSOR_H[p]);
        }
    }

    public static void drawText(String text, float x, float y, int color) {
        drawText(text, x, y, color, true);
    }

    public static void drawText(String text, float x, float y, int color, boolean shadow) {
        prepareForMinecraftDraw();
        MinecraftBridge.get().drawString(text, x, y, color, shadow);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static void drawTextPlain(String text, float x, float y, int color) {
        prepareForMinecraftDraw();
        MinecraftBridge.get().drawString(text, x, y, color, false);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static void drawCenteredText(String text, float centerX, float y, int color) {
        int w = MinecraftBridge.get().getStringWidth(text);
        drawText(text, centerX - w * 0.5f, y, color);
    }

    public static void drawScaledText(String text, float x, float y, float scale, int color, boolean centered) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0f);
        GL11.glScalef(scale, scale, 1.0f);
        if (centered) {
            int w = MinecraftBridge.get().getStringWidth(text);
            drawText(text, -w * 0.5f, 0.0f, color);
        } else {
            drawText(text, 0.0f, 0.0f, color);
        }
        GL11.glPopMatrix();
    }

    public static int textWidth(String text) {
        return MinecraftBridge.get().getStringWidth(text);
    }

    private static void drawFlatQuadImmediate(float x, float y, float width, float height, int argb) {
        glColor(argb);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x, y + height);
        GL11.glVertex2f(x + width, y + height);
        GL11.glVertex2f(x + width, y);
        GL11.glVertex2f(x, y);
        GL11.glEnd();
    }

    private static void glColor(int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        GL11.glColor4f(r, g, b, a);
    }

    private static void setUniformColor(int location, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        GL20.glUniform4f(location, r, g, b, a);
    }

    private static void restoreFlag(int cap, boolean enabled) {
        if (enabled) {
            GL11.glEnable(cap);
        } else {
            GL11.glDisable(cap);
        }
    }
}
