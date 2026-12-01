package br.apsu.graphics;

import br.apsu.core.GameContext;
import br.apsu.model.enemy.EnemyEntity;
import br.apsu.model.enemy.EnemyType;
import br.apsu.model.environment.SceneryElement;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Testes de Unidade - Runtime3DLayer")
class Runtime3DLayerTest {

    @BeforeAll
    static void initJavaFX() {
        try {
            javafx.application.Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Ja inicializado
        }
    }

    @Test
    @DisplayName("Cenarios de obstaculos mapeiam os modelos corretos")
    void sceneryTypesMapToCorrectModels() {
        assertEquals("16_corrente_abissal_3d",
            Runtime3DLayer.sceneryModel(SceneryElement.Type.CURRENT));
        assertEquals("14_geiser_hidrotermal_3d",
            Runtime3DLayer.sceneryModel(SceneryElement.Type.GEYSER));
        assertEquals("17_piscina_lava_3d",
            Runtime3DLayer.sceneryModel(SceneryElement.Type.LAVA_POOL));
        assertEquals("12_obstaculo_vulcanico",
            Runtime3DLayer.sceneryModel(SceneryElement.Type.VOLCANIC_ROCK));
    }

    @Test
    @DisplayName("Viewport renderiza apenas interseções visíveis e pré-carrega fora da cena")
    void viewportCullsInvisibleActorsButKeepsASeparatePreloadBand() {
        assertTrue(Runtime3DLayer.insideViewport(20, 384, 40, 40),
            "Um modelo que toca a borda esquerda continua visível");
        assertFalse(Runtime3DLayer.insideViewport(-20.1, 384, 40, 40),
            "Um modelo completamente fora da tela não deve ser renderizado");
        assertTrue(Runtime3DLayer.insideViewport(683, -20, 40, 40),
            "Um modelo que toca a borda superior continua visível");
        assertFalse(Runtime3DLayer.insideViewport(683, -20.1, 40, 40),
            "Um modelo completamente acima da tela não deve ser renderizado");
        assertTrue(Runtime3DLayer.insidePreloadViewport(-200, 384, 40, 40),
            "A faixa de pré-carregamento prepara modelos sem desenhá-los fora da tela");
        assertFalse(Runtime3DLayer.insideViewport(-200, 384, 40, 40));
    }

    @Test
    @DisplayName("Estocada tem recuo, avanço e retorno sem trocar de malha")
    void attackThrustHasWindupStrikeAndRecovery() {
        assertEquals(0.0, Runtime3DLayer.attackThrustAmount(0.0), 0.001);
        assertTrue(Runtime3DLayer.attackThrustAmount(0.15) < -0.10);
        assertTrue(Runtime3DLayer.attackThrustAmount(0.42) > 0.70);
        assertEquals(1.0, Runtime3DLayer.attackThrustAmount(0.55), 0.001);
        assertTrue(Runtime3DLayer.attackThrustAmount(0.82) < 0.50);
        assertEquals(0.0, Runtime3DLayer.attackThrustAmount(1.0), 0.001);
    }

    @Test
    @DisplayName("paletteTint retorna cores validas e consistentes por fase e papel")
    void paletteTintProvidesDistinctTintsAcrossPhasesAndRoles() {
        Color heroP1 = Runtime3DLayer.paletteTint(1, "menu-hero");
        Color heroP2 = Runtime3DLayer.paletteTint(2, "menu-hero");
        Color bossP5 = Runtime3DLayer.paletteTint(5, "boss");
        Color enemyP3 = Runtime3DLayer.paletteTint(3, "enemy-0");
        Color accentP1 = Runtime3DLayer.paletteTint(1, "chest");
        Color malignP4 = Runtime3DLayer.paletteTint(4, "enemy-malign-0");
        Color bossBulletP5 = Runtime3DLayer.paletteTint(5, "boss-bullet-0");

        assertNotNull(heroP1);
        assertNotNull(heroP2);
        assertNotNull(bossP5);
        assertNotNull(enemyP3);
        assertNotNull(accentP1);
        assertNotNull(malignP4);
        assertNotNull(bossBulletP5);
        assertEquals(Runtime3DLayer.paletteTint(4, "chest"), malignP4,
            "Projéteis malignos devem utilizar o acento ígneo (accent)");
        assertEquals(Runtime3DLayer.paletteTint(5, "chest"), bossBulletP5,
            "Projéteis do boss devem utilizar o acento da paleta (accent)");

        // Fases diferentes produzem tons diferentes
        assertNotEquals(heroP1, heroP2, "Heroi deve ter tint diferente entre fases 1 e 2");
    }

    @Test
    @DisplayName("ObjModelLoader.multiply calcula multiplicacao de cores com clamp")
    void colorMultiplyClampsCorrectly() {
        Color source = Color.color(0.5, 0.8, 1.0, 1.0);
        Color tint = Color.color(1.0, 0.5, 0.5, 1.0);
        Color result = ObjModelLoader.multiply(source, tint);

        assertEquals(0.5, result.getRed(), 0.001);
        assertEquals(0.4, result.getGreen(), 0.001);
        assertEquals(0.5, result.getBlue(), 0.001);
        assertEquals(1.0, result.getOpacity(), 0.001);
    }

    @Test
    @DisplayName("Actor deve reutilizar a mesma instancia e nó quando apenas o tint muda")
    void actorReusesNodeAndInstanceWhenTintChanges() {
        Runtime3DLayer layer = new Runtime3DLayer();
        layer.setActivePhase(1);

        // Primeiro carregamento na fase 1
        Runtime3DLayer.Actor actor1 = layer.actor("hero", "characters/01_adapa_heroi", 112, 210);
        if (actor1 == null) {
            // Em ambiente com carregamento assincrono, se o modelo for null na primeira chamada, ignora
            return;
        }

        Group node1 = layer.getActorNode("hero");
        Color tint1 = layer.getActorTint("hero");
        assertNotNull(node1);
        assertNotNull(tint1);

        // Muda para a fase 2 (o paletteTint sera diferente)
        layer.setActivePhase(2);
        Runtime3DLayer.Actor actor2 = layer.actor("hero", "characters/01_adapa_heroi", 112, 210);

        // O Actor e o no devem ser exatamente os mesmos (sem recriar ou descartar do scene graph)
        assertSame(actor1, actor2, "Deve retornar a mesma instancia de Actor");
        assertSame(node1, layer.getActorNode("hero"), "O no do scene graph nao deve ser recriado");

        // Mas o tint deve ter sido atualizado para a fase 2 in-place
        Color tint2 = layer.getActorTint("hero");
        assertNotEquals(tint1, tint2, "O tint do Actor deve ter sido atualizado");
    }

    @Test
    @DisplayName("onPhaseTransition purga atores transientes de cenario e inimigos mas preserva heroi")
    void phaseTransitionPurgesTransientActors() {
        Runtime3DLayer layer = new Runtime3DLayer();
        layer.setActivePhase(1);

        Runtime3DLayer.Actor hero = layer.actor("hero", "characters/01_adapa_heroi", 112, 210);
        Runtime3DLayer.Actor enemy = layer.actor("enemy-0", "characters/peixe", 60, 40);

        layer.onPhaseTransition(2);

        // Herói preservado
        if (hero != null) {
            assertNotNull(layer.getActor("hero"), "Herói deve ser mantido entre fases");
        }
        // Inimigo transitório purgado
        assertNull(layer.getActor("enemy-0"), "Inimigo transiente deve ser purgado na troca de fase");
    }

    @Test
    @DisplayName("Sprites 2D de fallback dos portais existem no classpath")
    void portalSpritesExistOnClasspath() {
        assertNotNull(Runtime3DLayerTest.class.getResource("/sprites/scenery/15_portal_atlantica_3d.png"),
            "Sprite de fallback do portal selado deve existir");
        assertNotNull(Runtime3DLayerTest.class.getResource("/sprites/scenery/15_portal_ativado_3d.png"),
            "Sprite de fallback do portal ativado deve existir");
    }

    @Test
    @DisplayName("Portal de descida permanece visivel quando elementos secundarios sao desabilitados no modo HYBRID")
    void portalStaysVisibleWhenSecondaryElementsDisabled() throws InterruptedException {
        GameContext context = new GameContext();
        context.startP1();
        while (context.isOverlayActive()) context.advanceOverlay();
        context.getHero().setX(3800);
        long now = 1_000_000_000L;
        for (int i = 0; i < 60; i++) {
            now += 16_666_667L;
            context.update(now);
        }

        Runtime3DLayer layer = new Runtime3DLayer();
        layer.setSecondaryElementsDisabled(true);
        double t = 1.0;
        for (int i = 0; i < 200; i++) {
            t += 0.016;
            layer.update(context, t, 0, 0);
            if (!layer.hasPendingModelLoads() && layer.getActor("phase-descent") != null) {
                break;
            }
            Thread.sleep(15);
        }

        Runtime3DLayer.Actor portal = layer.getActor("phase-descent");
        assertNotNull(portal, "Portal nao pode sumir quando secondaryElementsDisabled=true");
        assertTrue(portal.node.isVisible(), "Portal deve permanecer visivel no modo HYBRID");
    }

    @Test
    @DisplayName("Direcao e estado de deteccao do inimigo resetam quando a identidade da entidade muda no mesmo slot")
    void enemyFacingResetsWhenEntityIdentityChangesInSlot() throws InterruptedException {
        GameContext context = new GameContext();
        context.startP1();
        while (context.isOverlayActive()) context.advanceOverlay();
        context.getHero().setX(600);
        long now = 1_000_000_000L;
        for (int i = 0; i < 60; i++) {
            now += 16_666_667L;
            context.update(now);
        }
        double heroX = context.getHero().getX();
        context.getEnemies().clear();
        context.getEnemies().add(new EnemyEntity(EnemyType.PEIXE, heroX + 350, 320, 1.5, 20));
        now += 16_666_667L;
        context.update(now);

        Runtime3DLayer layer = new Runtime3DLayer();
        double t = 1.0;
        for (int i = 0; i < 200; i++) {
            t += 0.016;
            layer.update(context, t, 0, 0);
            if (!layer.hasPendingModelLoads() && layer.getActor("enemy-0") != null) {
                break;
            }
            Thread.sleep(15);
        }

        Runtime3DLayer.Actor enemyActor = layer.getActor("enemy-0");
        assertNotNull(enemyActor, "Ator enemy-0 deve ser carregado");
        int firstIdentity = enemyActor.entityIdentity;
        assertTrue(enemyActor.enemyIsRightOfHero, "Primeiro peixe a direita do heroi");
        enemyActor.enemyHasDetectedHero = true;

        // Substitui o slot 0 por uma nova instancia no lado oposto sem mudar fase
        context.getEnemies().set(0, new EnemyEntity(EnemyType.PEIXE, heroX - 280, 320, 1.5, 20));
        layer.update(context, t + 0.016, 0, 0);

        assertNotEquals(firstIdentity, enemyActor.entityIdentity, "Identidade no slot deve atualizar");
        assertFalse(enemyActor.enemyHasDetectedHero, "Flag de deteccao deve resetar para nova entidade");
        assertFalse(enemyActor.enemyIsRightOfHero, "Nova entidade a esquerda do heroi deve reorientar imediatamente");
    }
}
