package br.apsu.graphics;

import br.apsu.core.GameContext;
import br.apsu.model.boss.BossEntity;
import br.apsu.model.enemy.EnemyEntity;
import br.apsu.model.enemy.EnemyType;
import br.apsu.model.guardian.GuardianEntity;
import br.apsu.model.environment.SceneryElement;
import br.apsu.model.hero.HeroEntity;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.AmbientLight;
import javafx.scene.PerspectiveCamera;
import javafx.scene.SubScene;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.HashMap;
import java.util.Map;

/** Malhas 3D em tempo real sincronizadas ao Canvas e à câmera lateral. */
public final class Runtime3DLayer {
    private static final double VIEW_W = 1366, VIEW_H = 768;
    private static final String HERO_MODEL = "characters/01_adapa_heroi";
    private static final boolean PERF_LOG = Boolean.getBoolean("apsu.perf");
    private static final String[] ENEMY_IDS = createIds("enemy-", 32);
    private static final String[] GUARDIAN_IDS = createIds("guardian-", 16);
    private static final String[] SCENERY_IDS = createIds("scenery-", 64);
    private static final double WRECK_RENDER_WIDTH = 620;
    private record PhasePalette(Color character, Color enemy, Color prop, Color accent, Color boss) {}
    // 60/30/10 color hierarchy: phase panorama remains the dominant 60%;
    // textured actors and props receive a restrained 30% supporting grade;
    // warm treasure/guardian/boss highlights reserve the 10% focal accent.
    private static final PhasePalette[] PHASE_PALETTES = {
        new PhasePalette(Color.rgb(255, 247, 225), Color.rgb(232, 248, 255), Color.rgb(239, 249, 246), Color.rgb(255, 223, 154), Color.rgb(255, 224, 212)),
        new PhasePalette(Color.rgb(255, 242, 222), Color.rgb(221, 242, 250), Color.rgb(247, 236, 214), Color.rgb(255, 212, 138), Color.rgb(255, 220, 204)),
        new PhasePalette(Color.rgb(235, 244, 255), Color.rgb(220, 229, 255), Color.rgb(218, 236, 244), Color.rgb(255, 210, 126), Color.rgb(255, 211, 205)),
        new PhasePalette(Color.rgb(224, 244, 250), Color.rgb(249, 223, 221), Color.rgb(249, 231, 210), Color.rgb(255, 197, 112), Color.rgb(255, 205, 194)),
        new PhasePalette(Color.rgb(225, 243, 249), Color.rgb(222, 232, 255), Color.rgb(219, 234, 239), Color.rgb(255, 207, 130), Color.rgb(255, 208, 194))
    };
    private final Group world = new Group();
    private final Group scenery = new Group();
    private final Group actors = new Group();
    private final SubScene view;
    private final Map<String, Actor> actorsById = new HashMap<>();
    private final Map<String, ObjModelLoader.Model> modelTemplates = new HashMap<>();
    private final Map<String, CompletableFuture<ObjModelLoader.Model>> pendingModels = new HashMap<>();
    private final Map<String, String> modelNames = new HashMap<>();
    private final ExecutorService modelLoader = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "apsu-3d-model-loader");
        thread.setDaemon(true);
        return thread;
    });
    private java.util.List<Actor> visibleActors = new java.util.ArrayList<>();
    private java.util.List<Actor> nextVisibleActors = new java.util.ArrayList<>();
    private final java.util.Set<String> failedModels = new java.util.HashSet<>();
    private double shakeX, shakeY;
    private boolean p2ModelsRequested = false;
    private boolean secondaryElementsDisabled = false;
    private GameContext.State lastState = GameContext.State.MENU;
    private static final String[] ENKI_MODELS = {
        "03_enki_npc", "03_enki_var_celestial", "03_enki_var_eremita"
    };

    static final class Actor {
        final String modelName;
        final Group node;
        final double targetWidth, targetHeight;
        final double baseScaleX, baseScaleY, baseScaleZ;
        Color tint;
        final Rotate yaw = new Rotate(180, Rotate.Y_AXIS);
        final Rotate pitch = new Rotate(0, Rotate.X_AXIS);
        final Rotate bodyMotion = new Rotate(0, Rotate.Z_AXIS);
        HeroRigMotion heroRigMotion;
        RayWingMotion rayWingMotion;
        EnemyMeshMotion enemyMeshMotion;
        int entityIdentity;
        boolean enemyFacingInitialized;
        boolean enemyIsRightOfHero;
        boolean enemyHasDetectedHero;
        boolean usedThisFrame;
        Actor(String modelName, Group node, double targetWidth, double targetHeight, Color tint) {
            this.modelName = modelName;
            this.node = node;
            this.targetWidth = targetWidth;
            this.targetHeight = targetHeight;
            this.tint = tint;
            baseScaleX = node.getScaleX();
            baseScaleY = node.getScaleY();
            baseScaleZ = node.getScaleZ();
            node.getTransforms().setAll(yaw, pitch, bodyMotion);
        }
    }

    /** Caudal fin and trident motion for the authored, two-part Adapa OBJ. */
    private static final class HeroRigMotion {
        private final TriangleMesh tailMesh;
        private final float[] tailRestPoints;
        private final float[] tailWorkingPoints;
        private final float[] tailWeights;
        private final double meshScale;
        private final MeshView trident;
        private final Rotate tridentArc;
        private double lastMotionTime = Double.NaN;
        private double swimPhase;
        private double smoothedSpeedRatio;

        HeroRigMotion(Group actor, double targetHeight) {
            meshScale = Math.max(0.001, Math.abs(actor.getScaleX()));
            TriangleMesh body = null;
            double widestVerticalSpan = 0;
            MeshView weapon = null;
            for (Node child : actor.getChildren()) {
                if (!(child instanceof MeshView view) || !(view.getMesh() instanceof TriangleMesh mesh)) continue;
                if ("lanca".equals(view.getId())) weapon = view;
                float[] points = mesh.getPoints().toArray(null);
                if (points.length < 9) continue;
                float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                for (int i = 1; i < points.length; i += 3) {
                    minY = Math.min(minY, points[i]);
                    maxY = Math.max(maxY, points[i]);
                }
                double verticalSpan = maxY - minY;
                if (verticalSpan > widestVerticalSpan) {
                    widestVerticalSpan = verticalSpan;
                    body = mesh;
                }
            }

            if (body != null && widestVerticalSpan * meshScale > targetHeight * 0.25) {
                tailMesh = body;
                tailRestPoints = body.getPoints().toArray(null);
                tailWorkingPoints = new float[tailRestPoints.length];
                tailWeights = new float[tailRestPoints.length / 3];
                float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                for (int i = 1; i < tailRestPoints.length; i += 3) {
                    minY = Math.min(minY, tailRestPoints[i]);
                    maxY = Math.max(maxY, tailRestPoints[i]);
                }
                // Include more of the muscular tail in the stroke while easing
                // the deformation out before it reaches the torso.
                float tailRoot = minY + (maxY - minY) * 0.52f;
                float tailRange = Math.max(0.001f, maxY - tailRoot);
                for (int point = 0; point < tailWeights.length; point++) {
                    float y = tailRestPoints[point * 3 + 1];
                    float t = Math.max(0, Math.min(1, (y - tailRoot) / tailRange));
                    tailWeights[point] = t * t * (3 - 2 * t);
                }
            } else {
                tailMesh = null;
                tailRestPoints = new float[0];
                tailWorkingPoints = new float[0];
                tailWeights = new float[0];
            }

            trident = weapon;
            if (weapon != null && weapon.getMesh() instanceof TriangleMesh weaponMesh) {
                float[] points = weaponMesh.getPoints().toArray(null);
                float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
                float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
                for (int i = 0; i < points.length; i += 3) {
                    minX = Math.min(minX, points[i]); maxX = Math.max(maxX, points[i]);
                    minY = Math.min(minY, points[i + 1]); maxY = Math.max(maxY, points[i + 1]);
                    minZ = Math.min(minZ, points[i + 2]); maxZ = Math.max(maxZ, points[i + 2]);
                }
                tridentArc = new Rotate(0, (minX + maxX) * 0.5, (minY + maxY) * 0.5,
                    (minZ + maxZ) * 0.5, Rotate.Z_AXIS);
                weapon.getTransforms().add(tridentArc);
            } else {
                tridentArc = null;
            }
        }

        void update(double time, double speedRatio, double thrust, double facing,
                    boolean dying, double deathProgress) {
            double delta = Double.isNaN(lastMotionTime) ? 1.0 / 60.0
                : Math.max(0.0, Math.min(0.05, time - lastMotionTime));
            lastMotionTime = time;
            double targetSpeed = Math.max(0.0, Math.min(1.0, speedRatio));
            double smoothing = 1.0 - Math.exp(-delta / 0.32);
            smoothedSpeedRatio += (targetSpeed - smoothedSpeedRatio) * smoothing;
            double stroke = smoothStep(Math.max(0.0, Math.min(1.0, smoothedSpeedRatio / 0.68)));
            double swimRate = 1.8 + 2.8 * stroke;
            swimPhase += swimRate * delta;
            if (tailMesh != null) {
                if (dying) {
                    // Freeze the tail as death begins so the pose does not keep swimming.
                    tailMesh.getPoints().setAll(tailRestPoints);
                } else {
                // Keep phase continuous while speed changes. Multiplying absolute
                // time by a changing rate caused visible frequency jumps on release.
                float amplitude = (float) ((2.5 + 29.0 * stroke) / meshScale
                    * (1.0 + Math.max(0, thrust) * 0.12));
                System.arraycopy(tailRestPoints, 0, tailWorkingPoints, 0, tailRestPoints.length);
                for (int point = 0; point < tailWeights.length; point++) {
                    float weight = tailWeights[point];
                    int offset = point * 3;
                    double phase = swimPhase - weight * 2.0;
                    double bend = weight * weight;
                    tailWorkingPoints[offset] = tailRestPoints[offset]
                        + (float) (Math.sin(phase) * amplitude * bend);
                    tailWorkingPoints[offset + 1] = tailRestPoints[offset + 1]
                        + (float) (Math.sin(phase - 0.7) * amplitude * 0.16 * bend);
                    tailWorkingPoints[offset + 2] = tailRestPoints[offset + 2]
                        + (float) (Math.cos(phase) * amplitude * 0.28 * bend);
                }
                tailMesh.getPoints().setAll(tailWorkingPoints);
                }
            }
            if (trident != null && tridentArc != null) {
                tridentArc.setAngle(dying ? 0.0 : thrust * -52.0 * facing);
                trident.setTranslateX(dying ? 0.0 : thrust * 44.0 * facing / meshScale);
                trident.setTranslateY(dying ? 0.0 : thrust * -10.0 / meshScale);
            }
        }

        double swimPhase() { return swimPhase; }
        double swimStrength() {
            return smoothStep(Math.max(0.0, Math.min(1.0, smoothedSpeedRatio / 0.68)));
        }
    }

    /** Flexes the broad tips of the fused manta mesh without replacing its source asset. */
    private static final class RayWingMotion {
        private final TriangleMesh mesh;
        private final float[] restPoints;
        private final float[] workingPoints;
        private final float[] weights;

        RayWingMotion(Group node) {
            MeshView view = node.getChildren().stream()
                .filter(MeshView.class::isInstance).map(MeshView.class::cast).findFirst().orElse(null);
            mesh = view != null && view.getMesh() instanceof TriangleMesh triangleMesh ? triangleMesh : null;
            if (mesh == null) {
                restPoints = workingPoints = weights = new float[0];
                return;
            }
            restPoints = mesh.getPoints().toArray(null);
            workingPoints = new float[restPoints.length];
            weights = new float[restPoints.length / 3];
            float wingSpan = 1.0f;
            for (int i = 0; i < restPoints.length; i += 3) wingSpan = Math.max(wingSpan, Math.abs(restPoints[i]));
            for (int point = 0; point < weights.length; point++) {
                float spread = Math.abs(restPoints[point * 3]) / wingSpan;
                float t = Math.max(0.0f, Math.min(1.0f, (spread - 0.18f) / 0.76f));
                weights[point] = t * t * (3.0f - 2.0f * t);
            }
        }

        void update(double time) {
            if (mesh == null) return;
            System.arraycopy(restPoints, 0, workingPoints, 0, restPoints.length);
            double flap = Math.sin(time * 5.2);
            for (int point = 0; point < weights.length; point++) {
                int offset = point * 3;
                float weight = weights[point];
                workingPoints[offset + 1] += (float) (flap * 0.38 * weight);
                workingPoints[offset + 2] += (float) (Math.cos(time * 5.2 - 0.65) * 0.10 * weight);
            }
            mesh.getPoints().setAll(workingPoints);
        }
    }

    /** Small per-vertex swim/pulse motion for the existing fused enemy meshes. */
    private static final class EnemyMeshMotion {
        private static final class Part {
            final TriangleMesh mesh;
            final float[] rest, work, weights;
            Part(TriangleMesh mesh, float[] rest, float[] weights) {
                this.mesh = mesh;
                this.rest = rest;
                this.work = new float[rest.length];
                this.weights = weights;
            }
        }

        private final java.util.List<Part> parts = new java.util.ArrayList<>();
        private final boolean tentacles;
        private final int tailSide;
        private final double scale;

        static EnemyMeshMotion create(String modelName, Group actor) {
            boolean tentacles = modelName.contains("medusa") || modelName.contains("polvo");
            int tailSide = modelName.contains("peixe_sombrio") ? 1
                : (modelName.contains("enguia") || modelName.contains("leviata") ? -1 : 0);
            if (!tentacles && tailSide == 0) return null;
            return new EnemyMeshMotion(actor, tentacles, tailSide);
        }

        private EnemyMeshMotion(Group actor, boolean tentacles, int tailSide) {
            this.tentacles = tentacles;
            this.tailSide = tailSide;
            scale = Math.max(0.001, Math.abs(actor.getScaleX()));
            for (Node child : actor.getChildren()) {
                if (!(child instanceof MeshView view) || !(view.getMesh() instanceof TriangleMesh mesh)) continue;
                float[] rest = mesh.getPoints().toArray(null);
                float[] weights = new float[rest.length / 3];
                float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
                float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                for (int i = 0; i < rest.length; i += 3) {
                    minX = Math.min(minX, rest[i]); maxX = Math.max(maxX, rest[i]);
                    minY = Math.min(minY, rest[i + 1]); maxY = Math.max(maxY, rest[i + 1]);
                }
                float root, range;
                if (tentacles) {
                    root = minY + (maxY - minY) * 0.42f;
                    range = Math.max(0.001f, maxY - root);
                } else {
                    float tailMin = Math.min(minX * tailSide, maxX * tailSide);
                    float tailMax = Math.max(minX * tailSide, maxX * tailSide);
                    root = tailMin + (tailMax - tailMin) * 0.52f;
                    range = Math.max(0.001f, tailMax - root);
                }
                for (int point = 0; point < weights.length; point++) {
                    float along = tentacles ? rest[point * 3 + 1] : rest[point * 3] * tailSide;
                    float t = Math.max(0.0f, Math.min(1.0f, (along - root) / range));
                    weights[point] = t * t * (3.0f - 2.0f * t);
                }
                parts.add(new Part(mesh, rest, weights));
            }
        }

        void update(double time, boolean aggro, double attack, double damage, double death) {
            float amplitude = (float) ((2.0 + (aggro ? 2.0 : 0.0) + attack * 4.0 + damage * 1.5)
                * Math.max(0.0, 1.0 - death) / scale);
            double rate = aggro ? 5.1 : 2.7;
            for (Part part : parts) {
                System.arraycopy(part.rest, 0, part.work, 0, part.rest.length);
                for (int point = 0; point < part.weights.length; point++) {
                    float weight = part.weights[point];
                    if (weight <= 0) continue;
                    int offset = point * 3;
                    double phase = time * rate + weight * 1.7 + part.rest[offset] * 0.4;
                    float bend = amplitude * weight * weight;
                    if (tentacles) {
                        part.work[offset] += (float) (Math.sin(phase) * bend);
                        part.work[offset + 2] += (float) (Math.cos(phase - 0.6) * bend * 0.65);
                    } else {
                        part.work[offset + 1] += (float) (Math.sin(phase) * bend * 0.28);
                        part.work[offset + 2] += (float) (Math.cos(phase) * bend);
                    }
                }
                part.mesh.getPoints().setAll(part.work);
            }
        }
    }

    public Runtime3DLayer() {
        AmbientLight ambient = new AmbientLight(Color.color(0.72, 0.78, 0.88));
        world.getChildren().add(ambient);
        world.getChildren().addAll(scenery, actors);
        view = new SubScene(world, VIEW_W, VIEW_H, true, javafx.scene.SceneAntialiasing.DISABLED);
        view.setFill(Color.TRANSPARENT);
        view.setMouseTransparent(true);
        PerspectiveCamera camera = new PerspectiveCamera(true);
        camera.setFieldOfView(30);
        camera.setNearClip(0.1);
        camera.setFarClip(5000);
        camera.setTranslateX(VIEW_W / 2);
        camera.setTranslateY(VIEW_H / 2);
        camera.setTranslateZ(-1433);
        view.setCamera(camera);
        // Pré-carrega os modelos essenciais de menu, projéteis, portais e Fase 1 em paralelo
        // para que herói, inimigos e portais nunca desapareçam ao entrar na tela.
        requestModel(HERO_MODEL);
        requestModel(ProjectileVisualAssets.LAVA_MODEL);
        requestModel("scenery/bolha_3d");
        requestModel("scenery/15_portal_atlantica_3d");
        requestModel("scenery/15_portal_ativado_3d");
        preloadPhaseModels(1);
    }

    public Node view() { return view; }

    public void setViewportScale(double scale) {
        view.setScaleX(scale);
        view.setScaleY(scale);
    }

    public void setSecondaryElementsDisabled(boolean disabled) {
        this.secondaryElementsDisabled = disabled;
    }

    public boolean isSecondaryElementsDisabled() {
        return this.secondaryElementsDisabled;
    }

    public void update(GameContext context, double timeSeconds, double shakeX, double shakeY) {
        this.shakeX = shakeX;
        this.shakeY = shakeY;
        if (!view.isVisible()) view.setVisible(true);
        for (Actor cached : visibleActors) cached.usedThisFrame = false;
        nextVisibleActors.clear();
        GameContext.State state = context.getState();
        int newPhase = context.getCurrentPhase();
        boolean startedFromMenu = (lastState == GameContext.State.MENU && state != GameContext.State.MENU);
        lastState = state;
        if (newPhase != activePhase || startedFromMenu) {
            onPhaseTransition(newPhase);
            activePhase = newPhase;
        }
        if (state == GameContext.State.MENU) {
            if (!actors.isVisible()) actors.setVisible(true);
            if (!modelTemplates.containsKey(HERO_MODEL) && !pendingModels.containsKey(HERO_MODEL)) {
                requestModel(HERO_MODEL);
            }
            Actor hero = actor("menu-hero", HERO_MODEL, 224, 420);
            if (hero == null) hero = actor("menu-hero", "characters/01_adapa_heroi", 224, 420);
            if (hero != null) place(hero, VIEW_W * 0.82, 255, 0.0, timeSeconds, 0);
            finishVisibleActors();
            return;
        } else {
            // Garante que o herói do menu principal nunca apareça ou permaneça nas fases do jogo
            Actor menuHero = actorsById.remove("menu-hero");
            if (menuHero != null && menuHero.node != null) {
                menuHero.node.setVisible(false);
                actors.getChildren().remove(menuHero.node);
            }
        }
        if (state.ordinal() < GameContext.State.P1.ordinal() || state.ordinal() > GameContext.State.P5.ordinal()) {
            finishVisibleActors();
            return;
        }
        if (context.getCurrentPhase() == 2 && !p2ModelsRequested) {
            requestModel("scenery/07_navio_naufragado_elemento-cenario");
            requestModel("scenery/06_bau_tesouro_elemento-cenario");
            p2ModelsRequested = true;
        } else if (context.getCurrentPhase() != 2) {
            p2ModelsRequested = false;
        }
        // Personagens, inimigos e props usam malhas Blender na camada 3D.
        double alpha = context.getRenderAlpha();
        int enemyIndex = 0;
        if (!secondaryElementsDisabled) {
            for (EnemyEntity enemy : context.getEnemies()) {
                int id = enemyIndex++;
                if (!enemy.isAlive() && !enemy.isDying()) continue;
                EnemyType type = enemy.getType();
                double screenX = context.getCamera().toScreenX(enemy.getWorldX(), alpha) + type.getWidth() / 2.0;
                String enemyModel = modelName(type.getStaticSprite());
                double renderWidth = type.getWidth() * 2.0;
                double renderHeight = type.getHeight() * 2.0;
                double enemyScreenY = enemy.getCurrentY() + type.getHeight() / 2.0;
                if (!insideViewport(screenX, enemyScreenY, renderWidth, renderHeight)) {
                    if (insidePreloadViewport(screenX, enemyScreenY, renderWidth, renderHeight)) {
                        requestModel(enemyModel);
                    }
                    continue;
                }
                Actor enemyActor = actor(id < ENEMY_IDS.length ? ENEMY_IDS[id] : "enemy-" + id,
                    enemyModel, renderWidth, renderHeight);
                if (enemyActor != null) {
                    int identity = System.identityHashCode(enemy);
                    if (enemyActor.entityIdentity != identity) {
                        enemyActor.entityIdentity = identity;
                        enemyActor.enemyFacingInitialized = false;
                        enemyActor.enemyHasDetectedHero = false;
                    }
                    double heroWorldX = context.getHero().getInterpolatedX(alpha) + HeroEntity.HW / 2.0;
                    double enemyWorldX = enemy.getWorldX() + type.getWidth() / 2.0;
                    if (!enemyActor.enemyFacingInitialized) {
                        enemyActor.enemyIsRightOfHero = heroWorldX < enemyWorldX;
                        enemyActor.enemyFacingInitialized = true;
                    }
                    enemyActor.enemyHasDetectedHero |= enemy.isAggro();
                    enemyActor.enemyIsRightOfHero = EnemyFacing.enemyIsRightOfHero(
                        enemyWorldX, heroWorldX, enemyActor.enemyIsRightOfHero,
                        enemyActor.enemyHasDetectedHero);
                    double enemyYaw = EnemyFacing.yawTowardHero(type, enemyActor.enemyIsRightOfHero);
                    double towardHero = enemyActor.enemyIsRightOfHero ? -1.0 : 1.0;
                    double swimPhase = timeSeconds * (enemy.isAggro() ? 4.8 : 2.7) + enemy.getWorldX() * 0.012;
                    double swimBob = Math.sin(swimPhase) * (enemy.isAggro() ? 2.8 : 1.6);
                    double attackPulse = enemy.getAttackPulse();
                    double attackLunge = towardHero * attackPulse * (enemy.isAggro() ? 15.0 : 8.0);
                    double bodyTilt = Math.sin(swimPhase - 0.4) * (enemy.isAggro() ? 3.8 : 1.8)
                        + enemy.getAwareness() * towardHero * 5.0
                        + attackPulse * towardHero * 14.0
                        - enemy.getDamageFlash() * towardHero * 16.0;
                    if (enemyActor.rayWingMotion != null) {
                        enemyActor.rayWingMotion.update(timeSeconds);
                        // O yaw agora usa o eixo frontal da fonte e acompanha o lado do herói.
                        bodyTilt += 90.0 + Math.sin(timeSeconds * 4.2) * 4.0;
                    }
                    if (enemyActor.enemyMeshMotion != null) {
                        enemyActor.enemyMeshMotion.update(timeSeconds, enemy.isAggro(), attackPulse,
                            enemy.getDamageFlash(), enemy.isDying() ? enemy.getDeathProgress() : 0);
                    }
                    if (enemy.isDying()) {
                        double deathProg = enemy.getDeathProgress();
                        double deathScale = 1.0 - deathProg * 0.20;
                        enemyActor.node.setScaleX(enemyActor.baseScaleX * deathScale);
                        enemyActor.node.setScaleY(enemyActor.baseScaleY * deathScale);
                        enemyActor.node.setScaleZ(enemyActor.baseScaleZ * deathScale);
                        enemyActor.node.setOpacity(Math.max(0.0, 1.0 - deathProg));
                        enemyActor.bodyMotion.setAngle(bodyTilt + deathProg * 95.0);
                        place(enemyActor, screenX + attackLunge, enemy.getCurrentY() + type.getHeight() / 2.0
                                + swimBob + deathProg * 22.0,
                            enemy.getWorldX() / 4000.0, timeSeconds, enemyYaw + deathProg * 180.0, deathProg * 35.0);
                    } else {
                        enemyActor.node.setScaleX(enemyActor.baseScaleX);
                        enemyActor.node.setScaleY(enemyActor.baseScaleY);
                        enemyActor.node.setScaleZ(enemyActor.baseScaleZ);
                        enemyActor.node.setOpacity(1.0 - enemy.getDamageFlash() * 0.18);
                        enemyActor.bodyMotion.setAngle(bodyTilt);
                        place(enemyActor, screenX + attackLunge, enemy.getCurrentY() + type.getHeight() / 2.0 + swimBob,
                            enemy.getWorldX() / 4000.0, timeSeconds, enemyYaw);
                    }
                }
            }
        }

        HeroEntity hero = context.getHero();
        boolean dying = hero.isDying();
        boolean attacking = hero.isShooting() && !dying;
        Actor swimActor = actor("hero-swim", HERO_MODEL, 180, 410);
        // Meshy remains a fallback; the authored Adapa includes the merfolk tail and trident.
        if (swimActor == null) swimActor = actor("hero-swim", "characters/01_adapa_heroi_meshy", 180, 410);
        if (swimActor != null) {
            double heroX = context.getCamera().toScreenX(hero.getInterpolatedX(alpha), alpha) + HeroEntity.HW / 2.0;
            double heroY = hero.getInterpolatedY(alpha) + HeroEntity.HH / 2.0;
            double facingSign = hero.isFacingRight() ? 1 : -1;
            double facingYaw = hero.isFacingRight() ? 0 : 180;
            long now = context.getNanoTime();
            double attackProgress = hero.getAttackProgress(now);
            long damageAge = hero.getInvulnerabilityElapsedNanos(now);
            double damageRecoil = damageAge < 0 ? 0.0
                : 1.0 - smoothStep(damageAge / 220_000_000.0);
            double thrust = attacking ? attackThrustAmount(attackProgress) : 0.0;
            double speedRatio = hero.getCurrentSpeedRatio();
            double deathProgress = dying ? hero.getDeathProgress() : 0.0;
            if (swimActor.heroRigMotion != null) {
                swimActor.heroRigMotion.update(timeSeconds, speedRatio, thrust, facingSign,
                    dying, deathProgress);
            }
            if (dying) {
                swimActor.node.setOpacity(1.0);
                swimActor.bodyMotion.setAngle(18.0 * smoothStep(deathProgress));
                place(swimActor, heroX, heroY,
                    hero.getInterpolatedX(alpha) / 4000.0, timeSeconds, facingYaw, deathProgress * 18.0 * facingSign);
            } else {
                double attackLunge = thrust * 34.0 * facingSign;
                double swimStrength = swimActor.heroRigMotion != null
                    ? swimActor.heroRigMotion.swimStrength()
                    : smoothStep(Math.max(0.0, Math.min(1.0, speedRatio / 0.68)));
                double swimPhase = swimActor.heroRigMotion != null
                    ? swimActor.heroRigMotion.swimPhase() : timeSeconds * 2.4;
                double swimBob = Math.sin(swimPhase) * (0.8 + swimStrength * 0.9);
                double swimSway = Math.sin(swimPhase) * (1.2 + swimStrength * 1.4);
                double swimPitch = Math.sin(swimPhase - 0.65) * (0.6 + swimStrength * 1.0);
                double attackLean = -thrust * 22.0 * facingSign;
                double damageLean = damageRecoil * 9.0 * facingSign;
                swimActor.bodyMotion.setAngle(swimSway + swimPitch + attackLean + damageLean);
                swimActor.node.setOpacity(1.0);
                place(swimActor, heroX + attackLunge - damageRecoil * 18.0 * facingSign,
                    heroY + swimBob - damageRecoil * 4.0,
                    hero.getInterpolatedX(alpha) / 4000.0, timeSeconds, facingYaw);
            }
        }

        int guardianIndex = 0;
        for (GuardianEntity guardian : context.getGuardians()) {
            double screenX = context.getCamera().toScreenX(guardian.getWorldX(), alpha) + GuardianEntity.GW / 2.0;
            String model = modelName(guardian.getSpritePath());
            int id = guardianIndex++;
            int type = guardian.getType();
            // Escala caprichada para os Enkis como guardiões no lugar dos antigos
            double targetWidth = 160 * guardian.getScaleEnki();
            double targetHeight = 280 * guardian.getScaleEnki();
            double screenY = guardian.getWorldY() + GuardianEntity.GH / 2.0;
            if (!insideViewport(screenX, screenY, targetWidth, targetHeight)) {
                if (insidePreloadViewport(screenX, screenY, targetWidth, targetHeight)) requestModel(model);
                continue;
            }
            Actor npc = actor(id < GUARDIAN_IDS.length ? GUARDIAN_IDS[id] : "guardian-" + id,
                model, targetWidth, targetHeight);
            if (npc != null) {
                npc.node.setOpacity(Math.max(0.05, guardian.getAlphaEnki()));
                place(npc,
                    screenX,
                    guardian.getWorldY() + GuardianEntity.GH / 2.0,
                    guardian.getWorldX() / 4000.0, timeSeconds, 0);
            }
        }

        // Tabuleta Sagrada 3D flutuando no ponto de revelação da fase (APSU-G01 & APSU-A03)
        br.apsu.model.environment.SacredTabletEntity tablet = context.getSacredTablet();
        if (tablet != null && tablet.isRevealed()) {
            double screenTabX = context.getCamera().toScreenX(tablet.getWorldX());
            double screenTabY = tablet.getWorldY() + Math.sin(timeSeconds * 3.5) * 8.0;
            // APSU-P17: culling — só renderiza tabuleta 3D se visível na viewport
            String model = (tablet.getPhase() % 2 == 0)
                ? "scenery/tabuleta_sagrada_2_3d"
                : "scenery/tabuleta_sagrada_3d";
            if (insideViewport(screenTabX, screenTabY, 85, 85)) {
                Actor tabletActor = actor("sacred-tablet-" + tablet.getPhase(), model, 85, 85);
                if (tabletActor != null) {
                    tabletActor.bodyMotion.setAngle(timeSeconds * 40.0);
                    place(tabletActor, screenTabX, screenTabY, 0.4 * tablet.getRevealProgress(), timeSeconds, timeSeconds * 25.0);
                }
            } else if (insidePreloadViewport(screenTabX, screenTabY, 85, 85)) {
                requestModel(model);
            }
        }

        // Projéteis 3D (bolhas do herói e projéteis inimigos/bolas de lava - APSU-A01 & APSU-B18A)
        int bubbleIdx = 0;
        int malignIdx = 0;
        int bossBulletIdx = 0;
        if (!secondaryElementsDisabled) {
            for (br.apsu.model.environment.Projectile p : context.getProjectiles()) {
                double px = p.getInterpolatedX(alpha);
                double py = p.getInterpolatedY(alpha);
                double screenX = (state == GameContext.State.P5 || p.isArena())
                    ? px : context.getCamera().toScreenX(px, alpha);
                double projectileSize = switch (p.getType()) {
                    case HERO_BUBBLE -> 38;
                    case ENEMY_MALIGN -> ProjectileVisualAssets.ENEMY_LAVA_SIZE;
                    case BOSS_BULLET -> ProjectileVisualAssets.BOSS_LAVA_SIZE;
                };
                if (insideViewport(screenX, py, projectileSize, projectileSize)) {
                    if (p.getType() == br.apsu.model.environment.Projectile.Type.HERO_BUBBLE) {
                        String bId = "hero-bubble-" + (bubbleIdx++);
                        Actor bubble = actor(bId, "scenery/bolha_3d", 38, 38);
                        if (bubble != null) {
                            bubble.bodyMotion.setAngle(timeSeconds * 50.0);
                            place(bubble, screenX, py, 0.25, timeSeconds, 0);
                        }
                    } else if (p.getType() == br.apsu.model.environment.Projectile.Type.ENEMY_MALIGN) {
                        // APSU-A01: Malha 3D bola_de_lava_3d com rotação contínua e brilho ígneo
                        String mId = "enemy-malign-" + (malignIdx++);
                        Actor lavaBall = actor(mId, ProjectileVisualAssets.LAVA_MODEL,
                            ProjectileVisualAssets.ENEMY_LAVA_SIZE, ProjectileVisualAssets.ENEMY_LAVA_SIZE);
                        if (lavaBall != null) {
                            lavaBall.bodyMotion.setAngle(timeSeconds * ProjectileVisualAssets.LAVA_ROTATION_RATE);
                            place(lavaBall, screenX, py, 0.35, timeSeconds,
                                timeSeconds * ProjectileVisualAssets.LAVA_ROLL_RATE);
                        }
                    } else if (p.getType() == br.apsu.model.environment.Projectile.Type.BOSS_BULLET) {
                        // APSU-B18A: Boss Kullullû (P5) dispara projéteis com a malha 3D bola_de_lava_3d
                        String bbId = "boss-bullet-" + (bossBulletIdx++);
                        Actor bossLava = actor(bbId, ProjectileVisualAssets.LAVA_MODEL,
                            ProjectileVisualAssets.BOSS_LAVA_SIZE, ProjectileVisualAssets.BOSS_LAVA_SIZE);
                        if (bossLava != null) {
                            bossLava.bodyMotion.setAngle(timeSeconds * ProjectileVisualAssets.LAVA_ROTATION_RATE);
                            place(bossLava, screenX, py, 0.45, timeSeconds,
                                timeSeconds * ProjectileVisualAssets.LAVA_ROLL_RATE);
                        }
                    }
                } else if (insidePreloadViewport(screenX, py, projectileSize, projectileSize)) {
                    if (p.getType() == br.apsu.model.environment.Projectile.Type.HERO_BUBBLE) {
                        requestModel("scenery/bolha_3d");
                    } else {
                        requestModel(ProjectileVisualAssets.LAVA_MODEL);
                    }
                }
            }
        }

        BossEntity boss = context.getBoss();
        if (state == GameContext.State.P5 && boss != null && !secondaryElementsDisabled) {
            Actor bossActor = actor("boss", "characters/02_kullullu_boss", 290, 420);
            if (bossActor != null) {
                double bodyX = boss.getX() + BossEntity.BW / 2.0;
                double bodyY = boss.getY() + BossEntity.BH / 2.0;
                double phaseRate = switch (boss.getCombatPhase()) {
                    case OBSIDIANA_FRIA -> 1.1;
                    case FUSAO_VULCANICA -> 1.8;
                    case FURIA_DE_APSU -> 2.8;
                };
                double phaseTilt = switch (boss.getCombatPhase()) {
                    case OBSIDIANA_FRIA -> 2.5;
                    case FUSAO_VULCANICA -> 6.0;
                    case FURIA_DE_APSU -> 10.0;
                };
                double attackWindup = boss.isAttackTelegraphing(context.getNanoTime())
                    ? boss.getAttackTelegraphProgress(context.getNanoTime()) : 0.0;
                bossActor.bodyMotion.setAngle(Math.sin(timeSeconds * phaseRate) * phaseTilt - attackWindup * 12.0);
                place(bossActor, bodyX, bodyY, 0.5, timeSeconds, 90);
            }
        }

        updateEssentialWorldLandmarks(context, timeSeconds, alpha);
        if (!secondaryElementsDisabled) {
            updateScenery(context, timeSeconds);
        }
        finishVisibleActors();
    }

    private void finishVisibleActors() {
        for (Actor previous : visibleActors) {
            if (!previous.usedThisFrame) previous.node.setVisible(false);
        }
        java.util.List<Actor> previous = visibleActors;
        visibleActors = nextVisibleActors;
        nextVisibleActors = previous;
        nextVisibleActors.clear();
    }

    private void updateScenery(GameContext context, double timeSeconds) {
        double alpha = context.getRenderAlpha();
        int index = 0;
        for (SceneryElement element : context.getSceneryElements()) {
            String model = sceneryModel(element.getType());
            if (model == null) continue;
            double screenX = context.getCamera().toScreenX(element.getWorldX(), alpha);
            int elementIndex = index++;
            double propWidth = element.getWidth();
            double propHeight = element.getHeight();
            double roll = 0;
            if (element.getType() == SceneryElement.Type.CURRENT
                || element.getType() == SceneryElement.Type.PRESSURE_ZONE) {
                propWidth = Math.max(150, element.getWidth() * 0.9);
                propHeight = Math.max(320, element.getHeight() * 0.85);
            } else if (element.getType() == SceneryElement.Type.GEYSER) {
                propWidth = 72;
                propHeight = 190;
            } else if (element.getType() == SceneryElement.Type.CORAL) {
                propWidth = Math.max(120, element.getWidth());
                propHeight = Math.max(220, element.getHeight());
            }
            double renderWidth = Math.max(48, propWidth);
            double renderHeight = Math.max(48, propHeight);
            double centerX = screenX + element.getWidth() / 2;
            double centerY = element.getWorldY() + element.getHeight() / 2;
            if (!insideViewport(centerX, centerY, renderWidth, renderHeight)) {
                if (insidePreloadViewport(centerX, centerY, renderWidth, renderHeight)) {
                    requestModel("scenery/" + model);
                }
                continue;
            }
            String id = elementIndex < SCENERY_IDS.length ? SCENERY_IDS[elementIndex] : "scenery-" + elementIndex;
            Actor prop = actor(id, "scenery/" + model,
                renderWidth, renderHeight);
            if (prop != null) {
                prop.bodyMotion.setAngle(roll);
                place(prop, centerX,
                    centerY,
                    element.getWorldX() / 4000.0, timeSeconds, 0);
            }
        }
    }

    /**
     * Portais de saída e marcos interativos (naufrágio e baú da Fase 2) permanecem sempre ativos
     * mesmo em modo híbrido para nunca desaparecerem durante a jogabilidade.
     */
    private void updateEssentialWorldLandmarks(GameContext context, double timeSeconds, double alpha) {
        if (context.getCurrentPhase() == 2) {
            // The mesh's original built-in chest sits about 3% right and 5%
            // below its hull center. Keep the interactive reward at that exact
            // broken-midship opening after its replacement mesh is removed.
            double wreckWorldX = context.getChestWX() - WRECK_RENDER_WIDTH * 0.03;
            double wreckWorldY = context.getChestWY() - WRECK_RENDER_WIDTH * 0.05;
            double wreckX = context.getCamera().toScreenX(wreckWorldX, alpha);
            if (insideViewport(wreckX, wreckWorldY, WRECK_RENDER_WIDTH, 360)) {
                Actor wreck = actor("shipwreck", "scenery/07_navio_naufragado_elemento-cenario", WRECK_RENDER_WIDTH, 360);
                if (wreck != null) place(wreck, wreckX, wreckWorldY, .20, timeSeconds, 0);
            } else if (insidePreloadViewport(wreckX, wreckWorldY, WRECK_RENDER_WIDTH, 360)) {
                requestModel("scenery/07_navio_naufragado_elemento-cenario");
            }
            double chestX = context.getCamera().toScreenX(context.getChestWX(), alpha);
            double chestY = context.getChestWY();
            if (insideViewport(chestX, chestY, 84, 66)) {
                Actor chest = actor("chest", "scenery/06_bau_tesouro_elemento-cenario", 84, 66);
                if (chest != null) place(chest, chestX, context.getChestWY(), .26, timeSeconds, 0);
            } else if (insidePreloadViewport(chestX, chestY, 84, 66)) {
                requestModel("scenery/06_bau_tesouro_elemento-cenario");
            }
            if (!context.isChestOpen() && context.getTabletsCollected() < 2) {
                double tabX = chestX;
                double tabY = context.getChestWY() - 45 + Math.sin(timeSeconds * 3.5) * 8;
                if (insideViewport(tabX, tabY, 65, 65)) {
                    Actor chestTab = actor("chest-tablet", "scenery/tabuleta_sagrada_3d", 65, 65);
                    if (chestTab != null) {
                        chestTab.bodyMotion.setAngle(timeSeconds * 35.0);
                        place(chestTab, tabX, tabY, .27, timeSeconds, 0);
                    }
                } else if (insidePreloadViewport(tabX, tabY, 65, 65)) {
                    requestModel("scenery/tabuleta_sagrada_3d");
                }
            }
        }
        // Marco de descida: portal atlante renderizado como objeto 3D circular.
        if (context.getCurrentPhase() >= 1 && context.getCurrentPhase() <= 4) {
            double exitX = context.getCamera().toScreenX(3900, alpha);
            String exitModel = context.getTabletsCollected() >= context.getCurrentPhase()
                ? "scenery/15_portal_ativado_3d" : "scenery/15_portal_atlantica_3d";
            if (insideViewport(exitX, VIEW_H / 2, 220, 220)) {
                Actor exitMarker = actor("phase-descent", exitModel, 220, 220);
                if (exitMarker != null) {
                    exitMarker.bodyMotion.setAngle(timeSeconds * 30.0);
                    place(exitMarker, exitX, VIEW_H / 2.0, .8, timeSeconds, 0, 0);
                }
            } else if (insidePreloadViewport(exitX, VIEW_H / 2, 220, 220)) {
                requestModel(exitModel);
            }
        }
    }

    static String sceneryModel(SceneryElement.Type type) {
        return switch (type) {
            case CURRENT, PRESSURE_ZONE -> "16_corrente_abissal_3d";
            case MOVING_OBSTACLE -> "13_obstaculo_abissal";
            case GEYSER -> "14_geiser_hidrotermal_3d";
            case LAVA_POOL -> "17_piscina_lava_3d";
            case VOLCANIC_ROCK -> "12_obstaculo_vulcanico";
            case CORAL -> "15_coral_colisao_3d";
            default -> null;
        };
    }

    Actor actor(String id, String modelName, double targetWidth, double targetHeight) {
        if (failedModels.contains(modelName)) return null;
        Color tint = paletteTint(contextPhase(), id);
        Actor current = actorsById.get(id);
        if (current != null && current.modelName.equals(modelName)
            && current.targetWidth == targetWidth && current.targetHeight == targetHeight) {
            if (current.tint.equals(tint)) {
                return current;
            }
            // Quando apenas o tint muda (ex: transicao de fase ou iluminacao),
            // atualiza os PhongMaterials in-place sem descartar nem recriar os nos 3D.
            ObjModelLoader.Model template = modelTemplates.get(modelName);
            if (template != null) {
                var templateChildren = template.node().getChildren();
                var nodeChildren = current.node.getChildren();
                for (int i = 0; i < nodeChildren.size() && i < templateChildren.size(); i++) {
                    MeshView targetView = (MeshView) nodeChildren.get(i);
                    MeshView sourceView = (MeshView) templateChildren.get(i);
                    PhongMaterial sourceMat = (PhongMaterial) sourceView.getMaterial();
                    PhongMaterial targetMat = (PhongMaterial) targetView.getMaterial();
                    if (sourceMat != null && targetMat != null) {
                        targetMat.setDiffuseColor(ObjModelLoader.multiply(sourceMat.getDiffuseColor(), tint));
                    }
                }
                current.tint = tint;
                return current;
            }
        }
        try {
            ObjModelLoader.Model template = modelTemplates.get(modelName);
            if (template == null) {
                CompletableFuture<ObjModelLoader.Model> pending = requestModel(modelName);
                if (!pending.isDone()) {
                    // Mantém o portal anterior visível enquanto o portal ativado termina de carregar.
                    if (current != null && "phase-descent".equals(id)) return current;
                    return null;
                }
                pendingModels.remove(modelName);
                template = pending.join();
                modelTemplates.put(modelName, template);
            }
            if (current != null) {
                current.node.setVisible(false);
                (current.modelName.startsWith("scenery/") ? scenery : actors).getChildren().remove(current.node);
                actorsById.remove(id);
            }
            boolean animateHeroMeshes = "hero-swim".equals(id) && HERO_MODEL.equals(modelName);
            boolean animateRayWings = "11_arraiao_abissal".equals(modelName);
            boolean enemyMeshActor = id.startsWith("enemy-");
            boolean animateEnemyMeshes = enemyMeshActor && (
                modelName.contains("peixe_sombrio") || modelName.contains("enguia")
                    || modelName.contains("medusa") || modelName.contains("leviata")
                    || modelName.contains("polvo"));
            ObjModelLoader.Model model = ObjModelLoader.instance(template, targetWidth, targetHeight, tint,
                animateHeroMeshes || animateRayWings || animateEnemyMeshes);
            Actor loaded = new Actor(modelName, model.node(), targetWidth, targetHeight, tint);
            if (animateHeroMeshes) loaded.heroRigMotion = new HeroRigMotion(loaded.node, targetHeight);
            if (animateRayWings) loaded.rayWingMotion = new RayWingMotion(loaded.node);
            if (animateEnemyMeshes) loaded.enemyMeshMotion = EnemyMeshMotion.create(modelName, loaded.node);
            loaded.node.setVisible(false);
            actorsById.put(id, loaded);
            (modelName.startsWith("scenery/") ? scenery : actors).getChildren().add(loaded.node);
            return loaded;
        } catch (RuntimeException error) {
            Throwable cause = error instanceof CompletionException && error.getCause() != null
                ? error.getCause() : error;
            System.err.println("[GFX] Falha ao carregar " + modelName + ": " + cause.getMessage());
            failedModels.add(modelName);
            actorsById.remove(id);
            return null;
        }
    }

    Actor getActor(String id) { return actorsById.get(id); }
    Group getActorNode(String id) { Actor a = actorsById.get(id); return a != null ? a.node : null; }
    Color getActorTint(String id) { Actor a = actorsById.get(id); return a != null ? a.tint : null; }
    void setActivePhase(int phase) { this.activePhase = phase; }

    /**
     * APSU-P17: Purga nós 3D transitórios ao trocar de fase (cenários, inimigos, projéteis).
     * Evita acúmulo de MeshViews invisíveis no Scene Graph do JavaFX, garantindo
     * que cada fase renderize em tempo real apenas o que o jogador vê.
     */
    void onPhaseTransition(int newPhase) {
        java.util.Iterator<Map.Entry<String, Actor>> it = actorsById.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Actor> entry = it.next();
            String id = entry.getKey();
            Actor actor = entry.getValue();
            boolean isGameplayHero = "hero-swim".equals(id) || "hero-attack".equals(id) || "hero".equals(id);
            if (!isGameplayHero) {
                if (actor.node != null) {
                    actor.node.setVisible(false);
                    scenery.getChildren().remove(actor.node);
                    actors.getChildren().remove(actor.node);
                }
                it.remove();
            }
        }
        for (Actor actor : visibleActors) {
            if (actor != null && actor.node != null) {
                boolean isGameplayHero = "hero-swim".equals(actor.modelName) || "hero-attack".equals(actor.modelName) || actor.modelName.contains("adapa");
                if (!isGameplayHero || actor.node.getTranslateX() >= VIEW_W * 0.8) {
                    actor.node.setVisible(false);
                }
            }
        }
        visibleActors.removeIf(a -> !actorsById.containsValue(a));
        nextVisibleActors.clear();
        preloadPhaseModels(newPhase);
    }

    /** Pré-carrega em segundo plano os modelos da fase ativa para evitar sumiços no viewport. */
    private void preloadPhaseModels(int phase) {
        switch (phase) {
            case 1 -> {
                requestModel("characters/03_enki_npc");
                requestModel("characters/peixe_sombrio_meshy");
                requestModel("characters/enguia_abissal_meshy");
                requestModel("characters/04_inimigo_medusa_eletrica");
                requestModel("characters/04_inimigo_caranguejo_blindado");
                requestModel("scenery/tabuleta_sagrada_3d");
                requestModel("scenery/14_geiser_hidrotermal_3d");
                requestModel("scenery/15_coral_colisao_3d");
                requestModel("scenery/15_portal_atlantica_3d");
                requestModel("scenery/15_portal_ativado_3d");
            }
            case 2 -> {
                requestModel("characters/03_enki_var_celestial");
                requestModel("characters/04_inimigo_caranguejo_blindado");
                requestModel("characters/04_inimigo_medusa_eletrica");
                requestModel("characters/enguia_abissal_meshy");
                requestModel("scenery/07_navio_naufragado_elemento-cenario");
                requestModel("scenery/06_bau_tesouro_elemento-cenario");
                requestModel("scenery/tabuleta_sagrada_3d");
                requestModel("scenery/tabuleta_sagrada_2_3d");
                requestModel("scenery/14_geiser_hidrotermal_3d");
                requestModel("scenery/15_coral_colisao_3d");
                requestModel("scenery/15_portal_atlantica_3d");
                requestModel("scenery/15_portal_ativado_3d");
            }
            case 3 -> {
                requestModel("characters/03_enki_var_eremita");
                requestModel("characters/peixe_sombrio_meshy");
                requestModel("characters/enguia_abissal_meshy");
                requestModel("characters/04_inimigo_medusa_eletrica");
                requestModel("characters/04_inimigo_caranguejo_blindado");
                requestModel("scenery/tabuleta_sagrada_3d");
                requestModel("scenery/16_corrente_abissal_3d");
                requestModel("scenery/13_obstaculo_abissal");
                requestModel("scenery/14_geiser_hidrotermal_3d");
                requestModel("scenery/15_coral_colisao_3d");
                requestModel("scenery/15_portal_atlantica_3d");
                requestModel("scenery/15_portal_ativado_3d");
            }
            case 4 -> {
                requestModel("characters/03_enki_var_celestial");
                requestModel("characters/11_arraiao_abissal");
                requestModel("characters/peixe_sombrio_meshy");
                requestModel("characters/04_inimigo_medusa_eletrica");
                requestModel("characters/12_leviata_menor");
                requestModel("characters/19_polvo_abissal_inimigo");
                requestModel("scenery/tabuleta_sagrada_2_3d");
                requestModel("scenery/17_piscina_lava_3d");
                requestModel("scenery/12_obstaculo_vulcanico");
                requestModel("scenery/13_obstaculo_abissal");
                requestModel("scenery/16_corrente_abissal_3d");
                requestModel("scenery/14_geiser_hidrotermal_3d");
                requestModel("scenery/15_coral_colisao_3d");
                requestModel("scenery/15_portal_atlantica_3d");
                requestModel("scenery/15_portal_ativado_3d");
            }
            case 5 -> {
                requestModel("characters/02_kullullu_boss");
                requestModel(ProjectileVisualAssets.LAVA_MODEL);
                requestModel("scenery/bolha_3d");
                requestModel("scenery/tabuleta_sagrada_3d");
            }
        }
    }

    /** Verifica se todas as cargas pendentes já concluíram (usado em inspeções determinísticas). */
    public boolean hasPendingModelLoads() {
        for (CompletableFuture<ObjModelLoader.Model> future : pendingModels.values()) {
            if (!future.isDone()) return true;
        }
        return false;
    }

    private int contextPhase() {
        return Math.max(1, Math.min(5, activePhase));
    }

    static double attackThrustAmount(double progress) {
        double t = Math.max(0.0, Math.min(1.0, progress));
        if (t < 0.20) return -0.18 * smoothStep(t / 0.20);
        if (t < 0.48) return -0.18 + 1.18 * smoothStep((t - 0.20) / 0.28);
        if (t < 0.62) return 1.0;
        return 1.0 - smoothStep((t - 0.62) / 0.38);
    }

    private static double smoothStep(double t) {
        double clamped = Math.max(0.0, Math.min(1.0, t));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }

    private int activePhase = 1;

    static Color paletteTint(int phase, String actorId) {
        PhasePalette palette = PHASE_PALETTES[Math.max(0, Math.min(4, phase - 1))];
        if (actorId.equals("boss")) return palette.boss();
        if (actorId.equals("chest") || actorId.equals("phase-descent")
            || actorId.startsWith("guardian-") || actorId.equals("phase-intro-enki")
            || actorId.startsWith("enemy-malign-") || actorId.startsWith("boss-bullet-")) return palette.accent();
        if (actorId.startsWith("enemy-")) return palette.enemy();
        if (actorId.contains("hero")) return palette.character();
        return palette.prop();
    }

    private CompletableFuture<ObjModelLoader.Model> requestModel(String modelName) {
        if (modelTemplates.containsKey(modelName)) return CompletableFuture.completedFuture(modelTemplates.get(modelName));
        return pendingModels.computeIfAbsent(modelName, name -> CompletableFuture.supplyAsync(() -> {
            long loadStart = PERF_LOG ? System.nanoTime() : 0;
            try {
                ObjModelLoader.Model loaded = ObjModelLoader.load(name, 1, 1);
                if (PERF_LOG) System.out.printf(java.util.Locale.ROOT,
                    "[PERF] OBJ async %s: %.1f ms%n", name,
                    (System.nanoTime() - loadStart) / 1_000_000.0);
                return loaded;
            } catch (IOException error) {
                throw new CompletionException(error);
            }
        }, modelLoader));
    }

    private void place(Actor actor, double centerX, double centerY, double phase, double time, double yaw) {
        place(actor, centerX, centerY, phase, time, yaw, 0);
    }

    private void place(Actor actor, double centerX, double centerY, double phase, double time, double yaw, double pitch) {
        // A câmera já está posicionada no centro da viewport (683, 384), e a
        // projeção perspectiva foi calibrada para coordenadas de tela. Subtrair
        // esse centro aqui deslocava todos os modelos para fora da SubScene.
        actor.node.setTranslateX(centerX + shakeX);
        actor.node.setTranslateY(centerY + shakeY);
        actor.node.setTranslateZ(phase * 2.0);
        actor.yaw.setAngle(180 + yaw);
        actor.pitch.setAngle(Math.max(-20, Math.min(20, pitch)));
        if (!actor.usedThisFrame) {
            actor.usedThisFrame = true;
            nextVisibleActors.add(actor);
        }
        if (!actor.node.isVisible()) actor.node.setVisible(true);
    }

    private String modelName(String spritePath) {
        return modelNames.computeIfAbsent(spritePath, path -> {
            String name = toModelName(path);
            if (path.startsWith("sprites/scenery/")) return "scenery/" + name;
            if (path.startsWith("sprites/adapa/") || path.startsWith("sprites/kullullu/")) {
                return "characters/" + name;
            }
            return name;
        });
    }

    private static String toModelName(String spritePath) {
        String name = spritePath.substring(spritePath.lastIndexOf('/') + 1);
        int extension = name.lastIndexOf('.');
        return extension < 0 ? name : name.substring(0, extension);
    }

    private static String[] createIds(String prefix, int count) {
        String[] ids = new String[count];
        for (int i = 0; i < count; i++) ids[i] = prefix + i;
        return ids;
    }

    static boolean insideViewport(double centerX, double width) {
        return insideViewport(centerX, VIEW_H / 2, width, VIEW_H);
    }

    static boolean insidePreloadViewport(double centerX, double width) {
        return insidePreloadViewport(centerX, VIEW_H / 2, width, VIEW_H);
    }

    static boolean insideViewport(double centerX, double centerY, double width, double height) {
        return centerX + width / 2 >= 0 && centerX - width / 2 <= VIEW_W
            && centerY + height / 2 >= 0 && centerY - height / 2 <= VIEW_H;
    }

    static boolean insidePreloadViewport(double centerX, double centerY, double width, double height) {
        return centerX + width / 2 >= -180 && centerX - width / 2 <= VIEW_W + 180
            && centerY + height / 2 >= -180 && centerY - height / 2 <= VIEW_H + 180;
    }
}
