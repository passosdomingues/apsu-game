package br.apsu.graphics;

import br.apsu.model.enemy.EnemyType;

/** Maps each authored enemy's forward axis to the player-facing side of the arena. */
final class EnemyFacing {
    static final double DEFAULT_YAW = 54.0;
    private static final double TURNED_YAW = DEFAULT_YAW + 180.0;

    private EnemyFacing() {}

    /** @param enemyIsRightOfHero true when the enemy is to the hero's right. */
    static double yawTowardHero(EnemyType type, boolean enemyIsRightOfHero) {
        return switch (type) {
            // These meshes face +X. Turn them toward the hero on either side.
            case PEIXE, ENGUIA, ARRAIAO, LEVIATA -> enemyIsRightOfHero ? DEFAULT_YAW : TURNED_YAW;
            // Radial/forward-facing meshes have no left/right profile to flip.
            case MEDUSA, CARANGUEJO, POLVO_ABISSAL -> DEFAULT_YAW;
        };
    }

    /** Mirrors side-view fallback sprites whose authored nose points toward +X. */
    static boolean shouldMirrorSprite(EnemyType type, boolean enemyIsRightOfHero) {
        return switch (type) {
            case PEIXE, ENGUIA, ARRAIAO, LEVIATA -> enemyIsRightOfHero;
            case MEDUSA, CARANGUEJO, POLVO_ABISSAL -> false;
        };
    }

    /** Keeps a small dead zone before detection, then turns immediately with the hero. */
    static boolean enemyIsRightOfHero(double enemyCenterX, double heroCenterX,
                                      boolean previousDirection, boolean hasDetectedHero) {
        double heroDelta = heroCenterX - enemyCenterX;
        if (hasDetectedHero) return heroDelta < 0;
        if (heroDelta < -36) return true;
        if (heroDelta > 36) return false;
        return previousDirection;
    }
}
