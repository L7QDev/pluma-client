package clara.client.render;

import org.lwjgl.opengl.GL11;

/**
 * Crisp anti-aliased OpenGL vector icons matching the Clara Client Lucide-inspired desktop UI.
 * All icons operate cleanly in physical framebuffer pixels and restore exact GL11 state.
 */
public final class ClaraIcons {
    private ClaraIcons() {
    }

    private static boolean unbatchedPrevTex;
    private static boolean unbatchedPrevBlend;
    private static boolean unbatchedPrevAlpha;
    private static boolean unbatchedPrevSmooth;
    private static boolean strokeBatched;

    private static void beginStroke(float lineWidth, int argb) {
        if (Render2D.isBatchActive()) {
            strokeBatched = true;
            Render2D.useProgramState(0);
            Render2D.setBlendState(true);
            Render2D.setTexture2DState(false);
            Render2D.setAlphaTestState(false);
            Render2D.setLineSmoothState(true);
        } else {
            strokeBatched = false;
            unbatchedPrevTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            unbatchedPrevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            unbatchedPrevAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
            unbatchedPrevSmooth = GL11.glIsEnabled(GL11.GL_LINE_SMOOTH);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glHint(GL11.GL_LINE_SMOOTH_HINT, GL11.GL_NICEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
        GL11.glLineWidth(Math.max(1.25f, lineWidth));
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        GL11.glColor4f(r, g, b, a);
    }

    private static void endStroke() {
        if (strokeBatched) {
            Render2D.setLineSmoothState(false);
            return;
        }
        GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
        if (!unbatchedPrevSmooth) GL11.glDisable(GL11.GL_LINE_SMOOTH);
        if (unbatchedPrevTex) GL11.glEnable(GL11.GL_TEXTURE_2D);
        if (!unbatchedPrevBlend) GL11.glDisable(GL11.GL_BLEND);
        if (unbatchedPrevAlpha) GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    // Legacy wrapper name kept internally zero-alloc via static singleton
    private static final class StrokeState {
        private static final StrokeState SINGLETON = new StrokeState();

        static StrokeState open(float lineWidth, int argb) {
            beginStroke(lineWidth, argb);
            return SINGLETON;
        }

        void end() {
            endStroke();
        }
    }

    private static void circle(float cx, float cy, float r, int segs) {
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < segs; i++) {
            double ang = (i / (double) segs) * Math.PI * 2.0;
            GL11.glVertex2f(cx + (float) Math.cos(ang) * r, cy + (float) Math.sin(ang) * r);
        }
        GL11.glEnd();
    }

    private static void arc(float cx, float cy, float r, double startDeg, double endDeg, int segs) {
        GL11.glBegin(GL11.GL_LINE_STRIP);
        for (int i = 0; i <= segs; i++) {
            double deg = startDeg + (endDeg - startDeg) * (i / (double) segs);
            double rad = Math.toRadians(deg);
            GL11.glVertex2f(cx + (float) Math.cos(rad) * r, cy + (float) Math.sin(rad) * r);
        }
        GL11.glEnd();
    }

    private static void rectOutline(float x, float y, float w, float h) {
        GL11.glBegin(GL11.GL_LINE_LOOP);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + w, y);
        GL11.glVertex2f(x + w, y + h);
        GL11.glVertex2f(x, y + h);
        GL11.glEnd();
    }

    /** 2x2 rounded-module grid icon for Mods navigation. */
    public static void drawNavMods(float cx, float cy, float size, int argb) {
        float half = size * 0.42f;
        float gap = size * 0.12f;
        float cell = half - gap * 0.5f;
        float stroke = Math.max(1.25f, size * 0.09f);
        float r = Math.max(1.5f, cell * 0.28f);
        Render2D.drawRoundedRectBorderPx(cx - half, cy - half, cell, cell, r, stroke, 0x00000000, argb);
        Render2D.drawRoundedRectBorderPx(cx + gap * 0.5f, cy - half, cell, cell, r, stroke, 0x00000000, argb);
        Render2D.drawRoundedRectBorderPx(cx - half, cy + gap * 0.5f, cell, cell, r, stroke, 0x00000000, argb);
        Render2D.drawRoundedRectBorderPx(cx + gap * 0.5f, cy + gap * 0.5f, cell, cell, r, stroke, 0x00000000, argb);
    }

    /** Shirt / cape silhouette matching Clara.exe Cosmetics nav icon. */
    public static void drawNavCosmetics(float cx, float cy, float size, int argb) {
        float u = size / 24.0f;
        float ox = cx - size * 0.5f;
        float oy = cy - size * 0.5f;
        StrokeState st = StrokeState.open(1.75f * u, argb);
        try {
            GL11.glBegin(GL11.GL_LINE_LOOP);
            GL11.glVertex2f(ox + 9.0f * u, oy + 3.2f * u);
            GL11.glVertex2f(ox + 12.0f * u, oy + 5.6f * u);
            GL11.glVertex2f(ox + 15.0f * u, oy + 3.2f * u);
            GL11.glVertex2f(ox + 20.5f * u, oy + 5.2f * u);
            GL11.glVertex2f(ox + 21.5f * u, oy + 10.2f * u);
            GL11.glVertex2f(ox + 17.8f * u, oy + 10.6f * u);
            GL11.glVertex2f(ox + 17.8f * u, oy + 20.8f * u);
            GL11.glVertex2f(ox + 6.2f * u, oy + 20.8f * u);
            GL11.glVertex2f(ox + 6.2f * u, oy + 10.6f * u);
            GL11.glVertex2f(ox + 2.5f * u, oy + 10.2f * u);
            GL11.glVertex2f(ox + 3.5f * u, oy + 5.2f * u);
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** Folder / layers icon for Profiles navigation. */
    public static void drawNavProfiles(float cx, float cy, float size, int argb) {
        float u = size / 24.0f;
        float ox = cx - size * 0.5f;
        float oy = cy - size * 0.5f;
        StrokeState st = StrokeState.open(1.75f * u, argb);
        try {
            GL11.glBegin(GL11.GL_LINE_LOOP);
            GL11.glVertex2f(ox + 3.0f * u, oy + 6.0f * u);
            GL11.glVertex2f(ox + 9.2f * u, oy + 6.0f * u);
            GL11.glVertex2f(ox + 11.4f * u, oy + 8.5f * u);
            GL11.glVertex2f(ox + 21.0f * u, oy + 8.5f * u);
            GL11.glVertex2f(ox + 21.0f * u, oy + 19.0f * u);
            GL11.glVertex2f(ox + 3.0f * u, oy + 19.0f * u);
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** HUD layout frame icon (screen with anchored corner widgets). */
    public static void drawNavHud(float cx, float cy, float size, int argb) {
        float u = size / 24.0f;
        float ox = cx - size * 0.5f;
        float oy = cy - size * 0.5f;
        float stroke = Math.max(1.25f, 1.75f * u);
        Render2D.drawRoundedRectBorderPx(ox + 2.5f * u, oy + 4.0f * u, 19.0f * u, 16.0f * u, 3.0f * u, stroke, 0x00000000, argb);
        Render2D.drawRoundedRectPx(ox + 5.5f * u, oy + 7.0f * u, 5.5f * u, 3.0f * u, 1.0f * u, argb);
        Render2D.drawRoundedRectPx(ox + 13.0f * u, oy + 13.5f * u, 5.5f * u, 3.5f * u, 1.0f * u, argb);
    }

    /** Sliders icon matching Clara.exe Settings icon. */
    public static void drawNavSettings(float cx, float cy, float size, int argb) {
        float u = size / 24.0f;
        float ox = cx - size * 0.5f;
        float oy = cy - size * 0.5f;
        StrokeState st = StrokeState.open(1.8f * u, argb);
        try {
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2f(ox + 3.0f * u, oy + 7.5f * u);
            GL11.glVertex2f(ox + 11.5f * u, oy + 7.5f * u);
            GL11.glVertex2f(ox + 16.5f * u, oy + 7.5f * u);
            GL11.glVertex2f(ox + 21.0f * u, oy + 7.5f * u);

            GL11.glVertex2f(ox + 3.0f * u, oy + 16.5f * u);
            GL11.glVertex2f(ox + 7.5f * u, oy + 16.5f * u);
            GL11.glVertex2f(ox + 12.5f * u, oy + 16.5f * u);
            GL11.glVertex2f(ox + 21.0f * u, oy + 16.5f * u);
            GL11.glEnd();
            circle(ox + 14.0f * u, oy + 7.5f * u, 2.4f * u, 18);
            circle(ox + 10.0f * u, oy + 16.5f * u, 2.4f * u, 18);
        } finally {
            st.end();
        }
    }

    /** Crisp 8-tooth settings gear icon. */
    public static void drawGear(float cx, float cy, float radius, int argb) {
        StrokeState st = StrokeState.open(Math.max(1.3f, radius * 0.22f), argb);
        try {
            circle(cx, cy, radius * 0.34f, 18);
            circle(cx, cy, radius * 0.68f, 24);
            GL11.glBegin(GL11.GL_LINES);
            for (int i = 0; i < 8; i++) {
                double ang = (i / 8.0) * Math.PI * 2.0;
                float cos = (float) Math.cos(ang);
                float sin = (float) Math.sin(ang);
                GL11.glVertex2f(cx + cos * (radius * 0.66f), cy + sin * (radius * 0.66f));
                GL11.glVertex2f(cx + cos * radius, cy + sin * radius);
            }
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** Magnifying glass icon for search bar. */
    public static void drawSearch(float cx, float cy, float radius, int argb) {
        StrokeState st = StrokeState.open(Math.max(1.3f, radius * 0.24f), argb);
        try {
            float lensR = radius * 0.64f;
            float lcx = cx - radius * 0.16f;
            float lcy = cy - radius * 0.16f;
            circle(lcx, lcy, lensR, 22);
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2f(lcx + lensR * 0.72f, lcy + lensR * 0.72f);
            GL11.glVertex2f(cx + radius * 0.88f, cy + radius * 0.88f);
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** Circular counter-clockwise reset arrow icon. */
    public static void drawReset(float cx, float cy, float radius, int argb) {
        StrokeState st = StrokeState.open(Math.max(1.3f, radius * 0.24f), argb);
        try {
            arc(cx, cy, radius * 0.78f, -155.0, 125.0, 22);
            float ax = cx + (float) Math.cos(Math.toRadians(-155.0)) * (radius * 0.78f);
            float ay = cy + (float) Math.sin(Math.toRadians(-155.0)) * (radius * 0.78f);
            GL11.glBegin(GL11.GL_LINE_STRIP);
            GL11.glVertex2f(ax - radius * 0.10f, ay - radius * 0.42f);
            GL11.glVertex2f(ax, ay);
            GL11.glVertex2f(ax + radius * 0.42f, ay - radius * 0.04f);
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** Crisp centered close X icon. */
    public static void drawClose(float cx, float cy, float halfSize, int argb) {
        StrokeState st = StrokeState.open(Math.max(1.4f, halfSize * 0.30f), argb);
        try {
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2f(cx - halfSize, cy - halfSize);
            GL11.glVertex2f(cx + halfSize, cy + halfSize);
            GL11.glVertex2f(cx + halfSize, cy - halfSize);
            GL11.glVertex2f(cx - halfSize, cy + halfSize);
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** Crisp left arrow icon for back button. */
    public static void drawArrowLeft(float cx, float cy, float halfSize, int argb) {
        StrokeState st = StrokeState.open(Math.max(1.4f, halfSize * 0.28f), argb);
        try {
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2f(cx + halfSize, cy);
            GL11.glVertex2f(cx - halfSize, cy);
            GL11.glEnd();
            GL11.glBegin(GL11.GL_LINE_STRIP);
            GL11.glVertex2f(cx - halfSize * 0.15f, cy - halfSize * 0.78f);
            GL11.glVertex2f(cx - halfSize, cy);
            GL11.glVertex2f(cx - halfSize * 0.15f, cy + halfSize * 0.78f);
            GL11.glEnd();
        } finally {
            st.end();
        }
    }

    /** Dedicated vector glyph per native Clara Client module. */
    public static void drawModuleIcon(String moduleId, float cx, float cy, float size, int argb) {
        float u = size / 24.0f;
        float ox = cx - size * 0.5f;
        float oy = cy - size * 0.5f;

        if ("fps".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.8f * u, argb);
            try {
                arc(cx, cy + 2.0f * u, 8.2f * u, -195.0, 15.0, 22);
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx, cy + 2.0f * u);
                GL11.glVertex2f(cx + 4.8f * u, cy - 3.6f * u);
                GL11.glEnd();
                circle(cx, cy + 2.0f * u, 1.5f * u, 12);
            } finally {
                st.end();
            }
            return;
        }

        if ("cps".equals(moduleId)) {
            float stroke = Math.max(1.25f, 1.75f * u);
            Render2D.drawRoundedRectBorderPx(cx - 5.5f * u, cy - 8.5f * u, 11.0f * u, 17.0f * u, 5.5f * u, stroke, 0x00000000, argb);
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx, cy - 8.0f * u);
                GL11.glVertex2f(cx, cy - 1.5f * u);
                GL11.glVertex2f(cx - 5.2f * u, cy - 1.5f * u);
                GL11.glVertex2f(cx + 5.2f * u, cy - 1.5f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("toggle_sprint".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.85f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_STRIP);
                GL11.glVertex2f(ox + 13.8f * u, oy + 2.8f * u);
                GL11.glVertex2f(ox + 5.6f * u, oy + 13.0f * u);
                GL11.glVertex2f(ox + 11.6f * u, oy + 13.0f * u);
                GL11.glVertex2f(ox + 10.2f * u, oy + 21.2f * u);
                GL11.glVertex2f(ox + 18.4f * u, oy + 11.0f * u);
                GL11.glVertex2f(ox + 12.4f * u, oy + 11.0f * u);
                GL11.glVertex2f(ox + 13.8f * u, oy + 2.8f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("keystrokes".equals(moduleId)) {
            float stroke = Math.max(1.2f, 1.5f * u);
            float k = 5.4f * u;
            float g = 1.6f * u;
            Render2D.drawRoundedRectBorderPx(cx - k * 0.5f, cy - k - g * 0.5f, k, k, 1.5f * u, stroke, 0x00000000, argb);
            Render2D.drawRoundedRectBorderPx(cx - k * 1.5f - g, cy + g * 0.5f, k, k, 1.5f * u, stroke, 0x00000000, argb);
            Render2D.drawRoundedRectBorderPx(cx - k * 0.5f, cy + g * 0.5f, k, k, 1.5f * u, stroke, 0x00000000, argb);
            Render2D.drawRoundedRectBorderPx(cx + k * 0.5f + g, cy + g * 0.5f, k, k, 1.5f * u, stroke, 0x00000000, argb);
            return;
        }

        if ("coords".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                circle(cx, cy, 8.2f * u, 26);
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2f(cx + 3.8f * u, cy - 3.8f * u);
                GL11.glVertex2f(cx + 1.1f * u, cy + 1.1f * u);
                GL11.glVertex2f(cx - 3.8f * u, cy + 3.8f * u);
                GL11.glVertex2f(cx - 1.1f * u, cy - 1.1f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("ping".equals(moduleId)) {
            float bw = 2.6f * u;
            float bg = 2.0f * u;
            float startX = cx - (bw * 4.0f + bg * 3.0f) * 0.5f;
            float baseY = cy + 7.2f * u;
            float[] hs = {4.2f * u, 7.6f * u, 11.2f * u, 14.6f * u};
            for (int i = 0; i < 4; i++) {
                Render2D.drawRoundedRectPx(startX + i * (bw + bg), baseY - hs[i], bw, hs[i], 1.0f * u, argb);
            }
            return;
        }

        if ("server_ip".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                float r = 8.2f * u;
                circle(cx, cy, r, 26);
                GL11.glBegin(GL11.GL_LINE_LOOP);
                for (int i = 0; i < 26; i++) {
                    double ang = (i / 26.0) * Math.PI * 2.0;
                    GL11.glVertex2f(cx + (float) Math.cos(ang) * (r * 0.45f), cy + (float) Math.sin(ang) * r);
                }
                GL11.glEnd();
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx - r, cy);
                GL11.glVertex2f(cx + r, cy);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("zoom".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.8f * u, argb);
            try {
                float lcx = cx - 1.6f * u;
                float lcy = cy - 1.6f * u;
                float lr = 6.2f * u;
                circle(lcx, lcy, lr, 24);
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(lcx + lr * 0.72f, lcy + lr * 0.72f);
                GL11.glVertex2f(cx + 8.0f * u, cy + 8.0f * u);
                GL11.glVertex2f(lcx - 2.6f * u, lcy);
                GL11.glVertex2f(lcx + 2.6f * u, lcy);
                GL11.glVertex2f(lcx, lcy - 2.6f * u);
                GL11.glVertex2f(lcx, lcy + 2.6f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("freelook".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_STRIP);
                for (int i = 0; i <= 16; i++) {
                    float t = i / 16.0f;
                    float px = cx - 8.8f * u + t * 17.6f * u;
                    float py = cy - (float) Math.sin(t * Math.PI) * 5.6f * u;
                    GL11.glVertex2f(px, py);
                }
                GL11.glEnd();
                GL11.glBegin(GL11.GL_LINE_STRIP);
                for (int i = 0; i <= 16; i++) {
                    float t = i / 16.0f;
                    float px = cx - 8.8f * u + t * 17.6f * u;
                    float py = cy + (float) Math.sin(t * Math.PI) * 5.6f * u;
                    GL11.glVertex2f(px, py);
                }
                GL11.glEnd();
                circle(cx, cy, 2.7f * u, 18);
            } finally {
                st.end();
            }
            return;
        }

        if ("color_saturation".equals(moduleId)) {
            // Color droplet / contrast circle
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                circle(cx, cy, 8.0f * u, 26);
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx, cy - 8.0f * u);
                GL11.glVertex2f(cx, cy + 8.0f * u);
                GL11.glVertex2f(cx, cy - 4.0f * u);
                GL11.glVertex2f(cx + 6.5f * u, cy - 4.0f * u);
                GL11.glVertex2f(cx, cy);
                GL11.glVertex2f(cx + 7.8f * u, cy);
                GL11.glVertex2f(cx, cy + 4.0f * u);
                GL11.glVertex2f(cx + 6.5f * u, cy + 4.0f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("fullbright".equals(moduleId) || "time_changer".equals(moduleId)) {
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                circle(cx, cy, 4.0f * u, 20);
                GL11.glBegin(GL11.GL_LINES);
                for (int i = 0; i < 8; i++) {
                    double ang = (i / 8.0) * Math.PI * 2.0;
                    float cos = (float) Math.cos(ang);
                    float sin = (float) Math.sin(ang);
                    GL11.glVertex2f(cx + cos * 6.0f * u, cy + sin * 6.0f * u);
                    GL11.glVertex2f(cx + cos * 8.6f * u, cy + sin * 8.6f * u);
                }
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("armor_status".equals(moduleId) || "nick_hider".equals(moduleId)) {
            // Shield icon
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2f(cx, oy + 3.0f * u);
                GL11.glVertex2f(ox + 19.5f * u, oy + 6.2f * u);
                GL11.glVertex2f(ox + 18.8f * u, oy + 13.8f * u);
                GL11.glVertex2f(cx, oy + 21.0f * u);
                GL11.glVertex2f(ox + 5.2f * u, oy + 13.8f * u);
                GL11.glVertex2f(ox + 4.5f * u, oy + 6.2f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("potion_effects".equals(moduleId) || "saturation".equals(moduleId)) {
            // Potion flask icon
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2f(cx - 2.4f * u, oy + 4.0f * u);
                GL11.glVertex2f(cx + 2.4f * u, oy + 4.0f * u);
                GL11.glVertex2f(cx + 2.4f * u, oy + 8.5f * u);
                GL11.glVertex2f(cx + 7.2f * u, oy + 17.5f * u);
                GL11.glVertex2f(cx + 5.8f * u, oy + 20.2f * u);
                GL11.glVertex2f(cx - 5.8f * u, oy + 20.2f * u);
                GL11.glVertex2f(cx - 7.2f * u, oy + 17.5f * u);
                GL11.glVertex2f(cx - 2.4f * u, oy + 8.5f * u);
                GL11.glEnd();
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx - 4.0f * u, oy + 4.0f * u);
                GL11.glVertex2f(cx + 4.0f * u, oy + 4.0f * u);
                GL11.glVertex2f(cx - 4.5f * u, oy + 15.0f * u);
                GL11.glVertex2f(cx + 4.5f * u, oy + 15.0f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("clock".equals(moduleId) || "stopwatch".equals(moduleId) || "playtime".equals(moduleId) || "day_counter".equals(moduleId)) {
            // Clock dial icon
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                circle(cx, cy, 8.2f * u, 26);
                GL11.glBegin(GL11.GL_LINE_STRIP);
                GL11.glVertex2f(cx, cy - 5.0f * u);
                GL11.glVertex2f(cx, cy);
                GL11.glVertex2f(cx + 4.2f * u, cy + 2.4f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("direction_hud".equals(moduleId)) {
            // Horizontal compass bar with center chevron
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 3.0f * u, cy + 2.0f * u);
                GL11.glVertex2f(ox + 21.0f * u, cy + 2.0f * u);
                GL11.glVertex2f(ox + 5.5f * u, cy - 1.5f * u);
                GL11.glVertex2f(ox + 5.5f * u, cy + 2.0f * u);
                GL11.glVertex2f(ox + 18.5f * u, cy - 1.5f * u);
                GL11.glVertex2f(ox + 18.5f * u, cy + 2.0f * u);
                GL11.glEnd();
                GL11.glBegin(GL11.GL_LINE_STRIP);
                GL11.glVertex2f(cx - 3.2f * u, cy - 5.2f * u);
                GL11.glVertex2f(cx, cy - 1.5f * u);
                GL11.glVertex2f(cx + 3.2f * u, cy - 5.2f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("custom_crosshair".equals(moduleId) || "reach_display".equals(moduleId) || "fov_modifier".equals(moduleId)) {
            // Precision target reticle
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                circle(cx, cy, 6.2f * u, 24);
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx - 9.0f * u, cy);
                GL11.glVertex2f(cx - 3.5f * u, cy);
                GL11.glVertex2f(cx + 3.5f * u, cy);
                GL11.glVertex2f(cx + 9.0f * u, cy);
                GL11.glVertex2f(cx, cy - 9.0f * u);
                GL11.glVertex2f(cx, cy - 3.5f * u);
                GL11.glVertex2f(cx, cy + 3.5f * u);
                GL11.glVertex2f(cx, cy + 9.0f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("combo_counter".equals(moduleId) || "old_visuals".equals(moduleId) || "hit_color".equals(moduleId)) {
            // Crossed PvP sword slash
            StrokeState st = StrokeState.open(1.85f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 5.0f * u, oy + 19.0f * u);
                GL11.glVertex2f(ox + 19.0f * u, oy + 5.0f * u);
                GL11.glVertex2f(ox + 6.5f * u, oy + 13.5f * u);
                GL11.glVertex2f(ox + 10.5f * u, oy + 17.5f * u);
                GL11.glVertex2f(ox + 14.5f * u, oy + 5.0f * u);
                GL11.glVertex2f(ox + 19.0f * u, oy + 5.0f * u);
                GL11.glVertex2f(ox + 19.0f * u, oy + 5.0f * u);
                GL11.glVertex2f(ox + 19.0f * u, oy + 9.5f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("block_outline".equals(moduleId) || "pack_display".equals(moduleId) || "item_counter".equals(moduleId)) {
            // Isometric 3D block cube
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2f(cx, oy + 3.5f * u);
                GL11.glVertex2f(ox + 19.8f * u, oy + 7.8f * u);
                GL11.glVertex2f(ox + 19.8f * u, oy + 16.2f * u);
                GL11.glVertex2f(cx, oy + 20.5f * u);
                GL11.glVertex2f(ox + 4.2f * u, oy + 16.2f * u);
                GL11.glVertex2f(ox + 4.2f * u, oy + 7.8f * u);
                GL11.glEnd();
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 4.2f * u, oy + 7.8f * u);
                GL11.glVertex2f(cx, oy + 12.0f * u);
                GL11.glVertex2f(ox + 19.8f * u, oy + 7.8f * u);
                GL11.glVertex2f(cx, oy + 12.0f * u);
                GL11.glVertex2f(cx, oy + 12.0f * u);
                GL11.glVertex2f(cx, oy + 20.5f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("low_fire".equals(moduleId) || "damage_tint".equals(moduleId)) {
            // Flame silhouette
            StrokeState st = StrokeState.open(1.8f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2f(cx, oy + 3.5f * u);
                GL11.glVertex2f(cx + 5.8f * u, oy + 11.2f * u);
                GL11.glVertex2f(cx + 5.4f * u, oy + 16.8f * u);
                GL11.glVertex2f(cx, oy + 20.5f * u);
                GL11.glVertex2f(cx - 5.4f * u, oy + 16.8f * u);
                GL11.glVertex2f(cx - 5.8f * u, oy + 11.2f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("weather_changer".equals(moduleId) || "fog_control".equals(moduleId)) {
            // Cloud & mist waves
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_STRIP);
                GL11.glVertex2f(ox + 5.5f * u, cy + 2.5f * u);
                GL11.glVertex2f(ox + 18.5f * u, cy + 2.5f * u);
                GL11.glVertex2f(ox + 20.0f * u, cy - 0.5f * u);
                GL11.glVertex2f(ox + 16.5f * u, cy - 3.0f * u);
                GL11.glVertex2f(ox + 13.0f * u, cy - 5.8f * u);
                GL11.glVertex2f(ox + 8.5f * u, cy - 3.6f * u);
                GL11.glVertex2f(ox + 4.5f * u, cy - 0.5f * u);
                GL11.glVertex2f(ox + 5.5f * u, cy + 2.5f * u);
                GL11.glEnd();
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 6.0f * u, cy + 6.2f * u);
                GL11.glVertex2f(ox + 18.0f * u, cy + 6.2f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("auto_text".equals(moduleId) || "chat".equals(moduleId)) {
            // Chat speech bubble
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2f(ox + 4.0f * u, oy + 5.0f * u);
                GL11.glVertex2f(ox + 20.0f * u, oy + 5.0f * u);
                GL11.glVertex2f(ox + 20.0f * u, oy + 16.0f * u);
                GL11.glVertex2f(ox + 10.0f * u, oy + 16.0f * u);
                GL11.glVertex2f(ox + 5.5f * u, oy + 20.0f * u);
                GL11.glVertex2f(ox + 6.5f * u, oy + 16.0f * u);
                GL11.glVertex2f(ox + 4.0f * u, oy + 16.0f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("tab_list".equals(moduleId)) {
            // Player Tab List rows with avatar square + ping dots
            float stroke = Math.max(1.25f, 1.65f * u);
            Render2D.drawRoundedRectBorderPx(ox + 3.0f * u, oy + 4.5f * u, 18.0f * u, 15.0f * u, 2.5f * u, stroke, 0x00000000, argb);
            Render2D.drawRoundedRectPx(ox + 5.4f * u, oy + 7.2f * u, 2.8f * u, 2.8f * u, 0.7f * u, argb);
            Render2D.drawRoundedRectPx(ox + 5.4f * u, oy + 13.0f * u, 2.8f * u, 2.8f * u, 0.7f * u, argb);
            StrokeState st = StrokeState.open(1.55f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 9.8f * u, oy + 8.6f * u);
                GL11.glVertex2f(ox + 18.6f * u, oy + 8.6f * u);
                GL11.glVertex2f(ox + 9.8f * u, oy + 14.4f * u);
                GL11.glVertex2f(ox + 18.6f * u, oy + 14.4f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("bossbar".equals(moduleId)) {
            // Horizontal boss health bar with crown/notch
            float stroke = Math.max(1.25f, 1.7f * u);
            Render2D.drawRoundedRectBorderPx(ox + 3.0f * u, oy + 12.5f * u, 18.0f * u, 5.2f * u, 2.5f * u, stroke, 0x00000000, argb);
            Render2D.drawRoundedRectPx(ox + 4.4f * u, oy + 13.9f * u, 11.5f * u, 2.4f * u, 1.2f * u, argb);
            StrokeState st = StrokeState.open(1.65f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 7.0f * u, oy + 8.5f * u);
                GL11.glVertex2f(ox + 17.0f * u, oy + 8.5f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("scoreboard".equals(moduleId)) {
            // Sidebar scoreboard table icon
            float stroke = Math.max(1.25f, 1.65f * u);
            Render2D.drawRoundedRectBorderPx(ox + 4.0f * u, oy + 3.5f * u, 16.0f * u, 17.0f * u, 2.5f * u, stroke, 0x00000000, argb);
            StrokeState st = StrokeState.open(1.55f * u, argb);
            try {
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(ox + 4.5f * u, oy + 8.2f * u);
                GL11.glVertex2f(ox + 19.5f * u, oy + 8.2f * u);
                GL11.glVertex2f(ox + 7.0f * u, oy + 12.2f * u);
                GL11.glVertex2f(ox + 17.0f * u, oy + 12.2f * u);
                GL11.glVertex2f(ox + 7.0f * u, oy + 16.2f * u);
                GL11.glVertex2f(ox + 15.0f * u, oy + 16.2f * u);
                GL11.glEnd();
            } finally {
                st.end();
            }
            return;
        }

        if ("snaplook".equals(moduleId) || "hurt_cam".equals(moduleId)) {
            // Camera frame icon
            float stroke = Math.max(1.25f, 1.75f * u);
            Render2D.drawRoundedRectBorderPx(ox + 3.5f * u, oy + 6.5f * u, 17.0f * u, 12.0f * u, 2.5f * u, stroke, 0x00000000, argb);
            StrokeState st = StrokeState.open(1.75f * u, argb);
            try {
                circle(cx, cy + 0.5f * u, 3.2f * u, 18);
            } finally {
                st.end();
            }
            return;
        }

        if ("discord_rpc".equals(moduleId)) {
            // Gamepad / Rich Presence headset silhouette
            float stroke = Math.max(1.25f, 1.75f * u);
            Render2D.drawRoundedRectBorderPx(ox + 3.0f * u, oy + 6.5f * u, 18.0f * u, 11.0f * u, 4.5f * u, stroke, 0x00000000, argb);
            Render2D.drawRoundedRectPx(ox + 7.4f * u, oy + 10.6f * u, 2.4f * u, 2.4f * u, 1.2f * u, argb);
            Render2D.drawRoundedRectPx(ox + 14.2f * u, oy + 10.6f * u, 2.4f * u, 2.4f * u, 1.2f * u, argb);
            return;
        }

        if ("momentum".equals(moduleId) || "unfocused_fps".equals(moduleId) || "optifine_boost".equals(moduleId)) {
            // Speedometer / rocket boost gauge
            StrokeState st = StrokeState.open(1.8f * u, argb);
            try {
                arc(cx, cy + 2.0f * u, 8.2f * u, -195.0, 15.0, 22);
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2f(cx, cy + 2.0f * u);
                GL11.glVertex2f(cx + 5.5f * u, cy - 3.2f * u);
                GL11.glEnd();
                circle(cx, cy + 2.0f * u, 1.5f * u, 12);
            } finally {
                st.end();
            }
            return;
        }

        // performance_core / fallback: sleek CPU / boost diamond chip
        StrokeState st = StrokeState.open(1.75f * u, argb);
        try {
            rectOutline(cx - 5.4f * u, cy - 5.4f * u, 10.8f * u, 10.8f * u);
            GL11.glBegin(GL11.GL_LINES);
            float[] offs = {-2.6f * u, 2.6f * u};
            for (int i = 0; i < offs.length; i++) {
                float d = offs[i];
                GL11.glVertex2f(cx + d, cy - 5.4f * u);
                GL11.glVertex2f(cx + d, cy - 8.4f * u);
                GL11.glVertex2f(cx + d, cy + 5.4f * u);
                GL11.glVertex2f(cx + d, cy + 8.4f * u);
                GL11.glVertex2f(cx - 5.4f * u, cy + d);
                GL11.glVertex2f(cx - 8.4f * u, cy + d);
                GL11.glVertex2f(cx + 5.4f * u, cy + d);
                GL11.glVertex2f(cx + 8.4f * u, cy + d);
            }
            GL11.glEnd();
        } finally {
            st.end();
        }
        Render2D.drawRoundedRectPx(cx - 2.0f * u, cy - 2.0f * u, 4.0f * u, 4.0f * u, 1.0f * u, argb);
    }
}
