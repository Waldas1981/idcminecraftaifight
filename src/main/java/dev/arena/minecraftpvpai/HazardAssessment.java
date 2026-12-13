package dev.arena.minecraftpvpai;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Short-horizon local hazard checks using only client-visible blocks and projectile entities. */
record HazardAssessment(boolean burning, boolean inLava, boolean inCobweb,
                        boolean nearbyHeat, boolean explosiveThreat, boolean projectileThreat,
                        BlockPos cobwebPosition, Vec3 escapeDirection) {
    private static final Direction[] HORIZONTAL_DIRECTIONS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };
    private static final double CRYSTAL_DANGER_RANGE = 5.0D;
    private static final double PROJECTILE_LOOKAHEAD_TICKS = 10.0D;

    static HazardAssessment assess(ClientLevel level, Player player) {
        BlockPos feet = player.blockPosition();
        BlockPos body = BlockPos.containing(player.getX(), player.getY() + 0.9D, player.getZ());
        BlockPos head = body.above();

        boolean burning = player.isOnFire();
        boolean inLava = player.isInLava()
                || isLava(level.getBlockState(feet))
                || isLava(level.getBlockState(body));
        BlockPos cobweb = level.getBlockState(feet).is(Blocks.COBWEB) ? feet
                : level.getBlockState(body).is(Blocks.COBWEB) ? body
                : level.getBlockState(head).is(Blocks.COBWEB) ? head
                : null;
        boolean nearbyHeat = hasNearbyHeat(level, feet);
        Vec3 environmentalEscape = findEscapeDirection(level, feet, inLava || cobweb != null || nearbyHeat);

        Vec3 crystalEscape = Vec3.ZERO;
        boolean crystalThreat = false;
        double closestCrystalDistance = CRYSTAL_DANGER_RANGE;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof EndCrystal)) continue;
            double distance = player.distanceTo(entity);
            if (distance < closestCrystalDistance) {
                Vec3 away = horizontal(player.position().subtract(entity.position()));
                if (away.lengthSqr() > 0.0001D) crystalEscape = away.normalize();
                closestCrystalDistance = distance;
                crystalThreat = true;
            }
        }

        Vec3 projectileEscape = Vec3.ZERO;
        boolean projectileThreat = false;
        double soonestProjectile = PROJECTILE_LOOKAHEAD_TICKS;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof AbstractArrow arrow) || !arrow.isAlive()) continue;
            Vec3 velocity = arrow.getDeltaMovement();
            double speedSquared = velocity.lengthSqr();
            if (speedSquared < 0.0004D) continue;

            // Linear prediction is only a short local heuristic; gravity, drag and server correction
            // make longer predictions unreliable.
            Vec3 relative = arrow.position().subtract(player.position().add(0.0D, 0.9D, 0.0D));
            double time = -relative.dot(velocity) / speedSquared;
            if (time < 0.0D || time > PROJECTILE_LOOKAHEAD_TICKS || time >= soonestProjectile) continue;
            Vec3 closest = relative.add(velocity.scale(time));
            double horizontalDistanceSquared = closest.x * closest.x + closest.z * closest.z;
            if (horizontalDistanceSquared > 1.7D || Math.abs(closest.y) > 1.5D) continue;

            Vec3 horizontalVelocity = horizontal(velocity);
            if (horizontalVelocity.lengthSqr() > 0.0001D) {
                Vec3 side = new Vec3(-horizontalVelocity.z, 0.0D, horizontalVelocity.x).normalize();
                Vec3 playerFromLine = horizontal(relative.scale(-1.0D));
                if (side.dot(playerFromLine) < 0.0D) side = side.scale(-1.0D);
                projectileEscape = side;
            } else {
                projectileEscape = horizontal(player.position().subtract(arrow.position())).normalize();
            }
            soonestProjectile = time;
            projectileThreat = true;
        }

        Vec3 escape = environmentalEscape;
        if (escape.lengthSqr() < 0.0001D && crystalThreat) escape = crystalEscape;
        if (escape.lengthSqr() < 0.0001D && projectileThreat) escape = projectileEscape;

        return new HazardAssessment(burning, inLava, cobweb != null, nearbyHeat,
                crystalThreat, projectileThreat, cobweb, escape);
    }

    boolean needsEscape() {
        return this.burning || this.inLava || this.inCobweb || this.nearbyHeat
                || this.explosiveThreat || this.projectileThreat;
    }

    String description() {
        if (this.inLava) return "lava";
        if (this.burning) return "fire";
        if (this.inCobweb) return "cobweb";
        if (this.nearbyHeat) return "nearby heat";
        if (this.explosiveThreat) return "nearby end crystal";
        if (this.projectileThreat) return "incoming arrow / trident";
        return "clear";
    }

    private static Vec3 findEscapeDirection(ClientLevel level, BlockPos origin, boolean immediateHazard) {
        double awayX = 0.0D;
        double awayZ = 0.0D;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    BlockPos candidate = origin.offset(dx, dy, dz);
                    if (!isHeat(level.getBlockState(candidate))) continue;
                    double lengthSquared = (double) dx * dx + (double) dz * dz;
                    double weight = 1.0D / Math.max(1.0D, lengthSquared);
                    awayX -= dx * weight;
                    awayZ -= dz * weight;
                }
            }
        }

        double length = Math.sqrt(awayX * awayX + awayZ * awayZ);
        if (length > 0.0001D) return new Vec3(awayX / length, 0.0D, awayZ / length);
        if (!immediateHazard) return Vec3.ZERO;

        Direction clearest = null;
        int bestScore = Integer.MIN_VALUE;
        for (Direction direction : HORIZONTAL_DIRECTIONS) {
            int stepX = direction.getStepX();
            int stepZ = direction.getStepZ();
            int score = 0;
            for (int step = 1; step <= 2; step++) {
                BlockPos next = origin.offset(stepX * step, 0, stepZ * step);
                BlockState feetState = level.getBlockState(next);
                BlockState headState = level.getBlockState(next.above());
                if (isHeat(feetState) || isHeat(headState)) score -= 12;
                else score += 3;
                if (feetState.is(Blocks.COBWEB) || headState.is(Blocks.COBWEB)) score -= 8;
                if (headState.isAir()) score++;
                if (level.getBlockState(next.below()).isAir()) score -= 2;
            }
            if (score > bestScore) {
                bestScore = score;
                clearest = direction;
            }
        }

        if (clearest == null) return Vec3.ZERO;
        return new Vec3(clearest.getStepX(), 0.0D, clearest.getStepZ());
    }

    private static boolean hasNearbyHeat(ClientLevel level, BlockPos origin) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (isHeat(level.getBlockState(origin.offset(dx, dy, dz)))) return true;
                }
            }
        }
        return false;
    }

    private static boolean isLava(BlockState state) {
        return state.is(Blocks.LAVA);
    }

    private static boolean isHeat(BlockState state) {
        return state.is(Blocks.LAVA)
                || state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.MAGMA_BLOCK);
    }

    private static Vec3 horizontal(Vec3 vector) {
        return new Vec3(vector.x, 0.0D, vector.z);
    }
}
