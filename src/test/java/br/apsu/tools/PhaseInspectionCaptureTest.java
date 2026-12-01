package br.apsu.tools;

import br.apsu.core.GameContext;
import br.apsu.core.SaveManager;
import br.apsu.core.events.EventBus;
import br.apsu.graphics.RenderEngine;
import br.apsu.model.enemy.EnemyEntity;
import br.apsu.model.enemy.EnemyType;
import br.apsu.model.environment.Projectile;
import br.apsu.model.environment.Difficulty;
import br.apsu.model.guardian.GuardianEntity;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.MeshView;
import javafx.scene.SubScene;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Ferramenta de Captura e Inspecao Visual das Fases")
public class PhaseInspectionCaptureTest {

    private static final int W = 1366;
    private static final int H = 768;
    private static final Path OUT_DIR = Path.of(System.getProperty(
        "apsu.shotDir", "docs/validacao/parte1-heroi"));
    private static final int SEQUENCE_SCALE = 1;

    @BeforeAll
    static void initJavaFX() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Ja inicializado
        }
        Files.createDirectories(OUT_DIR);
    }

    private static void saveNode(StackPane root, Canvas canvas, String filename) throws Exception {
        BufferedImage bImage = snapshot(root, canvas);
        File targetFile = OUT_DIR.resolve(filename).toFile();
        ImageIO.write(bImage, "png", targetFile);
        System.out.println("Screenshot gravado: " + targetFile.getAbsolutePath());
    }

    private static BufferedImage snapshot(StackPane root, Canvas canvas) {
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.BLACK);

        WritableImage fxImage;
        try {
            fxImage = root.snapshot(params, null);
        } catch (Exception e) {
            fxImage = canvas.snapshot(params, null);
        }

        int width = (int) fxImage.getWidth();
        int height = (int) fxImage.getHeight();
        PixelReader pr = fxImage.getPixelReader();
        BufferedImage bImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                bImage.setRGB(x, y, pr.getArgb(x, y));
            }
        }
        return bImage;
    }

    private static void saveSequenceFrame(StackPane root, Canvas canvas, Path sequenceDir,
                                          int frameNumber) throws Exception {
        BufferedImage source = snapshot(root, canvas);
        BufferedImage scaled = new BufferedImage(source.getWidth() / SEQUENCE_SCALE,
            source.getHeight() / SEQUENCE_SCALE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, scaled.getWidth(), scaled.getHeight(), null);
        graphics.dispose();
        ImageIO.write(scaled, "jpg", sequenceDir.resolve(String.format("frame_%04d.jpg", frameNumber)).toFile());
    }

    @Test
    @DisplayName("Capturar todos os pontos-chave de todas as fases")
    void captureAllPhasesKeyMoments() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> errorRef = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                Canvas canvas = new Canvas(W, H);
                GraphicsContext gc = canvas.getGraphicsContext2D();
                Canvas uiCanvas = new Canvas(W, H);
                uiCanvas.setMouseTransparent(true);
                GraphicsContext uiGc = uiCanvas.getGraphicsContext2D();

                RenderEngine renderer = new RenderEngine();
                StackPane root = new StackPane(canvas, renderer.get3DView(), uiCanvas);
                root.setAlignment(Pos.CENTER);
                root.setStyle("-fx-background-color: black;");
                Scene scene = new Scene(root, W, H, true, SceneAntialiasing.DISABLED);
                scene.setFill(Color.BLACK);

                EventBus bus = new EventBus();
                GameContext context = new GameContext(new SaveManager(Path.of("target/test-capture-save.json")), bus);

                // 1. Menu Principal
                context.update(1_000_000_000L);
                renderer.render(gc, uiGc, context, W, H);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "01_menu_principal.png");

                // 2. Fase 1: Início
                context.startP1();
                advance(context, renderer, gc, uiGc, 60);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "02_fase_1_inicio.png");
                if (Boolean.getBoolean("apsu.captureSequence")) {
                    Path phase1Dir = OUT_DIR.resolve("fase1-aguas-claras-frame-a-frame");
                    Files.createDirectories(phase1Dir);
                    context.showAlert("");
                    context.getHero().resetPosition(500, 300);
                    context.getCamera().setX(0);
                    captureFrames(context, renderer, gc, uiGc, root, canvas, phase1Dir, 0, 120);
                }

                // Revisão de poses: mesmas coordenadas e fundo para comparar o ciclo inteiro.
                context.getCamera().setX(0);
                context.getHero().resetPosition(500, 300);
                advance(context, renderer, gc, uiGc, 2);
                saveNode(root, canvas, "hero_nado_00.png");
                advance(context, renderer, gc, uiGc, 8);
                saveNode(root, canvas, "hero_nado_01.png");
                long attackDuration = (long) (br.apsu.model.hero.HeroEntity.ATTACK_DURATION_SECONDS * 1_000_000_000L);
                double[] attackPhases = {0.0, 0.12, 0.25, 0.40, 0.55, 0.70, 0.85, 0.98};
                for (int i = 0; i < attackPhases.length; i++) {
                    context.getHero().triggerShooting(context.getNanoTime() - (long) (attackDuration * attackPhases[i]));
                    renderer.render(gc, uiGc, context, W, H);
                    saveNode(root, canvas, String.format("hero_ataque_%02d.png", i));
                }
                context.getHero().triggerShooting(context.getNanoTime());
                advance(context, renderer, gc, uiGc, 8);
                saveNode(root, canvas, "hero_ataque.png");
                context.getHero().applyDamage(1.0, context.getNanoTime());
                advance(context, renderer, gc, uiGc, 1);
                saveNode(root, canvas, "hero_dano.png");
                context.getHero().startDying();
                if (Boolean.getBoolean("apsu.captureSequence")) {
                    captureFrames(context, renderer, gc, uiGc, root, canvas,
                        OUT_DIR.resolve("heroi-morte-frame-a-frame"), 0, 84);
                } else {
                    advance(context, renderer, gc, uiGc, 30);
                }
                saveNode(root, canvas, "hero_morte.png");
                context.getHero().resetDying();

                // 3. Fase 1: Ecolocalização acionada (ondas expansivas de sonar)
                context.getEchoController().trigger();
                advance(context, renderer, gc, uiGc, 30); // 0.5s após disparo
                saveNode(root, canvas, "03_fase_1_ecolocalizacao.png");

                // 4. Fase 1: Enki e diálogo mitológico
                for (GuardianEntity g : context.getGuardians()) {
                    context.getHero().setX(g.getWorldX() - 80);
                    context.getHero().setY(g.getWorldY());
                    context.openOverlay(g.getType(), g.getName(), g.getDialogue(), null);
                    break;
                }
                advance(context, renderer, gc, uiGc, 30);
                saveNode(root, canvas, "04_fase_1_enki_dialogo.png");
                for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                dismissPresentation(context);

                // 5. Fase 1: Próximo ao Portal
                context.getHero().setX(3800);
                advance(context, renderer, gc, uiGc, 30);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "05_fase_1_portal_selado.png");

                // 6. Fase 2: Cavernas de Coral e Naufrágio
                // Isola a sequência de animação dos danos e diálogos exercitados
                // nos screenshots anteriores da fase 1.
                context = new GameContext(new SaveManager(Path.of("target/test-capture-phase2-save.json")),
                    new EventBus());
                context.startP2();
                for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                advance(context, renderer, gc, uiGc, 60);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "06_fase_2_caverna_coral.png");

                // 6a. Fase 2: Naufrágio e Baú
                context.getHero().setX(context.getChestWX() - 120);
                for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                dismissPresentation(context);
                advance(context, renderer, gc, uiGc, 30);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "06a_fase_2_naufragio_bau.png");

                // 6b. Fase 2: Portal
                context.getHero().setX(3800);
                for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                dismissPresentation(context);
                advance(context, renderer, gc, uiGc, 30);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "06b_fase_2_portal.png");

                if (Boolean.getBoolean("apsu.captureSequence")) {
                    // Sequência contínua da fase 2 após abrir o baú: captura cada
                    // frame do nado, disparo, dano/invulnerabilidade e morte.
                    Path postChestDir = OUT_DIR.resolve("fase2-pos-bau-frame-a-frame");
                    Files.createDirectories(postChestDir);
                    int sequenceFrame = 0;
                    if (context.getCutsceneController().isActive()) {
                        context.getCutsceneController().skip(context.getHero().getX());
                    }
                    context.getHero().setX(context.getChestWX());
                    context.getHero().setY(context.getChestWY());
                    // Deixa o jogo disparar a introdução do guardião por proximidade;
                    // conclui essa cena antes de interagir para a tecla E abrir o baú.
                    context.update(context.getNanoTime() + 1_000_000_000L / 60L);
                    renderer.render(gc, uiGc, context, W, H);
                    for (int i = 0; i < 4 && context.getCutsceneController().isActive(); i++) {
                        context.getCutsceneController().skip(context.getHero().getX());
                    }
                    context.getCutsceneController().stop();
                    for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                    context.getInputManager().clearKeys();
                    assertTrue(!context.isOverlayActive(), "O diálogo deve terminar antes da interação com o baú");
                    context.getInputManager().registerKeyPress(javafx.scene.input.KeyCode.E);
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 1);
                    context.getInputManager().registerKeyRelease(javafx.scene.input.KeyCode.E,
                        context.getNanoTime());
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 2);
                    assertTrue(context.isChestOpen(), "A sequência deve começar após interação real com o baú");
                    assertTrue(context.getHero().hasBubblePower(), "O baú deve despertar o poder de bolhas");
                    // Deixa os inimigos fora deste ensaio para que colisões aleatórias
                    // não escondam o corpo durante as poses de nado e ataque.
                    context.getEnemies().clear();
                    context.getProjectiles().clear();
                    context.getHero().resetPosition(context.getHero().getX(), 220);
                    context.getHero().setHasBubblePower(true);
                    context.getCamera().setX(context.getHero().getX());

                    context.getInputManager().registerKeyPress(javafx.scene.input.KeyCode.RIGHT);
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 24);
                    context.getInputManager().registerKeyRelease(javafx.scene.input.KeyCode.RIGHT,
                        context.getNanoTime());
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 68);

                    // Return to the same safe composition for the combat poses:
                    // the swim pass must not drift into the portal before damage/death.
                    double showcaseX = context.getChestWX() + 300;
                    context.getInputManager().clearKeys();
                    context.getHero().resetPosition(showcaseX, 220);
                    context.getHero().setHasBubblePower(true);
                    context.getCamera().setX(showcaseX);
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 12);

                    context.getInputManager().registerKeyPress(javafx.scene.input.KeyCode.SPACE);
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 1);
                    context.getInputManager().registerKeyRelease(javafx.scene.input.KeyCode.SPACE,
                        context.getNanoTime());
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 59);
                    context.getHero().applyDamage(1.0, context.getNanoTime());
                    sequenceFrame = captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 60);
                    context.getHero().startDying();
                    captureFrames(context, renderer, gc, uiGc, root, canvas,
                        postChestDir, sequenceFrame, 120);
                }

                // 7. Fase 2: Diálogo com Enki Eremita
                for (GuardianEntity g : context.getGuardians()) {
                    context.getHero().setX(g.getWorldX() - 80);
                    context.getHero().setY(g.getWorldY());
                    context.openOverlay(g.getType(), g.getName(), g.getDialogue(), null);
                    break;
                }
                advance(context, renderer, gc, uiGc, 30);
                saveNode(root, canvas, "07_fase_2_enki_dialogo.png");
                context.advanceOverlay();
                context.advanceOverlay();
                context.advanceOverlay();
                dismissPresentation(context);

                // 8. Fase 3: Correntes Abissais
                context.startP3();
                context.showAlert("");
                for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                dismissPresentation(context);
                advance(context, renderer, gc, uiGc, 60);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "08_fase_3_correntes_abissais.png");
                if (Boolean.getBoolean("apsu.captureSequence")) {
                    Path phase3Dir = OUT_DIR.resolve("fase3-correntes-frame-a-frame");
                    Files.createDirectories(phase3Dir);
                    context.getHero().resetPosition(780, 300);
                    context.getCamera().setX(700);
                    captureFrames(context, renderer, gc, uiGc, root, canvas, phase3Dir, 0, 120);
                }

                // 9. Fase 4: Abismo Vulcânico (Início e Fundo)
                context.startP4();
                context.showAlert("");
                for (int i = 0; i < 64 && context.isOverlayActive(); i++) context.advanceOverlay();
                dismissPresentation(context);
                advance(context, renderer, gc, uiGc, 60);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "09_fase_4_abismo_vulcanico.png");
                if (Boolean.getBoolean("apsu.captureSequence")) {
                    Path phase4Dir = OUT_DIR.resolve("fase4-abismo-vulcanico-frame-a-frame");
                    Files.createDirectories(phase4Dir);
                    context.getHero().resetPosition(120, 300);
                    context.getCamera().setX(0);
                    captureFrames(context, renderer, gc, uiGc, root, canvas, phase4Dir, 0, 180);
                }

                // 10. Fase 4: Projéteis com Bola de Lava 3D
                context.getHero().setX(1800);
                context.getProjectiles().add(new Projectile(Projectile.Type.ENEMY_MALIGN, 1950, 400, -200, 0, 1.0, false));
                advance(context, renderer, gc, uiGc, 20);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "10_fase_4_projeteis_lava_3d.png");

                // 11. Fase 5: Templo de Apsu e Boss Kullullû com Telegraph e Bolas de Lava 3D
                context.startP5();
                context.showAlert("");
                context.getHero().setHasBubblePower(true);
                context.getHero().heal(10.0);
                context.getProjectiles().clear();
                if (context.getBoss() != null) {
                    context.getBoss().setLastShotTime(context.getNanoTime() + 5_000_000_000L);
                }
                advance(context, renderer, gc, uiGc, 60);
                if (context.getBoss() != null) {
                    context.getBoss().takeDamage(3); // Ativa Fusão Vulcânica / Fase 2
                }
                if (Boolean.getBoolean("apsu.captureSequence")) {
                    Path phase5Dir = OUT_DIR.resolve("fase5-kullullu-frame-a-frame");
                    Files.createDirectories(phase5Dir);
                    context.getHero().resetPosition(100, 300);
                    context.getHero().setHasBubblePower(true);
                    captureFrames(context, renderer, gc, uiGc, root, canvas,
                        phase5Dir.resolve("01-obsidiana-fria"), 0, 120);
                    context.getBoss().takeDamage(18);
                    advance(context, renderer, gc, uiGc, 1);
                    captureFrames(context, renderer, gc, uiGc, root, canvas,
                        phase5Dir.resolve("02-fusao-vulcanica"), 0, 120);
                    context.getBoss().takeDamage(21);
                    advance(context, renderer, gc, uiGc, 1);
                    captureFrames(context, renderer, gc, uiGc, root, canvas,
                        phase5Dir.resolve("03-furia-de-apsu"), 0, 120);
                    context.setState(GameContext.State.OVER);
                    renderer.render(gc, uiGc, context, W, H);
                    saveNode(root, canvas, "12_game_over.png");
                    context.setState(GameContext.State.WIN);
                    renderer.render(gc, uiGc, context, W, H);
                    saveNode(root, canvas, "13_vitoria.png");
                }
                context.startP5();
                context.showAlert("");
                context.getHero().setHasBubblePower(true);
                context.getHero().heal(10.0);
                context.getProjectiles().clear();
                if (context.getBoss() != null) {
                    context.getBoss().setLastShotTime(context.getNanoTime() + 5_000_000_000L);
                }
                advance(context, renderer, gc, uiGc, 60);
                if (context.getBoss() != null) context.getBoss().takeDamage(3);
                context.getProjectiles().add(new Projectile(Projectile.Type.BOSS_BULLET, 1100, 380, -4.5, 0, 1.5, true));
                advance(context, renderer, gc, uiGc, 40);
                await3DLoads(context, renderer, gc, uiGc);
                saveNode(root, canvas, "11_fase_5_boss_kullullu.png");

                if (Boolean.getBoolean("apsu.captureEnemySequence")) {
                    captureEnemyShowcase(renderer, gc, uiGc, root, canvas);
                }

            } catch (Throwable t) {
                errorRef.set(t);
            } finally {
                latch.countDown();
            }
        });

        latch.await();
        assertNull(errorRef.get(), "Ocorreu erro durante a captura visual: " + errorRef.get());

        assertTrue(Files.exists(OUT_DIR.resolve("01_menu_principal.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("04_fase_1_enki_dialogo.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("09_fase_4_abismo_vulcanico.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("11_fase_5_boss_kullullu.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("hero_ataque.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("hero_nado_00.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("hero_nado_01.png")));
        for (int i = 0; i < 8; i++) {
            assertTrue(Files.exists(OUT_DIR.resolve(String.format("hero_ataque_%02d.png", i))));
        }
        assertTrue(Files.exists(OUT_DIR.resolve("hero_dano.png")));
        assertTrue(Files.exists(OUT_DIR.resolve("hero_morte.png")));
    }

    private void advance(GameContext context, RenderEngine renderer, GraphicsContext gc, GraphicsContext uiGc, int frames) {
        long stepNanos = 1_000_000_000L / 60L;
        for (int i = 0; i < frames; i++) {
            long now = context.getNanoTime() + stepNanos;
            context.update(now);
            renderer.render(gc, uiGc, context, W, H);
        }
    }

    private void await3DLoads(GameContext context, RenderEngine renderer, GraphicsContext gc, GraphicsContext uiGc) {
        for (int i = 0; i < 200 && renderer.hasPending3DLoads(); i++) {
            try {
                Thread.sleep(15);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            advance(context, renderer, gc, uiGc, 1);
        }
        advance(context, renderer, gc, uiGc, 2);
    }

    private static void dismissPresentation(GameContext context) {
        for (int attempt = 0; attempt < 4; attempt++) {
            if (context.getCutsceneController().isActive()) {
                context.getCutsceneController().skip(context.getHero().getX());
            } else if (context.isOverlayActive()) {
                context.onKey(javafx.scene.input.KeyCode.X);
            } else {
                return;
            }
        }
    }

    private int captureFrames(GameContext context, RenderEngine renderer, GraphicsContext gc,
                              GraphicsContext uiGc, StackPane root, Canvas canvas,
                              Path sequenceDir, int firstFrame, int count) throws Exception {
        Files.createDirectories(sequenceDir);
        long stepNanos = 1_000_000_000L / 60L;
        for (int i = 0; i < count; i++) {
            long now = context.getNanoTime() + stepNanos;
            context.update(now);
            renderer.render(gc, uiGc, context, W, H);
            saveSequenceFrame(root, canvas, sequenceDir, firstFrame + i);
        }
        return firstFrame + count;
    }

    /** Captura uma revisão curta de todos os inimigos, mais ataque, dano e morte reais. */
    private void captureEnemyShowcase(RenderEngine renderer, GraphicsContext gc,
                                      GraphicsContext uiGc, StackPane root, Canvas canvas) throws Exception {
        GameContext context = new GameContext(
            new SaveManager(Path.of("target/test-capture-enemies-save.json")), new EventBus());
        context.setDifficulty(Difficulty.FACIL);
        context.startP1();
        context.getCutsceneController().stop();
        dismissPresentation(context);
        context.showAlert("");
        context.getEnemies().clear();
        context.getProjectiles().clear();

        EnemyType[] types = {
            EnemyType.PEIXE, EnemyType.ENGUIA, EnemyType.MEDUSA, EnemyType.CARANGUEJO,
            EnemyType.ARRAIAO, EnemyType.LEVIATA, EnemyType.POLVO_ABISSAL
        };
        Path enemyRoot = OUT_DIR.resolve("inimigos");
        long stepNanos = 1_000_000_000L / 60L;
        for (EnemyType type : types) {
            // Um inimigo por sequência deixa a silhueta, alerta, dano e morte legíveis.
            context.getProjectiles().clear();
            context.getEnemies().clear();
            context.getHero().resetPosition(100, 350);
            context.getCamera().setX(0);
            EnemyEntity enemy = new EnemyEntity(type, 900, 150, 1.7, 8);
            enemy.setLastShotTime(context.getNanoTime());
            context.getEnemies().add(enemy);

            context.getHero().setHasBubblePower(true);
            awaitEnemyModels(context, renderer, gc, uiGc);
            Path typeRoot = enemyRoot.resolve(type.name().toLowerCase(Locale.ROOT));
            captureCompactFrames(context, renderer, gc, uiGc, root, canvas,
                typeRoot.resolve("00-idle"), 6, 6);

            // Confere a silhueta também com o herói à direita do inimigo.
            context.getEnemies().clear();
            context.getHero().resetPosition(100, 350);
            context.getEnemies().add(new EnemyEntity(type, 20, 150, 1.7, 8));
            awaitEnemyModels(context, renderer, gc, uiGc);
            captureCompactFrames(context, renderer, gc, uiGc, root, canvas,
                typeRoot.resolve("00-idle-heroi-a-direita"), 6, 6);

            context.getEnemies().clear();
            context.getEnemies().add(enemy);
            context.getHero().resetPosition(100, 350);
            awaitEnemyModels(context, renderer, gc, uiGc);

            // Em difícil, aproximar o herói ativa alerta e perseguição; a diferença vertical
            // mantém os retângulos de contato separados enquanto os modelos se aproximam.
            context.setDifficulty(Difficulty.DIFICIL);
            double hpBeforeApproach = context.getHero().getHp();
            context.getHero().resetPosition(100, 350);
            context.getHero().setHasBubblePower(true);
            context.getInputManager().registerKeyPress(javafx.scene.input.KeyCode.RIGHT);
            captureCompactFrames(context, renderer, gc, uiGc, root, canvas,
                typeRoot.resolve("01-alerta-perseguicao"), 60, 6);
            context.getInputManager().registerKeyRelease(javafx.scene.input.KeyCode.RIGHT, context.getNanoTime());
            assertTrue(enemy.isAggro(), type + " deve entrar em alerta em dificuldade difícil");
            assertTrue(enemy.getWorldX() < enemy.getHomeX(), type + " deve perseguir o herói que se aproxima");
            assertTrue(context.getHero().getHp() == hpBeforeApproach,
                type + " não deve encostar no herói durante a captura de aproximação");

            // Tiro autêntico: rearmar apenas o temporizador e deixar GameContext criar o projétil.
            long shootInterval = context.getDifficulty().getEnemyShootIntervalNanos();
            enemy.setLastShotTime(context.getNanoTime() - shootInterval - 50_000_000L);
            Path attackDir = typeRoot.resolve("02-disparo-real");
            // 0.46 s de windup do ataque; 45 ticks capturam o projétil e o recuo logo após o disparo.
            captureCompactFrames(context, renderer, gc, uiGc, root, canvas, attackDir, 45, 3);
            assertTrue(context.getProjectiles().stream()
                    .anyMatch(projectile -> projectile.getType() == Projectile.Type.ENEMY_MALIGN),
                type + " deve disparar ENEMY_MALIGN pelo fluxo real");

            // Cada hit é um Projectile HERO_BUBBLE processado pelo hitbox e pela árvore espacial.
            context.getProjectiles().clear();
            addBubbleAtEnemy(context, enemy);
            context.update(context.getNanoTime() + stepNanos);
            assertTrue(enemy.getHp() == enemy.getMaxHp() - 1,
                type + " deve receber dano da bolha pelo hitbox real");
            Path damageDir = typeRoot.resolve("03-dano-por-bolha");
            captureCompactFrames(context, renderer, gc, uiGc, root, canvas, damageDir, 12, 3);

            while (enemy.isAlive()) {
                context.getProjectiles().clear();
                addBubbleAtEnemy(context, enemy);
                context.update(context.getNanoTime() + stepNanos);
            }
            assertTrue(enemy.isDying(), type + " deve iniciar a animação de morte após HP zero");
            Path deathDir = typeRoot.resolve("04-morte");
            captureCompactFrames(context, renderer, gc, uiGc, root, canvas, deathDir, 36, 6);

            context.setDifficulty(Difficulty.FACIL);
        }
    }

    private static void addBubbleAtEnemy(GameContext context, EnemyEntity enemy) {
        double x = enemy.getWorldX() + enemy.getType().getWidth() * 0.5;
        double y = enemy.getCurrentY() + enemy.getType().getHeight() * 0.5;
        context.getProjectiles().add(new Projectile(Projectile.Type.HERO_BUBBLE,
            x, y, 0, 0, 1, false));
    }

    /** Waits for the async OBJ loader to put every expected enemy node in the 3D SubScene. */
    private void awaitEnemyModels(GameContext context, RenderEngine renderer,
                                  GraphicsContext gc, GraphicsContext uiGc) throws Exception {
        if (!renderer.getAdaptiveRenderController().isEnemyIn3D()) {
            renderer.render(gc, uiGc, context, W, H);
            return;
        }
        double[] expectedCenters = context.getEnemies().stream()
            .mapToDouble(enemy -> context.getCamera().toScreenX(enemy.getWorldX())
                + enemy.getType().getWidth() / 2.0)
            .toArray();
        long stepNanos = 1_000_000_000L / 60L;
        for (int attempt = 0; attempt < 300; attempt++) {
            context.update(context.getNanoTime() + stepNanos);
            renderer.render(gc, uiGc, context, W, H);
            boolean ready = true;
            for (double centerX : expectedCenters) {
                if (!has3DActorAtX(renderer.get3DView(), centerX)) {
                    ready = false;
                    break;
                }
            }
            if (ready) return;
            Thread.sleep(10);
        }
        String pending = context.getEnemies().stream()
            .map(enemy -> enemy.getType() + "@" + Math.round(enemy.getWorldX()))
            .collect(java.util.stream.Collectors.joining(", "));
        throw new AssertionError("Tempo esgotado esperando as malhas 3D dos inimigos no viewport: " + pending);
    }

    private static boolean has3DActorAtX(Node node, double expectedX) {
        if (node instanceof SubScene subScene) return has3DActorAtX(subScene.getRoot(), expectedX);
        if (node instanceof Group group) {
            boolean hasMesh = group.getChildrenUnmodifiable().stream().anyMatch(MeshView.class::isInstance);
            if (hasMesh && node.isVisible() && Math.abs(node.getTranslateX() - expectedX) < 8.0) return true;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (has3DActorAtX(child, expectedX)) return true;
            }
        }
        return false;
    }

    /** Samples compact 455×256 JPEGs, keeping this review below megabyte-scale frame dumps. */
    private int captureCompactFrames(GameContext context, RenderEngine renderer,
                                     GraphicsContext gc, GraphicsContext uiGc, StackPane root, Canvas canvas,
                                     Path directory, int simulationFrames, int sampleEvery) throws Exception {
        Files.createDirectories(directory);
        long stepNanos = 1_000_000_000L / 60L;
        int frame = 0;
        for (int tick = 0; tick < simulationFrames; tick++) {
            context.update(context.getNanoTime() + stepNanos);
            renderer.render(gc, uiGc, context, W, H);
            if (tick % sampleEvery == 0) {
                saveCompactFrame(root, canvas, directory, frame++);
            }
        }
        return frame;
    }

    private static void saveCompactFrame(StackPane root, Canvas canvas, Path directory, int frameNumber) throws Exception {
        BufferedImage source = snapshot(root, canvas);
        int width = Math.max(1, source.getWidth() / 3);
        int height = Math.max(1, source.getHeight() / 3);
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        ImageIO.write(scaled, "jpg", directory.resolve(String.format("frame_%03d.jpg", frameNumber)).toFile());
    }
}
