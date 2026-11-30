package br.apsu.model;

import br.apsu.model.boss.BossEntity;
import br.apsu.model.hero.HeroEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Testes de Unidade — BossEntity")
public class BossEntityTest {

    @Test
    @DisplayName("Inicialização e danos nas 3 variantes do Boss Kullullû")
    void testBossVariantsAndDamage() {
        BossEntity bossBase = new BossEntity(0, 1000, 300);
        BossEntity bossGlacial = new BossEntity(1, 1000, 300);
        BossEntity bossToxico = new BossEntity(2, 1000, 300);

        assertEquals("Kullullû", bossBase.getName());
        assertEquals(60, bossBase.getHp());

        assertEquals("Kullullû Glacial", bossGlacial.getName());
        assertEquals(75, bossGlacial.getHp());

        assertEquals("Kullullû Tóxico", bossToxico.getName());
        assertEquals(70, bossToxico.getHp());

        bossBase.takeDamage(35);
        assertEquals(25, bossBase.getHp());
        assertFalse(bossBase.isDead());

        bossBase.takeDamage(25);
        assertEquals(0, bossBase.getHp());
        assertTrue(bossBase.isDead(), "Boss deve ser considerado morto com 0 HP");
    }

    @Test
    @DisplayName("Estágios da luta mudam em dois terços e um terço da vida com telegrafo")
    void changesCombatPhaseWithTelegraph() {
        BossEntity boss = new BossEntity(0, 1000, 300); // 60 HP
        assertEquals(BossEntity.CombatPhase.OBSIDIANA_FRIA, boss.getCombatPhase());

        boss.takeDamage(22); // 38/60: abaixo de 2/3
        assertTrue(boss.updateCombatPhase(1_000L));
        assertEquals(BossEntity.CombatPhase.FUSAO_VULCANICA, boss.getCombatPhase());
        assertTrue(boss.isTelegraphing(1_000L));
        assertFalse(boss.updateCombatPhase(2_000L), "A mesma transição não pode ser emitida duas vezes");

        boss.takeDamage(20); // 18/60: abaixo de 1/3
        assertTrue(boss.updateCombatPhase(2_000L));
        assertEquals(BossEntity.CombatPhase.FURIA_DE_APSU, boss.getCombatPhase());
        assertFalse(boss.isTelegraphing(2_000L + BossEntity.TELEGRAPH_NANOS));
    }

    @Test
    @DisplayName("Boss renderizado tem escala claramente superior à pose vertical do herói")
    void bossRenderBoundsAreLargeEnoughForFinalEncounter() {
        assertTrue(BossEntity.RENDER_H >= HeroEntity.HH * 3.5,
            "O modelo deve ocupar a hierarquia visual de boss final");
        assertTrue(BossEntity.RENDER_W >= HeroEntity.HW * 10,
            "A composição deve ampliar o boss sem ampliar sua hitbox de combate");
        assertTrue(BossEntity.BH >= HeroEntity.HH * 1.8,
            "A área de colisão precisa acompanhar o corpo maior do boss");
    }

    @Test
    @DisplayName("Boss flutua suavemente ao redor do centro, sem grandes saltos verticais")
    void bossMovementStaysNearArenaCenter() {
        BossEntity boss = new BossEntity(0, 900, 184);
        boss.updatePosition(0, 768);
        double centerAtRest = boss.getY() + BossEntity.BH / 2.0;
        boss.updatePosition(1.0, 768);
        assertTrue(Math.abs(boss.getY() + BossEntity.BH / 2.0 - centerAtRest) <= 28,
            "A animação de espera não deve empurrar o boss para fora do centro da arena");
    }

    @Test
    @DisplayName("Kullullû amplia deslocamentos por estágio e segura a posição durante o telegraph")
    void bossMovementEscalatesAndFreezesDuringAttackTelegraph() {
        double[] spans = new double[3];
        for (int stage = 0; stage < 3; stage++) {
            BossEntity boss = new BossEntity(0, 900, 184);
            if (stage == 1) {
                boss.takeDamage(21);
                assertTrue(boss.updateCombatPhase(1));
            } else if (stage == 2) {
                boss.takeDamage(42);
                assertTrue(boss.updateCombatPhase(2));
            }
            double minX = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            for (int frame = 0; frame <= 480; frame++) {
                boss.updatePosition(frame / 60.0, 1366, 768, false);
                minX = Math.min(minX, boss.getX());
                maxX = Math.max(maxX, boss.getX());
            }
            spans[stage] = maxX - minX;
        }
        assertTrue(spans[1] > spans[0] + 35, "A Fusão Vulcânica deve varrer mais espaço que a Obsidiana Fria");
        assertTrue(spans[2] > spans[1] + 35, "A Fúria de Apsu deve ser o padrão mais móvel");

        BossEntity boss = new BossEntity(0, 900, 184);
        boss.takeDamage(42);
        boss.updateCombatPhase(1);
        for (int frame = 0; frame <= 120; frame++) boss.updatePosition(frame / 60.0, 1366, 768, false);
        long start = 20_000_000_000L;
        boss.startAttackTelegraph(start, 300, 300);
        boss.updatePosition(2.02, 1366, 768, true);
        double frozenX = boss.getX();
        double frozenY = boss.getY();
        boss.updatePosition(2.60, 1366, 768, true);
        assertEquals(frozenX, boss.getX(), 0.001);
        assertEquals(frozenY, boss.getY(), 0.001);
        boss.updatePosition(2.62, 1366, 768, false);
        assertTrue(Math.abs(boss.getX() - frozenX) < 10.0,
            "O boss retoma o movimento sem salto após o telegrafo");
    }

    @Test
    @DisplayName("US-002: Constante de dano de contato do Boss")
    void testBossContactDamageConstant() {
        // Dano de contato >= dano de colisão do inimigo comum (0.5 no facil) e < 25% do HP max do heroi (ex: 5.0 * 0.25 = 1.25)
        assertTrue(BossEntity.CONTACT_DAMAGE >= 0.5, "Dano de contato deve ser maior ou igual a um inimigo comum");
        assertTrue(BossEntity.CONTACT_DAMAGE < 1.25, "Dano de contato deve ser menor que 25% do HP maximo do heroi");
        assertEquals(1.0, BossEntity.CONTACT_DAMAGE, 0.001);
    }
}
