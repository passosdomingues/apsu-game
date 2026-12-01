package br.apsu.audio;

import br.apsu.model.environment.OceanDepthProfile;
import javafx.scene.media.AudioClip;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

import java.net.URL;
import java.util.EnumMap;
import java.util.Map;

/** Adaptador JavaFX: AudioClip para efeitos curtos e MediaPlayer para música em loop. */
final class JavaFxAudioOutput implements AudioOutput {
    private final boolean enabled;
    private final Map<AudioCue, AudioClip> effects = new EnumMap<>(AudioCue.class);
    private final Map<String, Long> lastEffectAt = new java.util.HashMap<>();
    private MediaPlayer currentMusic;

    private static final double MUSIC_VOLUME = 0.78;

    JavaFxAudioOutput(boolean enabled) {
        this.enabled = enabled;
        if (enabled) loadAssets();
    }

    private void loadAssets() {
        Map<String, AudioClip> clipsByAsset = new java.util.HashMap<>();
        for (AudioCue cue : AudioCue.values()) {
            String asset = asset(cue);
            AudioClip clip = clipsByAsset.get(asset);
            if (clip == null) {
                // One shared short clip per cue asset avoids loading five
                // depth-specific copies into JavaFX Media at startup. Music
                // remains phase-specific; effect depth is expressed by gain.
                clip = load("/audio/" + asset + ".wav");
                if (clip != null) clipsByAsset.put(asset, clip);
            }
            if (clip != null) effects.put(cue, clip);
        }
    }

    private AudioClip load(String path) {
        try {
            URL resource = getClass().getResource(path);
            return resource == null ? null : new AudioClip(resource.toExternalForm());
        } catch (Exception error) {
            System.err.println("[AUDIO] Não foi possível carregar efeito " + path + ": " + error.getMessage());
            return null;
        }
    }

    @Override public void playEffect(AudioCue cue, OceanDepthProfile depth) {
        if (!enabled || cue == null || depth == null) return;
        AudioClip clip = effects.get(cue);
        if (clip != null) try {
            String asset = asset(cue);
            long now = System.nanoTime();
            long last = lastEffectAt.getOrDefault(asset, Long.MIN_VALUE / 2);
            // Suppress duplicate same-cue overlaps (e.g. several hit events
            // arriving in one update); keep attack cadence and menu taps intact.
            if (clip.isPlaying() || now - last < 70_000_000L) return;
            lastEffectAt.put(asset, now);
            double effectiveGain = (cue == AudioCue.VICTORY || cue == AudioCue.GAME_OVER)
                ? gain(cue)
                : gain(cue) * depthGain(depth);
            clip.play(effectiveGain);
        }
        catch (RuntimeException ignored) { }
    }

    @Override public void playMusic(OceanDepthProfile depth, boolean bossMode) {
        if (!enabled) return;
        startMusic(depth, bossMode, true, false);
    }

    @Override public void changeMusic(OceanDepthProfile depth, boolean bossMode, boolean resume) {
        if (!enabled) return;
        startMusic(depth, bossMode, resume, false);
    }

    @Override public void stopMusic() {
        if (currentMusic != null) {
            currentMusic.stop();
            currentMusic.dispose();
            currentMusic = null;
        }
    }

    private void startMusic(OceanDepthProfile depth, boolean bossMode, boolean resume, boolean useOriginalFallback) {
        if (depth == null) return;
        stopMusic();

        String generatedPath = bossMode
            ? "/audio/generated/boss/" + key(depth) + ".wav"
            : "/audio/generated/" + key(depth) + "/fase" + depth.getPhase() + ".wav";
        String selectedPath = useOriginalFallback ? "/audio/apsu-theme.wav" : generatedPath;
        URL resource = getClass().getResource(selectedPath);
        if (resource == null && !useOriginalFallback) {
            System.err.println("[AUDIO] Faixa ausente: " + selectedPath + "; tentando a faixa original.");
            startMusic(depth, bossMode, resume, true);
            return;
        }
        if (resource == null) {
            System.err.println("[AUDIO] Nenhuma faixa de música disponível para " + depth + ".");
            return;
        }

        try {
            MediaPlayer player = new MediaPlayer(new Media(resource.toExternalForm()));
            currentMusic = player;
            player.setCycleCount(MediaPlayer.INDEFINITE);
            player.setVolume(MUSIC_VOLUME * depthGain(depth));
            player.setOnReady(() -> {
                if (currentMusic == player && resume) {
                    if (player.getStatus() == MediaPlayer.Status.READY) player.play();
                    System.out.println("[AUDIO] Trilha ativa: " + selectedPath
                        + " (volume " + Math.round(MUSIC_VOLUME * depthGain(depth) * 100) + "%).");
                }
            });
            player.setOnError(() -> {
                if (currentMusic != player) return;
                String message = player.getError() == null ? "erro de reprodução" : player.getError().getMessage();
                System.err.println("[AUDIO] Falha na faixa " + selectedPath + ": " + message);
                player.dispose();
                currentMusic = null;
                if (!useOriginalFallback) startMusic(depth, bossMode, resume, true);
            });
        } catch (RuntimeException error) {
            System.err.println("[AUDIO] Não foi possível iniciar " + selectedPath + ": " + error.getMessage());
            currentMusic = null;
            if (!useOriginalFallback) startMusic(depth, bossMode, resume, true);
        }
    }

    private static String key(OceanDepthProfile profile) {
        return profile.name().toLowerCase().replace('_', '-');
    }

    /** Asset names belong to this output adapter; gameplay emits only AudioCue values. */
    static String asset(AudioCue cue) {
        return switch (cue) {
            case MENU_NAVIGATE -> "menu-navigate";
            case MENU_CONFIRM -> "menu-confirm";
            case DIALOGUE_ADVANCE, PICKUP -> "collect";
            case ATTACK -> "shoot";
            case ENEMY_DAMAGED -> "enemy-damaged";
            case ENEMY_DEFEATED -> "collect";
            case BOSS_DAMAGED, BOSS_PHASE -> "boss-hit";
            case HERO_DAMAGED -> "hurt";
            case GAME_OVER -> "game-over";
            case VICTORY -> "victory";
            case ECHO_PING -> "echo-ping";
        };
    }

    static double gain(AudioCue cue) {
        return switch (cue) {
            case MENU_NAVIGATE -> 0.16;
            case MENU_CONFIRM -> 0.25;
            case DIALOGUE_ADVANCE -> 0.20;
            case PICKUP -> 0.34;
            case ATTACK -> 0.26;
            case ENEMY_DAMAGED -> 0.30;
            case ENEMY_DEFEATED -> 0.22;
            case BOSS_DAMAGED -> 0.36;
            case BOSS_PHASE -> 0.30;
            case HERO_DAMAGED -> 0.44;
            case GAME_OVER -> 0.85;
            case VICTORY -> 0.85;
            case ECHO_PING -> 0.32;
        };
    }

    private static double depthGain(OceanDepthProfile profile) {
        return switch (profile) {
            case COASTAL -> 1.00;
            case DEEP_REEF -> 0.94;
            case ABYSSAL_PLAIN -> 0.88;
            case HYDROTHERMAL_VENT -> 0.82;
            case HADAL_TRENCH -> 0.76;
        };
    }
}
