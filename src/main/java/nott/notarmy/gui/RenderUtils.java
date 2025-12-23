package nott.notarmy.gui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.awt.Color;
import java.io.IOException;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.*;

public class RenderUtils {

    private static int roundedProgramId = -1;
    private static boolean shaderReady = false;
    private static long startTime = System.currentTimeMillis();

    // =========================================================
    //               VERTEX SHADER (Вершинный)
    // =========================================================
    // Отвечает за координаты углов на экране
    private static final String VERTEX_SHADER = """
        #version 120
        
        void main() {
            gl_TexCoord[0] = gl_MultiTexCoord0;
            gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
        }
    """;

    // =========================================================
    //              FRAGMENT SHADER (Фрагментный)
    // =========================================================
    // Отвечает за цвет каждого пикселя, закругления и свечение
    private static final String ROUNDED_FRAGMENT_SHADER = """
        #version 120
        
        uniform vec2 u_Size;       // Размер прямоугольника
        uniform float u_Radius;    // Радиус закругления
        uniform vec4 u_Color1;     // Цвет (Верх-Лево)
        uniform vec4 u_Color2;     // Цвет (Верх-Право)
        uniform vec4 u_Color3;     // Цвет (Низ-Право)
        uniform vec4 u_Color4;     // Цвет (Низ-Лево)
        uniform float u_Softness;  // Мягкость краев (для теней)
        
        // Функция расчета расстояния до краев закругленного прямоугольника (SDF)
        float roundedBoxSDF(vec2 centerPos, vec2 size, float radius) {
            return length(max(abs(centerPos) - size + radius, 0.0)) - radius;
        }
        
        // Функция смешивания 4 цветов (Градиент)
        vec4 mix4(vec4 c1, vec4 c2, vec4 c3, vec4 c4, vec2 uv) {
            vec4 top = mix(c1, c2, uv.x);
            vec4 bottom = mix(c4, c3, uv.x);
            return mix(top, bottom, uv.y);
        }

        void main() {
            // Преобразуем координаты текстуры (0..1) в пиксели
            vec2 pos = gl_TexCoord[0].st * u_Size;
            vec2 center = u_Size * 0.5;
            
            // Вычисляем дистанцию от пикселя до края фигуры
            float dist = roundedBoxSDF(pos - center, center, u_Radius);
            
            // Сглаживание краев (Anti-Aliasing)
            // smoothstep делает переход прозрачности мягким
            float alpha = 1.0 - smoothstep(0.0, u_Softness, dist);
            
            // Вычисляем цвет в этой точке (градиент)
            vec4 color = mix4(u_Color1, u_Color2, u_Color3, u_Color4, gl_TexCoord[0].st);
            
            // Применяем прозрачность
            gl_FragColor = vec4(color.rgb, color.a * alpha);
        }
    """;

    // Инициализация шейдеров
    public static void init() {
        if (roundedProgramId != -1 || shaderReady) return;

        try {
            int vShader = createShader(VERTEX_SHADER, GL_VERTEX_SHADER);
            int fShader = createShader(ROUNDED_FRAGMENT_SHADER, GL_FRAGMENT_SHADER);

            if (vShader == -1 || fShader == -1) {
                System.err.println("[RenderUtils] GLSL shader compile failed. Using fallback renderer.");
                shaderReady = false;
                if (vShader != -1) glDeleteShader(vShader);
                if (fShader != -1) glDeleteShader(fShader);
                return;
            }

            roundedProgramId = glCreateProgram();
            glAttachShader(roundedProgramId, vShader);
            glAttachShader(roundedProgramId, fShader);
            glLinkProgram(roundedProgramId);

            int status = glGetProgrami(roundedProgramId, GL_LINK_STATUS);
            if (status == 0) {
                System.err.println("[RenderUtils] Shader Link Error: " + glGetProgramInfoLog(roundedProgramId, 1024));
                glDeleteProgram(roundedProgramId);
                roundedProgramId = -1;
                shaderReady = false;
                return;
            }

            // Шейдеры скомпилированы, удаляем исходники из памяти GPU
            glDeleteShader(vShader);
            glDeleteShader(fShader);
            shaderReady = true;

        } catch (Exception e) {
            e.printStackTrace();
            shaderReady = false;
            if (roundedProgramId != -1) {
                glDeleteProgram(roundedProgramId);
                roundedProgramId = -1;
            }
        }
    }

    private static int createShader(String src, int type) {
        int shader = glCreateShader(type);
        glShaderSource(shader, src);
        glCompileShader(shader);

        int status = glGetShaderi(shader, GL_COMPILE_STATUS);
        if (status == 0) {
            System.err.println("Shader Compile Error: " + glGetShaderInfoLog(shader, 1024));
            return -1;
        }
        return shader;
    }
// =========================================================
    //               RENDERING METHODS
    // =========================================================

    /**
     * Рисует прямоугольник с закруглением через Шейдер.
     * Это дает идеальное качество без лесенки.
     */
    public static void drawRoundedRect(GuiGraphics context, double x, double y, double w, double h, double r, int color) {
        // Вызываем универсальный метод, передавая один цвет во все углы
        // Softness 1.0f - стандартное сглаживание краев
        drawRoundedGradientRect(context, x, y, w, h, r, 1.0f, color, color, color, color);
    }

    /**
     * Рисует градиентный закругленный прямоугольник (4 цвета).
     */
    public static void drawRoundedGradientRect(GuiGraphics context, double x, double y, double w, double h, double r, float softness, int c1, int c2, int c3, int c4) {
        // Wrapper that manages standard alpha blending
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawRoundedGradientRectRaw(context, x, y, w, h, r, softness, c1, c2, c3, c4);
        RenderSystem.disableBlend();
    }

    // Raw draw: no blend state changes. Use when you want to control blending yourself.
    private static void drawRoundedGradientRectRaw(GuiGraphics context, double x, double y, double w, double h, double r, float softness, int c1, int c2, int c3, int c4) {
        // Инициализируем шейдеры при первом вызове, если еще не готовы
        if (!shaderReady && roundedProgramId == -1) init();

        if (nott.notarmy.gui.GuiShaders.ROUNDED_RECT != null) {
            RenderSystem.setShader(() -> nott.notarmy.gui.GuiShaders.ROUNDED_RECT);
            var shader = nott.notarmy.gui.GuiShaders.ROUNDED_RECT;
            // Upload uniforms
            shader.safeGetUniform("u_Size").set((float) w, (float) h);
            shader.safeGetUniform("u_Radius").set((float) r);
            float a1 = ((c1 >> 24) & 0xFF) / 255.0f; float r1 = ((c1 >> 16) & 0xFF) / 255.0f; float g1 = ((c1 >> 8) & 0xFF) / 255.0f; float b1 = (c1 & 0xFF) / 255.0f;
            float a2 = ((c2 >> 24) & 0xFF) / 255.0f; float r2 = ((c2 >> 16) & 0xFF) / 255.0f; float g2 = ((c2 >> 8) & 0xFF) / 255.0f; float b2 = (c2 & 0xFF) / 255.0f;
            float a3 = ((c3 >> 24) & 0xFF) / 255.0f; float r3 = ((c3 >> 16) & 0xFF) / 255.0f; float g3 = ((c3 >> 8) & 0xFF) / 255.0f; float b3 = (c3 & 0xFF) / 255.0f;
            float a4 = ((c4 >> 24) & 0xFF) / 255.0f; float r4 = ((c4 >> 16) & 0xFF) / 255.0f; float g4 = ((c4 >> 8) & 0xFF) / 255.0f; float b4 = (c4 & 0xFF) / 255.0f;
            shader.safeGetUniform("u_Color1").set(r1, g1, b1, a1);
            shader.safeGetUniform("u_Color2").set(r2, g2, b2, a2);
            shader.safeGetUniform("u_Color3").set(r3, g3, b3, a3);
            shader.safeGetUniform("u_Color4").set(r4, g4, b4, a4);
            shader.safeGetUniform("u_Softness").set(softness);

            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder buffer = tesselator.getBuilder();
            Matrix4f matrix = context.pose().last().pose();

            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(matrix, (float)x, (float)(y + h), 0).uv(0, 1).endVertex();
            buffer.vertex(matrix, (float)(x + w), (float)(y + h), 0).uv(1, 1).endVertex();
            buffer.vertex(matrix, (float)(x + w), (float)y, 0).uv(1, 0).endVertex();
            buffer.vertex(matrix, (float)x, (float)y, 0).uv(0, 0).endVertex();

            tesselator.end();
        } else {
            // Fallback: рисуем простой 4‑угловой градиент без текстур и шейдеров GPU.
            // Это предотвращает артефакты с атласом текстур, если GLSL не поддерживается.
            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder buffer = tesselator.getBuilder();
            Matrix4f matrix = context.pose().last().pose();

            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            // Разбираем цвета ARGB -> RGBA [0..255]
            int a1 = (c1 >> 24) & 0xFF, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = (c1) & 0xFF;
            int a2 = (c2 >> 24) & 0xFF, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = (c2) & 0xFF;
            int a3 = (c3 >> 24) & 0xFF, r3 = (c3 >> 16) & 0xFF, g3 = (c3 >> 8) & 0xFF, b3 = (c3) & 0xFF;
            int a4 = (c4 >> 24) & 0xFF, r4 = (c4 >> 16) & 0xFF, g4 = (c4 >> 8) & 0xFF, b4 = (c4) & 0xFF;

            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            // bottom-left (x, y+h) -> color4
            buffer.vertex(matrix, (float)x, (float)(y + h), 0.0f).color(r4, g4, b4, a4).endVertex();
            // bottom-right -> color3
            buffer.vertex(matrix, (float)(x + w), (float)(y + h), 0.0f).color(r3, g3, b3, a3).endVertex();
            // top-right -> color2
            buffer.vertex(matrix, (float)(x + w), (float)y, 0.0f).color(r2, g2, b2, a2).endVertex();
            // top-left -> color1
            buffer.vertex(matrix, (float)x, (float)y, 0.0f).color(r1, g1, b1, a1).endVertex();

            tesselator.end();
        }
    }

    // =========================================================
    //               GLOW & SHADOWS (Свечение)
    // =========================================================

    /**
     * Рисует свечение (Bloom).
     * Шейдер делает это, просто размывая края (Softness).
     * Это работает быстрее и выглядит лучше, чем рисование 10 слоев.
     */
    public static void drawGlow(GuiGraphics context, double x, double y, double w, double h, int radius, int color) {
        // Рисуем прямоугольник чуть больше, но с огромным сглаживанием
        // softness = radius (чем больше радиус, тем мягче тень)
        drawRoundedGradientRect(context, x - radius, y - radius, w + radius*2, h + radius*2, radius, (float)radius, color, color, color, color);
    }

    // =========================================================
    //               INTERNAL HELPERS (Связь с GPU)
    // =========================================================

    private static void setupUniforms(double w, double h, double r, float softness, int c1, int c2, int c3, int c4) {
        // Размер
        int uSize = glGetUniformLocation(roundedProgramId, "u_Size");
        glUniform2f(uSize, (float) w, (float) h);

        // Радиус
        int uRadius = glGetUniformLocation(roundedProgramId, "u_Radius");
        // Ограничиваем радиус, чтобы не сломать шейдер (не больше половины стороны)
        float maxR = (float) Math.min(w, h) / 2.0f;
        glUniform1f(uRadius, Math.min((float)r, maxR));

        // Мягкость краев (для тени/свечения)
        int uSoftness = glGetUniformLocation(roundedProgramId, "u_Softness");
        glUniform1f(uSoftness, softness);

        // Цвета (отправляем 4 цвета в шейдер)
        uploadColor(glGetUniformLocation(roundedProgramId, "u_Color1"), c1);
        uploadColor(glGetUniformLocation(roundedProgramId, "u_Color2"), c2);
        uploadColor(glGetUniformLocation(roundedProgramId, "u_Color3"), c3);
        uploadColor(glGetUniformLocation(roundedProgramId, "u_Color4"), c4);
    }

    private static void uploadColor(int uniformId, int color) {
        float a = (float)(color >> 24 & 255) / 255.0F;
        float r = (float)(color >> 16 & 255) / 255.0F;
        float g = (float)(color >> 8 & 255) / 255.0F;
        float b = (float)(color & 255) / 255.0F;
        glUniform4f(uniformId, r, g, b, a);
    }

// --- ВСТАВЬ ЧАСТЬ 3 НИЖЕ ---
// =========================================================
    //               COMPATIBILITY (Совместимость)
    // =========================================================

    // Рисует обычный прямоугольник (радиус 0) через шейдер
    public static void drawRect(GuiGraphics context, double x, double y, double w, double h, int color) {
        drawRoundedRect(context, x, y, w, h, 0, color);
    }

    // Рисует круг (радиус = половине ширины)
    public static void drawCircle(GuiGraphics context, double x, double y, double r, int color) {
        // x, y - это центр. Нам нужно левый верхний угол для прямоугольника
        drawRoundedRect(context, x - r, y - r, r * 2, r * 2, r, color);
    }

    // RAW‑вариант круга без управления blend‑состоянием
    private static void drawCircleRaw(GuiGraphics context, double x, double y, double r, int color) {
        drawRoundedGradientRectRaw(context, x - r, y - r, r * 2, r * 2, r, 1.0f, color, color, color, color);
    }

    // Геометрический круг (диск) без изменения blend-состояния — идеально круглые края
    private static void drawDiscRaw(GuiGraphics context, double cx, double cy, double radius, int color, int segments) {
        if (radius <= 0) return;
        // Адаптивное количество сегментов: больше радиус — больше сегментов
        if (segments <= 0) {
            segments = (int) Math.ceil(Math.PI * radius / 1.5);
            if (segments < 12) segments = 12;
            if (segments > 64) segments = 64;
        }

        int a = (color >> 24) & 0xFF;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        Matrix4f matrix = context.pose().last().pose();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);

        // Центр
        buffer.vertex(matrix, (float) cx, (float) cy, 0.0f).color(r, g, b, a).endVertex();

        // Окружность
        for (int i = 0; i <= segments; i++) {
            double theta = (i / (double) segments) * Math.PI * 2.0;
            double x = cx + Math.cos(theta) * radius;
            double y = cy + Math.sin(theta) * radius;
            buffer.vertex(matrix, (float) x, (float) y, 0.0f).color(r, g, b, a).endVertex();
        }

        tesselator.end();
    }

    /**
     * Рисует «размытый» (soft) круг — простой псевдо‑blur из нескольких слоев.
     * Не требует дополнительных шейдеров, использует альфа‑смешение.
     *
     * @param x центр X
     * @param y центр Y
     * @param r радиус базового круга (плотное «ядро»)
     * @param color цвет ядра в ARGB
     * @param blurRadius количество пикселей размыва от границы наружу
     */
    public static void drawBlurCircle(GuiGraphics context, double x, double y, double r, int color, int blurRadius) {
        // Ensure we render over GUI without depth fighting
        boolean depthWasEnabled = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        RenderSystem.disableDepthTest();

        // Additive blending for glow
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
        );
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        // Outer soft rings using RAW circle draw (no blend state changes inside)
        int baseA = (color >>> 24) & 0xFF;
        int rgb = color & 0xFFFFFF;
        int steps = Math.max(blurRadius, 4);
        for (int i = steps; i >= 1; i--) {
            float t = i / (float) steps;           // 0..1
            float falloff = t * t;                 // smoother falloff
            int a = (int) (baseA * 0.8f * falloff); // stronger halo
            int col = (a << 24) | rgb;
            drawDiscRaw(context, x, y, r + i, col, 0);
        }

        // Bright core with normal alpha blending
        RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
        );
        drawDiscRaw(context, x, y, r, color, 0);

        RenderSystem.disableBlend();
        if (depthWasEnabled) RenderSystem.enableDepthTest();
    }

    // Рисует красивую обводку (Wireframe)
    // Метод маски: Рисуем большой цветной квадрат, а сверху - маленький черный
    public static void drawRoundedOutline(GuiGraphics context, double x, double y, double w, double h, double r, double thickness, int color) {
        // Внешний (Цвет)
        drawRoundedRect(context, x - thickness, y - thickness, w + thickness * 2, h + thickness * 2, r, color);
        // Внутренний (Вырезаем центр цветом фона)
        // 0xFF0E0E0E - это цвет фона нашего ClickGUI. Если поменяешь фон - поменяй и тут.
        drawRoundedRect(context, x, y, w, h, r, 0xFF0E0E0E);
    }

    public static void drawOutline(GuiGraphics context, double x, double y, double w, double h, double r, int color) {
        drawRoundedOutline(context, x, y, w, h, r, 1.0, color);
    }

    public static void drawScrollbar(GuiGraphics context, double x, double y, double width, double height, int color) {
        drawRoundedRect(context, x, y, width, height, width / 2.0, color);
    }

    // Текст (стандартный майнкрафт, шейдеры тут не нужны)
    public static void drawCenteredString(GuiGraphics context, net.minecraft.client.gui.Font font, String text, double x, double y, int color) {
        context.drawString(font, text, (int)(x - font.width(text) / 2), (int)y, color, false);
    }

    // =========================================================
    //               MATH & UTILS
    // =========================================================

    public static boolean isHovered(double mx, double my, double x, double y, double w, double h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public static double lerp(double a, double b, double f) {
        return a + f * (b - a);
    }

    public static class ColorUtil {
        public static int getRainbow(float seconds, float saturation, float brightness) {
            float hue = (System.currentTimeMillis() % (int)(seconds * 1000)) / (float)(seconds * 1000);
            return Color.getHSBColor(hue, saturation, brightness).getRGB();
        }

        // Метод для получения цвета из компонентов (для совместимости)
        public static int getColor(int r, int g, int b, int a) {
            return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
        }
    }
}