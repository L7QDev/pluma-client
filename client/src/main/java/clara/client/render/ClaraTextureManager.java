package clara.client.render;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads embedded Clara Client textures into OpenGL and applies the Windows/LWJGL taskbar icon.
 */
public final class ClaraTextureManager {
    private static final Map<String, TextureEntry> CACHE_LINEAR = new HashMap<String, TextureEntry>();
    private static final Map<String, TextureEntry> CACHE_NEAREST = new HashMap<String, TextureEntry>();

    private static final String CLIP_VS =
            "#version 120\n"
            + "varying vec2 v_uv;\n"
            + "varying vec2 v_pos;\n"
            + "void main() {\n"
            + "    v_uv = gl_MultiTexCoord0.xy;\n"
            + "    v_pos = gl_Vertex.xy;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String CLIP_FS =
            "#version 120\n"
            + "uniform sampler2D u_tex;\n"
            + "uniform vec4 u_tint;\n"
            + "uniform vec2 u_clipOrigin;\n"
            + "uniform vec2 u_clipSize;\n"
            + "uniform float u_clipRadius;\n"
            + "varying vec2 v_uv;\n"
            + "varying vec2 v_pos;\n"
            + "float roundedSdf(vec2 p, vec2 b, float r) {\n"
            + "    vec2 q = abs(p) - b + vec2(r);\n"
            + "    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 halfSize = u_clipSize * 0.5;\n"
            + "    vec2 local = v_pos - (u_clipOrigin + halfSize);\n"
            + "    float dist = roundedSdf(local, halfSize, u_clipRadius);\n"
            + "    float mask = 1.0 - smoothstep(-0.85, 0.85, dist);\n"
            + "    vec4 tex = texture2D(u_tex, v_uv) * u_tint;\n"
            + "    gl_FragColor = vec4(tex.rgb, tex.a * mask);\n"
            + "}\n";

    private static boolean clipShaderChecked;
    private static int clipProgram;
    private static int uClipTex;
    private static int uClipTint;
    private static int uClipOrigin;
    private static int uClipSize;
    private static int uClipRadius;

    public static final class TextureEntry {
        public final int id;
        public final int width;
        public final int height;

        TextureEntry(int id, int width, int height) {
            this.id = id;
            this.width = width;
            this.height = height;
        }
    }

    private ClaraTextureManager() {
    }

    public static void applyWindowIcon() {
        try {
            ByteBuffer icon16 = readIconBuffer("/assets/clara/icons/icon_16.png");
            ByteBuffer icon32 = readIconBuffer("/assets/clara/icons/icon_32.png");
            if (icon16 != null && icon32 != null && Display.isCreated()) {
                Display.setIcon(new ByteBuffer[]{icon16, icon32});
            }
        } catch (Throwable t) {
            System.err.println("[ClaraGL] Failed to apply window icon: " + t);
        }
    }

    private static ByteBuffer readIconBuffer(String resourcePath) throws Exception {
        InputStream in = ClaraTextureManager.class.getResourceAsStream(resourcePath);
        if (in == null) {
            return null;
        }
        try {
            BufferedImage img = ImageIO.read(in);
            int w = img.getWidth();
            int h = img.getHeight();
            int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
            ByteBuffer buf = ByteBuffer.allocate(argb.length * 4);
            for (int i = 0; i < argb.length; i++) {
                int c = argb[i];
                buf.putInt((c << 8) | ((c >>> 24) & 0xFF));
            }
            buf.flip();
            return buf;
        } finally {
            in.close();
        }
    }

    public static TextureEntry get(String resourcePath) {
        return get(resourcePath, false);
    }

    public static TextureEntry get(String resourcePath, boolean nearest) {
        Map<String, TextureEntry> cache = nearest ? CACHE_NEAREST : CACHE_LINEAR;
        TextureEntry cached = cache.get(resourcePath);
        if (cached != null) {
            return cached;
        }
        try {
            InputStream in = ClaraTextureManager.class.getResourceAsStream(resourcePath);
            if (in == null) {
                return null;
            }
            BufferedImage img;
            try {
                img = ImageIO.read(in);
            } finally {
                in.close();
            }
            if (img == null) {
                return null;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            int[] pixels = new int[w * h];
            img.getRGB(0, 0, w, h, pixels, 0, w);

            ByteBuffer buffer = BufferUtils.createByteBuffer(w * h * 4);
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    int p = pixels[row + x];
                    buffer.put((byte) ((p >> 16) & 0xFF));
                    buffer.put((byte) ((p >> 8) & 0xFF));
                    buffer.put((byte) (p & 0xFF));
                    buffer.put((byte) ((p >> 24) & 0xFF));
                }
            }
            buffer.flip();

            int filter = nearest ? GL11.GL_NEAREST : GL11.GL_LINEAR;
            int texId = GL11.glGenTextures();
            int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);

            TextureEntry entry = new TextureEntry(texId, w, h);
            cache.put(resourcePath, entry);
            return entry;
        } catch (Throwable t) {
            System.err.println("[ClaraGL] Texture load failed for " + resourcePath + ": " + t);
            return null;
        }
    }

    public static void drawTexture(String resourcePath, float x, float y, float width, float height, int tintArgb) {
        TextureEntry entry = get(resourcePath, false);
        if (entry == null) {
            return;
        }
        drawUvRect(entry.id, x, y, width, height, 0.0f, 0.0f, 1.0f, 1.0f, tintArgb);
    }

    public static void drawTextureNearest(String resourcePath, float x, float y, float width, float height, int tintArgb) {
        TextureEntry entry = get(resourcePath, true);
        if (entry == null) {
            return;
        }
        drawUvRect(entry.id, x, y, width, height, 0.0f, 0.0f, 1.0f, 1.0f, tintArgb);
    }

    /**
     * Draws a texture clipped smoothly against an arbitrary rounded rectangle (e.g. sidebar corner pixels).
     */
    public static void drawTextureClippedRounded(String resourcePath, boolean nearest,
                                                 float x, float y, float width, float height,
                                                 float clipX, float clipY, float clipW, float clipH, float clipRadius,
                                                 int tintArgb) {
        TextureEntry entry = get(resourcePath, nearest);
        if (entry == null) {
            return;
        }
        ensureClipShader();
        if (clipProgram == 0) {
            drawUvRect(entry.id, x, y, width, height, 0.0f, 0.0f, 1.0f, 1.0f, tintArgb);
            return;
        }
        float a = ((tintArgb >>> 24) & 0xFF) / 255.0f;
        float r = ((tintArgb >>> 16) & 0xFF) / 255.0f;
        float g = ((tintArgb >>> 8) & 0xFF) / 255.0f;
        float b = (tintArgb & 0xFF) / 255.0f;

        if (Render2D.isBatchActive()) {
            Render2D.setTexture2DState(true);
            Render2D.setBlendState(true);
            Render2D.setAlphaTestState(false);
            Render2D.bindTexture2DState(entry.id);
            Render2D.useProgramState(clipProgram);
            GL20.glUniform1i(uClipTex, 0);
            GL20.glUniform4f(uClipTint, r, g, b, a);
            GL20.glUniform2f(uClipOrigin, clipX, clipY);
            GL20.glUniform2f(uClipSize, clipW, clipH);
            GL20.glUniform1f(uClipRadius, clipRadius);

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
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, entry.id);

        GL20.glUseProgram(clipProgram);
        GL20.glUniform1i(uClipTex, 0);
        GL20.glUniform4f(uClipTint, r, g, b, a);
        GL20.glUniform2f(uClipOrigin, clipX, clipY);
        GL20.glUniform2f(uClipSize, clipW, clipH);
        GL20.glUniform1f(uClipRadius, clipRadius);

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
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBound);
        if (!prevTex) GL11.glDisable(GL11.GL_TEXTURE_2D);
        if (!prevBlend) GL11.glDisable(GL11.GL_BLEND);
        if (prevAlpha) GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    private static void ensureClipShader() {
        if (clipShaderChecked) {
            return;
        }
        clipShaderChecked = true;
        int vs = 0;
        int fs = 0;
        try {
            vs = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
            GL20.glShaderSource(vs, CLIP_VS);
            GL20.glCompileShader(vs);
            fs = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
            GL20.glShaderSource(fs, CLIP_FS);
            GL20.glCompileShader(fs);
            if (GL20.glGetShaderi(vs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE
                    || GL20.glGetShaderi(fs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
                return;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                GL20.glDeleteProgram(prog);
                return;
            }
            clipProgram = prog;
            uClipTex = GL20.glGetUniformLocation(prog, "u_tex");
            uClipTint = GL20.glGetUniformLocation(prog, "u_tint");
            uClipOrigin = GL20.glGetUniformLocation(prog, "u_clipOrigin");
            uClipSize = GL20.glGetUniformLocation(prog, "u_clipSize");
            uClipRadius = GL20.glGetUniformLocation(prog, "u_clipRadius");
        } catch (Throwable ignored) {
            clipProgram = 0;
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    public static void drawTextureCover(String resourcePath, float x, float y, float width, float height,
                                        float offsetXNorm, float offsetYNorm, int tintArgb) {
        TextureEntry entry = get(resourcePath);
        if (entry == null || width <= 0.0f || height <= 0.0f) {
            return;
        }
        float texAspect = (float) entry.width / Math.max(1.0f, entry.height);
        float boxAspect = width / height;

        float u0 = 0.0f, v0 = 0.0f, u1 = 1.0f, v1 = 1.0f;
        if (boxAspect > texAspect) {
            float visibleV = texAspect / boxAspect;
            float slack = 1.0f - visibleV;
            v0 = slack * 0.5f + offsetYNorm * slack * 0.4f;
            v1 = v0 + visibleV;
        } else if (texAspect > boxAspect) {
            float visibleU = boxAspect / texAspect;
            float slack = 1.0f - visibleU;
            u0 = slack * 0.5f + offsetXNorm * slack * 0.4f;
            u1 = u0 + visibleU;
        }
        drawUvRect(entry.id, x, y, width, height, u0, v0, u1, v1, tintArgb);
    }

    private static void drawUvRect(int texId, float x, float y, float width, float height,
                                   float u0, float v0, float u1, float v1, int tintArgb) {
        float a = ((tintArgb >>> 24) & 0xFF) / 255.0f;
        float r = ((tintArgb >>> 16) & 0xFF) / 255.0f;
        float g = ((tintArgb >>> 8) & 0xFF) / 255.0f;
        float b = (tintArgb & 0xFF) / 255.0f;

        if (Render2D.isBatchActive()) {
            Render2D.useProgramState(0);
            Render2D.setTexture2DState(true);
            Render2D.setBlendState(true);
            Render2D.setAlphaTestState(false);
            Render2D.bindTexture2DState(texId);
            GL11.glColor4f(r, g, b, a);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(u0, v0);
            GL11.glVertex2f(x, y);
            GL11.glTexCoord2f(u0, v1);
            GL11.glVertex2f(x, y + height);
            GL11.glTexCoord2f(u1, v1);
            GL11.glVertex2f(x + width, y + height);
            GL11.glTexCoord2f(u1, v0);
            GL11.glVertex2f(x + width, y);
            GL11.glEnd();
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
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);

        GL11.glColor4f(r, g, b, a);

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(u0, v0);
        GL11.glVertex2f(x, y);
        GL11.glTexCoord2f(u0, v1);
        GL11.glVertex2f(x, y + height);
        GL11.glTexCoord2f(u1, v1);
        GL11.glVertex2f(x + width, y + height);
        GL11.glTexCoord2f(u1, v0);
        GL11.glVertex2f(x + width, y);
        GL11.glEnd();

        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBound);
        if (!prevTex) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
        }
        if (!prevBlend) {
            GL11.glDisable(GL11.GL_BLEND);
        }
        if (prevAlpha) {
            GL11.glEnable(GL11.GL_ALPHA_TEST);
        }
    }
}
