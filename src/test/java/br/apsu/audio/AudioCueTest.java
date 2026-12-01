package br.apsu.audio;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class AudioCueTest {
    @Test
    void everySemanticCueHasAnAdapterMappingAndUsableGain() {
        Set<String> assets = Set.of("shoot", "collect", "hurt", "boss-hit", "victory", "game-over",
            "menu-navigate", "menu-confirm", "enemy-damaged", "echo-ping");
        for (AudioCue cue : AudioCue.values()) {
            assertTrue(JavaFxAudioOutput.gain(cue) > 0 && JavaFxAudioOutput.gain(cue) <= 1, cue.name());
            assertTrue(assets.contains(JavaFxAudioOutput.asset(cue)), cue.name());
        }
    }

    @Test
    void keepsGameplayEventsSemanticallyDistinct() {
        assertNotEquals(JavaFxAudioOutput.asset(AudioCue.MENU_NAVIGATE), JavaFxAudioOutput.asset(AudioCue.MENU_CONFIRM));
        assertNotEquals(JavaFxAudioOutput.asset(AudioCue.ATTACK), JavaFxAudioOutput.asset(AudioCue.ENEMY_DAMAGED));
        assertNotEquals(AudioCue.ATTACK, AudioCue.ENEMY_DEFEATED);
        assertNotEquals(AudioCue.BOSS_DAMAGED, AudioCue.BOSS_PHASE);
        assertNotEquals(JavaFxAudioOutput.asset(AudioCue.GAME_OVER), JavaFxAudioOutput.asset(AudioCue.VICTORY));
        assertNotNull(getClass().getResource("/audio/game-over.wav"));
        assertNotNull(getClass().getResource("/audio/victory.wav"));
        assertNotNull(getClass().getResource("/audio/generated/coastal/fase1.wav"));
        assertNotNull(getClass().getResource("/audio/generated/deep-reef/fase2.wav"));
        assertNotNull(getClass().getResource("/audio/generated/abyssal-plain/fase3.wav"));
        assertNotNull(getClass().getResource("/audio/generated/hydrothermal-vent/fase4.wav"));
        assertNotNull(getClass().getResource("/audio/generated/hadal-trench/fase5.wav"));
        assertNotNull(getClass().getResource("/audio/generated/boss/hadal-trench.wav"));
        assertEquals(Set.of("ATTACK", "ENEMY_DAMAGED", "ENEMY_DEFEATED"),
            java.util.Arrays.stream(AudioCue.values()).map(Enum::name)
                .filter(n -> n.startsWith("ENEMY") || n.equals("ATTACK"))
                .collect(Collectors.toSet()));
    }

}
