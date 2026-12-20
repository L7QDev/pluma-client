package clara.client.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Equirectangular 360-degree rotating panorama renderer with exact Menu.svg tint,
 * radial edge vignette, and center elliptical readability shade.
 */
public final class PanoramaRenderer {
    private static final String PANORAMA_PATH = "/assets/clara/textures/panorama_blur.jpg";

    // Faces u ~= 0.71 (golden sun on left, river in valley, blue waterfall on right cliff)
    private static final float START_YAW = 3.394f;
    private static final float BASE_PITCH = 0.02f;

    private static final String VERTEX_SHADER =
            "#version 120\n"
            + "void main() {\n"
            + "    gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 120\n"
            + "uniform sampler2D u_tex;\n"
            + "uniform float u_aspect;\n"
            + "uniform float u_yaw;\n"
            + "uniform float u_pitch;\n"
            + "void main() {\n"
            + "    vec2 uv = gl_TexCoord[0].xy;\n"
            + "    vec2 ndc = vec2(uv.x * 2.0 - 1.0, (1.0 - uv.y) * 2.0 - 1.0);\n"
            + "    float tanHalfFov = 0.52;\n"
            + "    vec3 dir = normalize(vec3(ndc.x * u_aspect * tanHalfFov, ndc.y * tanHalfFov, -1.0));\n"
            + "    float cp = cos(u_pitch), sp = sin(u_pitch);\n"
            + "    vec3 p = vec3(dir.x, dir.y * cp - dir.z * sp, dir.y * sp + dir.z * cp);\n"
            + "    float cy = cos(u_yaw), sy = sin(u_yaw);\n"
            + "    vec3 w = vec3(p.x * cy + p.z * sy, p.y, -p.x * sy + p.z * cy);\n"
            + "    float u = atan(w.z, w.x) / 6.28318530718 + 0.5;\n"
            + "    float v = clamp(0.5 - asin(clamp(w.y, -0.999, 0.999)) / 3.14159265359, 0.002, 0.998);\n"
            + "    vec3 col = texture2D(u_tex, vec2(u, v)).rgb;\n"
            + "    // Menu.svg base tint: #031416 at 0.32 opacity\n"
            + "    col = mix(col, vec3(3.0, 20.0, 22.0) / 255.0, 0.24);\n"
            + "    // Menu.svg radial edge vignette (r=72%): 0% #011511(.18) -> 58% #001412(.04) -> 100% #061514(.42)\n"
            + "    float vr = clamp(length(uv - vec2(0.5, 0.5)) / 0.72, 0.0, 1.0);\n"
            + "    vec3 vCol;\n"
            + "    float vAlpha;\n"
            + "    if (vr < 0.58) {\n"
            + "        float k = vr / 0.58;\n"
            + "        vCol = mix(vec3(1.0, 21.0, 17.0) / 255.0, vec3(0.0, 20.0, 18.0) / 255.0, k);\n"
            + "        vAlpha = mix(0.14, 0.04, k);\n"
            + "    } else {\n"
            + "        float k = (vr - 0.58) / 0.42;\n"
            + "        vCol = mix(vec3(0.0, 20.0, 18.0) / 255.0, vec3(6.0, 21.0, 20.0) / 255.0, k);\n"
            + "        vAlpha = mix(0.04, 0.40, k);\n"
            + "    }\n"
            + "    col = mix(col, vCol, vAlpha);\n"
            + "    // Menu.svg center elliptical shade: cx=960/1920, cy=474/1080, rx=436/1920, ry=425/1080\n"
            + "    vec2 e = (uv - vec2(0.5, 474.0 / 1080.0)) / vec2(436.0 / 1920.0, 425.0 / 1080.0);\n"
            + "    float er = clamp(length(e), 0.0, 1.0);\n"
            + "    float shadeAlpha = (1.0 - er) * (1.0 - er) * 0.40;\n"
            + "    col = mix(col, vec3(0.0, 19.0 / 255.0, 10.0 / 255.0), shadeAlpha);\n"
            + "    gl_FragColor = vec4(col, 1.0);\n"
            + "}\n";

    private static final long START_MS = System.currentTimeMillis();

    private static boolean shaderChecked;
    private static int programId;
    private static int uTex;
    private static int uAspect;
    private static int uYaw;
    private static int uPitch;

    private PanoramaRenderer() {
    }

    public static void render(float width, float height, float mouseOffsetXNorm, float mouseOffsetYNorm) {
        if (width <= 0.0f || height <= 0.0f) {
            return;
        }
        ClaraTextureManager.TextureEntry tex = ClaraTextureManager.get(PANORAMA_PATH);
        if (tex == null) {
            Render2D.drawRect(0.0f, 0.0f, width, height, 0xFF041411);
            return;
        }

        ensureShader();
        if (programId == 0) {
            ClaraTextureManager.drawTextureCover(PANORAMA_PATH, 0.0f, 0.0f, width, height,
                    mouseOffsetXNorm * 0.3f, mouseOffsetYNorm * 0.2f, 0xFFFFFFFF);
            Render2D.drawRect(0.0f, 0.0f, width, height, 0x45031416);
            return;
        }

        double elapsedSec = (System.currentTimeMillis() - START_MS) / 1000.0;
        float yaw = START_YAW + (float) ((elapsedSec / 90.0) * (Math.PI * 2.0)) + mouseOffsetXNorm * 0.08f;
        float pitch = BASE_PITCH - mouseOffsetYNorm * 0.04f;

        if (Render2D.isBatchActive()) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            Render2D.setTexture2DState(true);
            Render2D.setBlendState(false);
            Render2D.setAlphaTestState(false);
            Render2D.bindTexture2DState(tex.id);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            Render2D.useProgramState(programId);
            GL20.glUniform1i(uTex, 0);
            GL20.glUniform1f(uAspect, width / height);
            GL20.glUniform1f(uYaw, yaw);
            GL20.glUniform1f(uPitch, pitch);

            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0f, 0.0f);
            GL11.glVertex2f(0.0f, 0.0f);
            GL11.glTexCoord2f(0.0f, 1.0f);
            GL11.glVertex2f(0.0f, height);
            GL11.glTexCoord2f(1.0f, 1.0f);
            GL11.glVertex2f(width, height);
            GL11.glTexCoord2f(1.0f, 0.0f);
            GL11.glVertex2f(width, 0.0f);
            GL11.glEnd();
            Render2D.setBlendState(true);
            return;
        }

        boolean prevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        int prevProg = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevBound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex.id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        GL20.glUseProgram(programId);
        GL20.glUniform1i(uTex, 0);
        GL20.glUniform1f(uAspect, width / height);
        GL20.glUniform1f(uYaw, yaw);
        GL20.glUniform1f(uPitch, pitch);

        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0f, 0.0f);
        GL11.glVertex2f(0.0f, 0.0f);
        GL11.glTexCoord2f(0.0f, 1.0f);
        GL11.glVertex2f(0.0f, height);
        GL11.glTexCoord2f(1.0f, 1.0f);
        GL11.glVertex2f(width, height);
        GL11.glTexCoord2f(1.0f, 0.0f);
        GL11.glVertex2f(width, 0.0f);
        GL11.glEnd();

        GL20.glUseProgram(prevProg);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBound);
        if (prevBlend) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
        if (prevAlpha) GL11.glEnable(GL11.GL_ALPHA_TEST); else GL11.glDisable(GL11.GL_ALPHA_TEST);
        if (!prevTex) GL11.glDisable(GL11.GL_TEXTURE_2D);
    }

    private static void ensureShader() {
        if (shaderChecked) {
            return;
        }
        shaderChecked = true;
        int vs = 0;
        int fs = 0;
        try {
            vs = compile(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
            if (vs == 0 || fs == 0) {
                return;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                System.err.println("[ClaraGL] Panorama shader link failed: " + GL20.glGetProgramInfoLog(prog, 1024));
                GL20.glDeleteProgram(prog);
                return;
            }
            programId = prog;
            uTex = GL20.glGetUniformLocation(prog, "u_tex");
            uAspect = GL20.glGetUniformLocation(prog, "u_aspect");
            uYaw = GL20.glGetUniformLocation(prog, "u_yaw");
            uPitch = GL20.glGetUniformLocation(prog, "u_pitch");
        } catch (Throwable t) {
            programId = 0;
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    private static int compile(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            System.err.println("[ClaraGL] Panorama shader compile error: " + GL20.glGetShaderInfoLog(id, 1024));
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }
}
