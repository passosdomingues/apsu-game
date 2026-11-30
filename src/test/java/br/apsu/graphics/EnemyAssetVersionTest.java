package br.apsu.graphics;

import br.apsu.model.enemy.EnemyType;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class EnemyAssetVersionTest {
    @Test
    void phaseOneEnemiesUseCurrentModelsAndFallbackSprites() {
        assertFalse(Files.exists(Path.of("tools/legacy")), "Assets substituídos não devem permanecer arquivados no repositório");
        assertCurrentAsset(EnemyType.PEIXE, "peixe_sombrio_meshy");
        assertCurrentAsset(EnemyType.ENGUIA, "enguia_abissal_meshy");
        assertCurrentAsset(EnemyType.MEDUSA, "04_inimigo_medusa_eletrica");
        assertCurrentAsset(EnemyType.CARANGUEJO, "04_inimigo_caranguejo_blindado");

        assertNull(getClass().getResource("/models/characters/04_peixe_sombrio_inimigo/04_peixe_sombrio_inimigo.obj"));
        assertNull(getClass().getResource("/models/characters/04_inimigo_enguia_abissal/04_inimigo_enguia_abissal.obj"));
        assertNull(getClass().getResource("/sprites/inimigos/04_peixe_sombrio_inimigo.png"));
        assertNull(getClass().getResource("/sprites/inimigos/04_inimigo_enguia_abissal.png"));
        assertNull(getClass().getResource("/" + EnemyType.MEDUSA.getAnimDir() + "/frame_001.png"));
        assertNull(getClass().getResource("/" + EnemyType.CARANGUEJO.getAnimDir() + "/frame_001.png"));
    }

    private void assertCurrentAsset(EnemyType type, String assetName) {
        assertFalse(type.getStaticSprite().contains("legacy"));
        assertFalse(type.getAnimDir().contains("legacy"));
        assertNotNull(getClass().getResource("/" + type.getStaticSprite()), type + " fallback sprite");
        assertNotNull(getClass().getResource("/models/characters/" + assetName + "/" + assetName + ".obj"));
        assertNotNull(getClass().getResource("/models/characters/" + assetName + "/" + assetName + ".mtl"));
        assertNotNull(getClass().getResource("/models/characters/" + assetName + "/textures/000_00.png"));
    }
}
