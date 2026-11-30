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
            // These meshes were authored with their nose pointing toward -X.
            case PEIXE -> enemyIsRightOfHero ? TURNED_YAW : DEFAULT_YAW;
            // These meshes were authored with their nose pointing toward +X.
            case ENGUIA, ARRAIAO, LEVIATA -> enemyIsRightOfHero ? DEFAULT_YAW : TURNED_YAW;
            // Radial/forward-facing meshes have no left/right profile to flip.
            case MEDUSA, CARANGUEJO, POLVO_ABISSAL -> DEFAULT_YAW;
        };
    }
}
