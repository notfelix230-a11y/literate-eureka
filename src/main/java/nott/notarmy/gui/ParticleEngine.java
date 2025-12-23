package nott.notarmy.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

public class ParticleEngine {
    private final List<Particle> particles = new ArrayList<>();
    private boolean initialized = false;
    private int lastW = -1, lastH = -1;

    // Debug: draw particles on top and bigger to verify visibility
    public static boolean DEBUG_VISIBLE = true;

    public ParticleEngine(int count) {
        for(int i=0; i<count; i++) particles.add(new Particle());
    }

    public void render(GuiGraphics context, int width, int height, int mouseX, int mouseY) {
        // Lazy init: spawn all particles within the current viewport so they are visible immediately
        if (!initialized) {
            for (Particle p : particles) {
                p.x = Math.random() * width;
                p.y = Math.random() * height;
            }
            initialized = true;
            lastW = width; lastH = height;
        }

        // If resolution changed (window resize or scale), respawn gently in-view
        if (width != lastW || height != lastH) {
            for (Particle p : particles) {
                if (p.x > width || p.y > height) {
                    p.x = Math.random() * width;
                    p.y = Math.random() * height;
                }
            }
            lastW = width; lastH = height;
        }

        if (DEBUG_VISIBLE) {
            // Рисуем тестовую сетку из ярких размытых точек, чтобы исключить проблемы со спавном
            int cols = 8, rows = 5;
            double gx = width / (cols + 1.0);
            double gy = height / (rows + 1.0);
            for (int r = 1; r <= rows; r++) {
                for (int c = 1; c <= cols; c++) {
                    double px = c * gx;
                    double py = r * gy;
                    // сначала сплошной белый квадрат-маркер для проверки
                    RenderUtils.drawRect(context, px - 3, py - 3, 6, 6, 0xFFFFFFFF);
                    // ОПАЦИОННЫЙ ДИСК (POSITION_COLOR) ДЛЯ ПРОВЕРКИ
                    try {
                        java.lang.reflect.Method m = RenderUtils.class.getDeclaredMethod("drawDiscRaw", net.minecraft.client.gui.GuiGraphics.class, double.class, double.class, double.class, int.class, int.class);
                        m.setAccessible(true);
                        m.invoke(null, context, px, py, 6.0, 0xFFFFFFFF, 0);
                    } catch (Exception ignored) {}
                    // затем размытый круг
                    RenderUtils.drawBlurCircle(context, px, py, 10, 0xFFFFFFFF, 16);
                }
            }
            // Плюс сами частицы, но сильно крупнее
            for(Particle p : particles) {
                double dx = (mouseX - width/2.0) * 0.02;
                double dy = (mouseY - height/2.0) * 0.02;
                RenderUtils.drawBlurCircle(context, p.x + dx, p.y + dy, p.size * 5.0, 0xFFFFFFFF, 12);
            }
            // Подпись с количеством
            context.drawString(Minecraft.getInstance().font, "Particles: " + particles.size(), 6, 18, 0xFFFFFFFF, true);
            return;
        }

        for(Particle p : particles) {
            p.update(width, height);

            // Параллакс эффект (двигаются от мышки)
            double dx = (mouseX - width/2.0) * 0.02;
            double dy = (mouseY - height/2.0) * 0.02;

            // Размер и размытие: в DEBUG режиме делаем заметно больше
            double drawSize = p.size;
            int blur = 6;

            // Яркое "ядро" + мягкий размытый ореол
            RenderUtils.drawBlurCircle(context, p.x + dx, p.y + dy, drawSize, 0xFFFFFFFF, blur);
        }
    }

    private static class Particle {
        double x = Math.random() * 1000;
        double y = Math.random() * 1000;
        double vx = (Math.random() - 0.5) * 0.5;
        double vy = (Math.random() - 0.5) * 0.5;
        double size = Math.random() * 1.5 + 1.0;

        void update(int w, int h) {
            x += vx;
            y += vy;
            // Телепорт при выходе за границы
            if(x < 0) x = w; if(x > w) x = 0;
            if(y < 0) y = h; if(y > h) y = 0;
        }
    }
}