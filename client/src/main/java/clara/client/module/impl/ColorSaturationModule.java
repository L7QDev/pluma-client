package clara.client.module.impl;

import clara.client.bridge.MinecraftBridge;
import clara.client.module.Category;
import clara.client.module.Module;
import clara.client.module.setting.NumberSetting;
import clara.client.render.Render2D;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.nio.ByteBuffer;

/**
 * Real-time GPU Color Saturation post-processing shader (0.00 grayscale .. 1.00 neutral .. 2.00 vivid).
 * Safely snapshots the current color buffer via glCopyTexSubImage2D before applying the GLSL 120 pass,
 * guaranteeing zero FBO feedback loops across OptiFine, Forge, and F11 fullscreen resizes.
 */
public final class ColorSaturationModule extends Module {
    private static final String VS =
            "#version 120\n"
            + "varying vec2 v_uv;\n"
            + "void main() {\n"
            + "    v_uv = gl_MultiTexCoord0.xy;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FS =
            "#version 120\n"
            + "uniform sampler2D u_scene;\n"
            + "uniform float u_saturation;\n"
            + "varying vec2 v_uv;\n"
            + "void main() {\n"
            + "    vec4 src = texture2D(u_scene, v_uv);\n"
            + "    float luma = dot(src.rgb, vec3(0.2126, 0.7152, 0.0722));\n"
            + "    vec3 adjusted = mix(vec3(luma), src.rgb, u_saturation);\n"
            + "    gl_FragColor = vec4(clamp(adjusted, 0.0, 1.0), 1.0);\n"
            + "}\n";

    private final NumberSetting saturation = addSetting(
            new NumberSetting("saturation", "Intensidade de saturação", 1.35f, 0.0f, 2.25f, 0.05f));

    private boolean shaderChecked;
    private int programId;
    private int uScene;
    private int uSat;
    private int copyTexId;
    private int copyTexW;
    private int copyTexH;

    public ColorSaturationModule() {
        super("color_saturation", "Color Saturation", "Aumenta ou reduz a vivacidade das cores do mundo em tempo real.", Category.VISUAL, false);
    }

    @Override
    protected void onDisable() {
        if (copyTexId != 0) {
            try {
                GL11.glDeleteTextures(copyTexId);
            } catch (Throwable ignored) {
            }
            copyTexId = 0;
            copyTexW = 0;
            copyTexH = 0;
        }
    }

    public void applyWorldPass() {
        if (!isEnabled()) {
            return;
        }
        float sat = saturation.getFloat();
        if (Math.abs(sat - 1.0f) < 0.01f) {
            return;
        }
        MinecraftBridge b = MinecraftBridge.get();
        if (!b.hasWorld()) {
            return;
        }
        int dispW = b.getDisplayWidth();
        int dispH = b.getDisplayHeight();
        if (dispW <= 0 || dispH <= 0) {
            return;
        }
        ensureShader();
        if (programId == 0) {
            return;
        }
        ensureCopyTexture(dispW, dispH);

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        int prevBound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_ALPHA_TEST);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexId);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, dispW, dispH);

        Render2D.beginPhysicalPass(dispW, dispH);
        try {
            Render2D.setTexture2DState(true);
            Render2D.setBlendState(false);
            Render2D.setAlphaTestState(false);
            Render2D.bindTexture2DState(copyTexId);
            Render2D.useProgramState(programId);
            GL20.glUniform1i(uScene, 0);
            GL20.glUniform1f(uSat, sat);

            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glBegin(GL11.GL_QUADS);
            // CopyTexSubImage2D has origin bottom-left (v=1 at top, v=0 at bottom)
            GL11.glTexCoord2f(0.0f, 1.0f);
            GL11.glVertex2f(0.0f, 0.0f);
            GL11.glTexCoord2f(0.0f, 0.0f);
            GL11.glVertex2f(0.0f, dispH);
            GL11.glTexCoord2f(1.0f, 0.0f);
            GL11.glVertex2f(dispW, dispH);
            GL11.glTexCoord2f(1.0f, 1.0f);
            GL11.glVertex2f(dispW, 0.0f);
            GL11.glEnd();

            Render2D.useProgramState(0);
        } finally {
            Render2D.endPhysicalPass();
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBound);
        if (!prevTex) GL11.glDisable(GL11.GL_TEXTURE_2D);
        if (prevBlend) GL11.glEnable(GL11.GL_BLEND);
        if (prevDepth) GL11.glEnable(GL11.GL_DEPTH_TEST);
        if (prevAlpha) GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private void ensureCopyTexture(int w, int h) {
        if (copyTexId != 0 && copyTexW == w && copyTexH == h) {
            return;
        }
        int prevBound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (copyTexId == 0) {
            copyTexId = GL11.glGenTextures();
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBound);
        copyTexW = w;
        copyTexH = h;
    }

    private void ensureShader() {
        if (shaderChecked) {
            return;
        }
        shaderChecked = true;
        int vs = 0;
        int fs = 0;
        try {
            vs = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
            GL20.glShaderSource(vs, VS);
            GL20.glCompileShader(vs);
            fs = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
            GL20.glShaderSource(fs, FS);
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
            programId = prog;
            uScene = GL20.glGetUniformLocation(prog, "u_scene");
            uSat = GL20.glGetUniformLocation(prog, "u_saturation");
        } catch (Throwable ignored) {
            programId = 0;
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }
}
