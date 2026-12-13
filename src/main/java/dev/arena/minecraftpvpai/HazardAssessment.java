package dev.arena.minecraftpvpai;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Local, conservative checks for immediate fire, lava, nearby heat, and cobweb escape decisions. */
record HazardAssessment(boolean burning, boolean inLava, boolean inCobweb,
                        boolean nearbyHeat, BlockPos cobwebPosition, Vec3 escapeDirection) {
    private static final Direction[] HORIZONTAL_DIRECTIONS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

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
        Vec3 escape = findEscapeDirection(level, feet, inLava || cobweb != null || nearbyHeat);

        return new HazardAssessment(burning, inLava, cobweb != null, nearbyHeat, cobweb, escape);
    }

    boolean needsEscape() {
        return this.burning || this.inLava || this.inCobweb || this.nearbyHeat;
    }

    String description() {
        if (this.inLava) return "lava";
        if (this.burning) return "fire";
        if (this.inCobweb) return "cobweb";
        return "nearby heat";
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
                if (headState.isAir()) score += 1;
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
}
