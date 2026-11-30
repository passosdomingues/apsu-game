package br.apsu.graphics;

import br.apsu.model.environment.Projectile;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

/** Shared model and raster fallback for enemy and Kullullû lava projectiles. */
final class ProjectileVisualAssets {
    static final String LAVA_MODEL = "scenery/bola_de_lava_3d";
    static final String LAVA_SPRITE = "sprites/effects/bola_de_lava_3d.png";
    static final double ENEMY_LAVA_SIZE = 42.0;
    static final double BOSS_LAVA_SIZE = 54.0;
    static final double LAVA_ROTATION_RATE = 75.0;
    static final double LAVA_ROLL_RATE = 60.0;

    private static final Color TRAIL = Color.rgb(255, 120, 20, 0.45);
    private static final Color AURA = Color.rgb(255, 60, 0, 0.35);
    private static final Color OUTER = Color.rgb(230, 45, 10, 0.95);
    private static final Color CORE = Color.rgb(255, 215, 80, 1.0);
    private static final Color HOTSPOT = Color.rgb(255, 255, 230, 0.95);

    private ProjectileVisualAssets() {}

    static void drawLava(GraphicsContext gc, Projectile projectile,
                         double screenX, double screenY, double size) {
        double scale = size / BOSS_LAVA_SIZE;
        double direction = Math.signum(projectile.getVx());
        gc.setFill(TRAIL);
        gc.fillOval(screenX - direction * 16 * scale - 5 * scale,
            screenY + 2 * scale, 10 * scale, 10 * scale);
        gc.fillOval(screenX - direction * 30 * scale - 3 * scale,
            screenY - 4 * scale, 6 * scale, 6 * scale);

        Image lava = SpriteManager.getInstance().getImage(LAVA_SPRITE);
        if (lava != null) {
            gc.drawImage(lava, screenX - size / 2, screenY - size / 2, size, size);
            return;
        }

        // Fallback keeps the same silhouette if the shared raster is unavailable.
        gc.setFill(AURA);
        gc.fillOval(screenX - size / 3, screenY - size / 3, size * 2 / 3, size * 2 / 3);
        gc.setFill(OUTER);
        gc.fillOval(screenX - size / 4, screenY - size / 4, size / 2, size / 2);
        gc.setFill(CORE);
        gc.fillOval(screenX - size / 7, screenY - size / 7, size / 3.5, size / 3.5);
        gc.setFill(HOTSPOT);
        gc.fillOval(screenX - size / 18, screenY - size / 18, size / 9, size / 9);
    }
}
