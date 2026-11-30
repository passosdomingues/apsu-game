package br.apsu.model.enemy;

/**
 * Entidade de inimigo comum com ciclo de vida e animação de derrota.
 */
public class EnemyEntity {
    public static final double DEATH_DURATION = 0.65; // 650ms de animação de morte fluida
    private static final double ALERT_DELAY = 0.28;
    private static final double ATTACK_ANIMATION_DURATION = 0.46;
    private static final double DAMAGE_FLASH_DURATION = 0.26;

    private EnemyType type;
    private double worldX, homeX, baseY, currentY;
    private double speed, amplitude;
    private double alertTime, attackTime, attackTelegraphTime, damageTime;
    private boolean attackReady;
    private boolean aggro;
    private boolean alive = true;
    private boolean dying = false;
    private double deathTimer = 0.0;
    private long lastShotTime = 0;
    private int hp = 1;
    private int maxHp = 1;

    public EnemyEntity(EnemyType type, double worldX, double baseY, double speed, double amplitude) {
        this.type = type;
        this.worldX = worldX;
        this.homeX = worldX;
        this.baseY = baseY;
        this.currentY = baseY;
        this.speed = speed;
        this.amplitude = amplitude;
        this.maxHp = switch (type) {
            case LEVIATA -> 12; // subchefe épico da Fase 4
            case CARANGUEJO, POLVO_ABISSAL, ARRAIAO -> 5; // inimigos blindados/resistentes
            default -> 3; // Peixe, Enguia, Medusa: precisam de 3 tiros (nunca morrem com 1 tiro)
        };
        this.hp = this.maxHp;
    }

    public void update(double dt, double time, double threatMult) {
        tickVisualTimers(dt);
        if (dying) {
            deathTimer += dt;
            currentY += 2.0; // afunda suavemente nas profundezas oceânicas
            if (deathTimer >= DEATH_DURATION) {
                dying = false;
            }
            return;
        }
        if (!alive) return;
        currentY = baseY + Math.sin(time * speed * threatMult + worldX * 0.008) * amplitude;
    }

    /** Acende o estado de alerta e persegue o herói depois de um breve telegráfo. */
    public void updateAggressive(double dt, double time, double threatMult,
                                 double targetX, double targetY,
                                 double detectionRange, double releaseRange, double chaseSpeed) {
        tickVisualTimers(dt);
        if (dying) {
            deathTimer += dt;
            currentY += 2.0;
            if (deathTimer >= DEATH_DURATION) dying = false;
            return;
        }
        if (!alive) return;

        double centerX = worldX + type.getWidth() * 0.5;
        double centerY = baseY + type.getHeight() * 0.5;
        double dx = targetX - centerX;
        double dy = targetY - centerY;
        if (!aggro && Math.abs(dx) <= detectionRange && Math.abs(dy) <= 260) {
            aggro = true;
            alertTime = 0;
        } else if (aggro && (Math.abs(dx) > releaseRange || Math.abs(dy) > 420)) {
            aggro = false;
            alertTime = 0;
            attackTelegraphTime = 0;
            attackReady = false;
        }

        if (aggro) {
            alertTime += dt;
            if (alertTime >= ALERT_DELAY && Math.abs(dx) > 58) {
                double step = Math.min(Math.abs(dx) - 58, chaseSpeed * dt);
                worldX += Math.copySign(step, dx);
                worldX = Math.max(homeX - 300, Math.min(homeX + 300, worldX));
            }
        }
        double bob = Math.sin(time * speed * threatMult + worldX * 0.008);
        currentY = baseY + bob * amplitude * (aggro ? 0.62 : 1.0);
    }

    private void tickVisualTimers(double dt) {
        double safeDt = Math.max(0, Math.min(0.1, dt));
        attackTime = Math.max(0, attackTime - safeDt);
        damageTime = Math.max(0, damageTime - safeDt);
        if (attackTelegraphTime > 0) {
            attackTelegraphTime = Math.max(0, attackTelegraphTime - safeDt);
            if (attackTelegraphTime == 0) attackReady = true;
        }
    }

    public void update(double time, double threatMult) {
        update(1.0 / 60.0, time, threatMult);
    }

    public EnemyType getType() { return type; }
    public double getWorldX() { return worldX; }
    public double getHomeX() { return homeX; }
    public double getBaseY() { return baseY; }
    public double getCurrentY() { return currentY; }
    public double getSpeed() { return speed; }
    public double getAmplitude() { return amplitude; }
    public boolean isAggro() { return aggro; }
    public double getAwareness() { return aggro ? Math.min(1.0, alertTime / ALERT_DELAY) : 0.0; }
    public void prepareAttack() {
        if (alive && !dying && aggro && attackTime <= 0 && attackTelegraphTime <= 0 && !attackReady) {
            attackTelegraphTime = ATTACK_ANIMATION_DURATION;
        }
    }
    public boolean isPreparingAttack() { return attackTelegraphTime > 0; }
    public boolean consumeAttackReady() {
        if (!attackReady) return false;
        attackReady = false;
        return true;
    }
    /** Starts the recoil/recovery phase after the projectile leaves the enemy. */
    public void beginAttack() {
        if (alive && !dying) attackTime = ATTACK_ANIMATION_DURATION;
    }
    public double getAttackPulse() {
        if (attackTelegraphTime > 0) {
            double progress = 1.0 - attackTelegraphTime / ATTACK_ANIMATION_DURATION;
            return Math.sin(Math.PI * 0.5 * Math.max(0, Math.min(1, progress)));
        }
        if (attackTime > 0) {
            double progress = 1.0 - attackTime / ATTACK_ANIMATION_DURATION;
            return Math.cos(Math.PI * 0.5 * Math.max(0, Math.min(1, progress)));
        }
        return 0;
    }
    public double getDamageFlash() { return Math.max(0, Math.min(1, damageTime / DAMAGE_FLASH_DURATION)); }
    public boolean isAlive() { return alive; }
    public void setAlive(boolean alive) {
        this.alive = alive;
        if (!alive) {
            this.dying = false;
        }
    }
    public boolean isDying() { return dying; }
    public double getDeathProgress() {
        return dying ? Math.min(1.0, deathTimer / DEATH_DURATION) : 0.0;
    }
    public long getLastShotTime() { return lastShotTime; }
    public void setLastShotTime(long t) { this.lastShotTime = t; }
    public int getHp() { return hp; }
    public int getMaxHp() { return maxHp; }
    public void setHp(int hp) {
        this.hp = hp;
        if (this.hp <= 0 && alive) {
            this.alive = false;
            this.dying = true;
            this.deathTimer = 0.0;
        }
    }
    public void takeDamage(int dmg) {
        this.hp = Math.max(0, this.hp - dmg);
        this.damageTime = DAMAGE_FLASH_DURATION;
        if (this.hp <= 0 && alive) {
            this.alive = false;
            this.dying = true;
            this.deathTimer = 0.0;
            this.aggro = false;
            this.attackTime = 0;
            this.attackTelegraphTime = 0;
            this.attackReady = false;
        }
    }
}
