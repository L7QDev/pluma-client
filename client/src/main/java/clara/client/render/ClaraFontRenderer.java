package clara.client.render;

import clara.client.bridge.MinecraftBridge;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * High-performance anti-aliased TrueType font atlas renderer powered by embedded Inter (Medium & SemiBold).
 *
 * Optimizations:
 * - Zero-allocation primitive int-keyed LRU cache capped at 24 atlases (deletes evicted GL textures to bound VRAM).
 * - Flat Glyph[256] direct lookup array + tiny extra-glyph table (zero Character boxing or HashMap lookup per char).
 * - Single-pass GL_QUADS rendering combining shadow + foreground inside Render2D's state-batched UI pass.
 */
public final class ClaraFontRenderer {
    private static final String EXTRA_CHARS = "\u2022\u00b0\u00d7\u25b6\u25be\u2192\u2190\u21c4\u25cf\u2713\u2026\u2039\u203a"; // •°×▶▾→←⇄●✓…‹›
    private static final int MAX_CACHED_ATLASES = 24;

    private static final int[] CACHE_KEYS = new int[MAX_CACHED_ATLASES];
    private static final ClaraFontRenderer[] CACHE_VALS = new ClaraFontRenderer[MAX_CACHED_ATLASES];
    private static final long[] CACHE_LRU = new long[MAX_CACHED_ATLASES];
    private static int cacheCount;
    private static long lruClock;

    private static volatile boolean fontsLoaded;
    private static Font baseInterMedium;
    private static Font baseInterSemiBold;

    private static final class Glyph {
        final float u0, v0, u1, v1;
        final float logicalWidth;
        final float logicalHeight;

        Glyph(float u0, float v0, float u1, float v1, float logicalWidth, float logicalHeight) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.logicalWidth = logicalWidth;
            this.logicalHeight = logicalHeight;
        }
    }

    private final int textureId;
    private final float lineHeight;
    private final float ascentPx;
    private final float spaceWidth;
    private final Glyph[] asciiGlyphs = new Glyph[256];
    private final char[] extraKeys = new char[EXTRA_CHARS.length()];
    private final Glyph[] extraGlyphs = new Glyph[EXTRA_CHARS.length()];
    private int extraCount;

    private ClaraFontRenderer(boolean bold, float logicalPointSize, int supersample) {
        ensureEmbeddedFonts();

        StringBuilder charset = new StringBuilder(260);
        for (int c = 32; c <= 126; c++) {
            charset.append((char) c);
        }
        for (int c = 160; c <= 255; c++) {
            charset.append((char) c);
        }
        charset.append(EXTRA_CHARS);

        float fontPx = Math.max(9.0f, logicalPointSize * supersample);
        Font awtFont = deriveFont(bold, fontPx);

        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        pg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        pg.setFont(awtFont);
        FontMetrics fm = pg.getFontMetrics();
        int ascent = fm.getAscent();
        int glyphH = Math.max(1, fm.getHeight());
        this.lineHeight = glyphH / (float) supersample;
        this.ascentPx = ascent / (float) supersample;

        int pad = Math.max(2, supersample + 1);
        int atlasSize = 512;
        Map<Character, int[]> placements = null;

        while (atlasSize <= 2048) {
            Map<Character, int[]> candidate = new HashMap<Character, int[]>();
            int curX = pad;
            int curY = pad;
            boolean overflow = false;
            for (int i = 0; i < charset.length(); i++) {
                char ch = charset.charAt(i);
                if (!awtFont.canDisplay(ch) && ch != ' ') {
                    continue;
                }
                int cw = Math.max(1, fm.charWidth(ch));
                int cellW = cw + pad * 2;
                if (curX + cellW >= atlasSize) {
                    curX = pad;
                    curY += glyphH + pad * 2;
                }
                if (curY + glyphH + pad >= atlasSize) {
                    overflow = true;
                    break;
                }
                candidate.put(ch, new int[]{curX, curY, cw, glyphH});
                curX += cellW;
            }
            placements = candidate;
            if (!overflow) {
                break;
            }
            atlasSize *= 2;
        }
        pg.dispose();

        BufferedImage atlas = new BufferedImage(atlasSize, atlasSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = atlas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(awtFont);
        g.setColor(Color.WHITE);

        float invAtlas = 1.0f / atlasSize;
        float invSuper = 1.0f / supersample;
        for (Map.Entry<Character, int[]> entry : placements.entrySet()) {
            char ch = entry.getKey();
            int[] box = entry.getValue();
            g.drawString(String.valueOf(ch), box[0], box[1] + ascent);

            Glyph gl = new Glyph(
                    box[0] * invAtlas,
                    box[1] * invAtlas,
                    (box[0] + box[2]) * invAtlas,
                    (box[1] + box[3]) * invAtlas,
                    box[2] * invSuper,
                    box[3] * invSuper
            );
            if (ch < 256) {
                asciiGlyphs[ch] = gl;
            } else if (extraCount < extraKeys.length) {
                extraKeys[extraCount] = ch;
                extraGlyphs[extraCount] = gl;
                extraCount++;
            }
        }
        g.dispose();

        Glyph sp = asciiGlyphs[' '];
        this.spaceWidth = sp != null ? sp.logicalWidth : logicalPointSize * 0.32f;

        int[] pixels = new int[atlasSize * atlasSize];
        atlas.getRGB(0, 0, atlasSize, atlasSize, pixels, 0, atlasSize);
        ByteBuffer buf = BufferUtils.createByteBuffer(atlasSize * atlasSize * 4);
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            buf.put((byte) ((p >> 16) & 0xFF));
            buf.put((byte) ((p >> 8) & 0xFF));
            buf.put((byte) (p & 0xFF));
            buf.put((byte) ((p >> 24) & 0xFF));
        }
        buf.flip();

        int tex = GL11.glGenTextures();
        int prev = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, atlasSize, atlasSize, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prev);
        this.textureId = tex;
    }

    private static void ensureEmbeddedFonts() {
        if (fontsLoaded) {
            return;
        }
        fontsLoaded = true;
        baseInterMedium = loadResourceFont("/assets/clara/fonts/Inter-Medium.ttf");
        baseInterSemiBold = loadResourceFont("/assets/clara/fonts/Inter-SemiBold.ttf");
    }

    private static Font loadResourceFont(String path) {
        try {
            InputStream in = ClaraFontRenderer.class.getResourceAsStream(path);
            if (in == null) {
                return null;
            }
            try {
                return Font.createFont(Font.TRUETYPE_FONT, in);
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static Font deriveFont(boolean bold, float px) {
        Font base = bold ? baseInterSemiBold : baseInterMedium;
        if (base != null) {
            return base.deriveFont(Font.PLAIN, px);
        }
        int style = bold ? Font.BOLD : Font.PLAIN;
        Font f = new Font(bold ? "Segoe UI Semibold" : "Segoe UI", style, Math.round(px));
        if ("Dialog".equalsIgnoreCase(f.getFamily())) {
            return new Font("SansSerif", style, Math.round(px));
        }
        return f;
    }

    private static ClaraFontRenderer getOrCreate(int key, boolean bold, float size, int supersample) {
        long tick = ++lruClock;
        for (int i = 0; i < cacheCount; i++) {
            if (CACHE_KEYS[i] == key) {
                CACHE_LRU[i] = tick;
                return CACHE_VALS[i];
            }
        }
        ClaraFontRenderer created = new ClaraFontRenderer(bold, size, supersample);
        if (cacheCount < MAX_CACHED_ATLASES) {
            CACHE_KEYS[cacheCount] = key;
            CACHE_VALS[cacheCount] = created;
            CACHE_LRU[cacheCount] = tick;
            cacheCount++;
            return created;
        }
        // Evict least-recently-used font atlas and release its OpenGL VRAM texture
        int evictIdx = 0;
        long oldest = CACHE_LRU[0];
        for (int i = 1; i < MAX_CACHED_ATLASES; i++) {
            if (CACHE_LRU[i] < oldest) {
                oldest = CACHE_LRU[i];
                evictIdx = i;
            }
        }
        ClaraFontRenderer old = CACHE_VALS[evictIdx];
        if (old != null && old.textureId != 0) {
            GL11.glDeleteTextures(old.textureId);
        }
        CACHE_KEYS[evictIdx] = key;
        CACHE_VALS[evictIdx] = created;
        CACHE_LRU[evictIdx] = tick;
        return created;
    }

    public static ClaraFontRenderer of(float size, boolean bold) {
        int halfPts = Math.max(10, Math.round(size * 2.0f));
        int factor = Math.max(2, Math.min(4, MinecraftBridge.get().getScaleFactor()));
        int key = (halfPts << 4) | (factor << 1) | (bold ? 1 : 0);
        return getOrCreate(key, bold, halfPts * 0.5f, factor);
    }

    /**
     * Physical-pixel font instance (1:1 framebuffer pixels, supersampled 2x for sharp kerning).
     */
    public static ClaraFontRenderer ofPhysical(float pxSize, boolean bold) {
        int snapped = Math.max(10, Math.round(pxSize));
        int key = (1 << 24) | (snapped << 1) | (bold ? 1 : 0);
        return getOrCreate(key, bold, snapped, 2);
    }

    public float getLineHeight() {
        return lineHeight;
    }

    public float getAscent() {
        return ascentPx;
    }

    private Glyph glyphFor(char ch) {
        if (ch < 256) {
            return asciiGlyphs[ch];
        }
        for (int i = 0; i < extraCount; i++) {
            if (extraKeys[i] == ch) {
                return extraGlyphs[i];
            }
        }
        return null;
    }

    public float getStringWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 0.0f;
        }
        float w = 0.0f;
        int len = text.length();
        for (int i = 0; i < len; i++) {
            char ch = text.charAt(i);
            if (ch == '\u00a7' && i + 1 < len) {
                i++;
                continue;
            }
            Glyph gl = glyphFor(ch);
            w += gl != null ? gl.logicalWidth : spaceWidth;
        }
        return w;
    }

    public void drawCenteredString(String text, float centerX, float y, int argb, boolean shadow) {
        float w = getStringWidth(text);
        drawString(text, centerX - w * 0.5f, y, argb, shadow);
    }

    public void drawString(String text, float x, float y, int argb, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (Render2D.isBatchActive()) {
            Render2D.useProgramState(0);
            Render2D.setTexture2DState(true);
            Render2D.setBlendState(true);
            Render2D.setAlphaTestState(false);
            Render2D.bindTexture2DState(textureId);
            emitQuads(text, x, y, argb, shadow);
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        int prevBound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);

        emitQuads(text, x, y, argb, shadow);

        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBound);
        if (prevAlpha) GL11.glEnable(GL11.GL_ALPHA_TEST); else GL11.glDisable(GL11.GL_ALPHA_TEST);
        if (prevBlend) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
        if (!prevTex) GL11.glDisable(GL11.GL_TEXTURE_2D);
    }

    private void emitQuads(String text, float x, float y, int argb, boolean shadow) {
        int len = text.length();
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;

        GL11.glBegin(GL11.GL_QUADS);
        if (shadow) {
            GL11.glColor4f(0.0196f, 0.0314f, 0.0510f, a * 0.50f);
            float sx = x + 0.6f;
            float sy = y + 0.6f;
            for (int i = 0; i < len; i++) {
                char ch = text.charAt(i);
                if (ch == '\u00a7' && i + 1 < len) {
                    i++;
                    continue;
                }
                Glyph gl = glyphFor(ch);
                if (gl == null) {
                    sx += spaceWidth;
                    continue;
                }
                float gw = gl.logicalWidth;
                float gh = gl.logicalHeight;
                GL11.glTexCoord2f(gl.u0, gl.v0);
                GL11.glVertex2f(sx, sy);
                GL11.glTexCoord2f(gl.u0, gl.v1);
                GL11.glVertex2f(sx, sy + gh);
                GL11.glTexCoord2f(gl.u1, gl.v1);
                GL11.glVertex2f(sx + gw, sy + gh);
                GL11.glTexCoord2f(gl.u1, gl.v0);
                GL11.glVertex2f(sx + gw, sy);
                sx += gw;
            }
        }

        GL11.glColor4f(r, g, b, a);
        float curX = x;
        for (int i = 0; i < len; i++) {
            char ch = text.charAt(i);
            if (ch == '\u00a7' && i + 1 < len) {
                i++;
                continue;
            }
            Glyph gl = glyphFor(ch);
            if (gl == null) {
                curX += spaceWidth;
                continue;
            }
            float gw = gl.logicalWidth;
            float gh = gl.logicalHeight;
            GL11.glTexCoord2f(gl.u0, gl.v0);
            GL11.glVertex2f(curX, y);
            GL11.glTexCoord2f(gl.u0, gl.v1);
            GL11.glVertex2f(curX, y + gh);
            GL11.glTexCoord2f(gl.u1, gl.v1);
            GL11.glVertex2f(curX + gw, y + gh);
            GL11.glTexCoord2f(gl.u1, gl.v0);
            GL11.glVertex2f(curX + gw, y);
            curX += gw;
        }
        GL11.glEnd();
    }
}
