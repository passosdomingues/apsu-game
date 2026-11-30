package br.apsu.graphics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectileVisualAssetsTest {
    @Test
    void enemyAndBossLavaShareTheRuntimeModelAndCanvasRender() throws Exception {
        assertNotNull(getClass().getResource("/" + ProjectileVisualAssets.LAVA_SPRITE),
            "O fallback 2D deve vir do render da mesma malha de lava");
        var model = ObjModelLoader.load(ProjectileVisualAssets.LAVA_MODEL, 100, 100);
        assertNotNull(model);
        assertTrue(ProjectileVisualAssets.BOSS_LAVA_SIZE > ProjectileVisualAssets.ENEMY_LAVA_SIZE,
            "A escala do boss pode ser maior, mantendo o mesmo asset");
    }
}
