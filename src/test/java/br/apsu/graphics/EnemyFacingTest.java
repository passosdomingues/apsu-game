package br.apsu.graphics;

import br.apsu.model.enemy.EnemyType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Orientação frontal dos inimigos 3D")
class EnemyFacingTest {
    @Test
    @DisplayName("Inimigos direcionais encaram o herói dos dois lados")
    void directionalEnemiesTurnTowardHero() {
        // O yaw 54 preserva o eixo local; 234 aplica o giro horizontal de 180°.
        assertEquals(54.0, EnemyFacing.yawTowardHero(EnemyType.PEIXE, true));
        assertEquals(234.0, EnemyFacing.yawTowardHero(EnemyType.PEIXE, false));
        assertEquals(54.0, EnemyFacing.yawTowardHero(EnemyType.ARRAIAO, true));
        assertEquals(234.0, EnemyFacing.yawTowardHero(EnemyType.ARRAIAO, false));
        assertEquals(54.0, EnemyFacing.yawTowardHero(EnemyType.ENGUIA, true));
        assertEquals(234.0, EnemyFacing.yawTowardHero(EnemyType.LEVIATA, false));
    }

    @Test
    @DisplayName("Modelos radiais mantêm orientação neutra")
    void radialEnemiesKeepNeutralYaw() {
        assertEquals(54.0, EnemyFacing.yawTowardHero(EnemyType.MEDUSA, true));
        assertEquals(54.0, EnemyFacing.yawTowardHero(EnemyType.CARANGUEJO, false));
        assertEquals(54.0, EnemyFacing.yawTowardHero(EnemyType.POLVO_ABISSAL, true));
    }

    @Test
    void sideViewFallbackTurnsDirectionalEnemiesTowardTheHero() {
        assertTrue(EnemyFacing.shouldMirrorSprite(EnemyType.PEIXE, true));
        assertFalse(EnemyFacing.shouldMirrorSprite(EnemyType.PEIXE, false));
        assertTrue(EnemyFacing.shouldMirrorSprite(EnemyType.ENGUIA, true));
        assertFalse(EnemyFacing.shouldMirrorSprite(EnemyType.MEDUSA, true));
    }

    @Test
    @DisplayName("Inimigos em alerta viram imediatamente quando o herói cruza para o outro lado")
    void detectedEnemiesTrackTheHeroWithoutTheIdleDeadZone() {
        assertFalse(EnemyFacing.enemyIsRightOfHero(200, 202, true, true),
            "Com o herói à direita, o inimigo fica à esquerda dele e aponta para a direita");
        assertTrue(EnemyFacing.enemyIsRightOfHero(202, 200, false, true),
            "Ao cruzar o herói, o inimigo deve inverter imediatamente");
        assertTrue(EnemyFacing.enemyIsRightOfHero(200, 220, true, false),
            "Antes de detectar o herói, a zona morta evita tremor em repouso");
    }
}
