package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.BlockSmartCornice.Profile;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.Nullable;

final class CorniceConnections {
    private CorniceConnections() {
    }

    static boolean isCornice(EnumShape shape) {
        return switch (shape) {
            case CORNICE_SMART, CORNICE_LH, CORNICE_RH, CORNICE_END_LH, CORNICE_END_RH,
                 CORNICE_RIDGE, CORNICE_VALLEY, CORNICE_BOTTOM -> true;
            default -> false;
        };
    }

    static Profile profile(LevelReader level, BlockPos pos, BlockStateShape state) {
        var frame = state.getTransform();
        var outward = frame.transformDirection(Direction.WEST);
        var south = frame.transformDirection(Direction.SOUTH);
        var up = frame.transformDirection(Direction.UP);
        if (continuesLevelRun(level, pos, outward, up, south)) {
            return Profile.FLAT;
        }
        var northJoin = connection(level, pos, outward, south.getOpposite(), up);
        var southJoin = connection(level, pos, outward, south, up);
        return switch (northJoin) {
            case LOWER -> southJoin == Step.LOWER ? Profile.RIDGE : Profile.RISING_SOUTH;
            case HIGHER -> switch (southJoin) {
                case HIGHER -> Profile.VALLEY;
                case LOWER -> Profile.RISING_NORTH;
                case NONE -> Profile.END_NORTH;
            };
            case NONE -> switch (southJoin) {
                case LOWER -> Profile.RISING_NORTH;
                case HIGHER -> Profile.END_SOUTH;
                case NONE -> Profile.FLAT;
            };
        };
    }

    private static Step connection(LevelReader level, BlockPos pos, Direction outward, Direction side, Direction up) {
        var higherPos = pos.relative(side).relative(up);
        var lowerPos = pos.relative(side).relative(up.getOpposite());
        var higher = accepts(level, higherPos, outward, up, side.getOpposite(), Step.LOWER);
        var lower = accepts(level, lowerPos, outward, up, side.getOpposite(), Step.HIGHER);
        if (higher == lower) {
            return Step.NONE;
        }
        var neighborPos = higher ? higherPos : lowerPos;
        var step = higher ? Step.HIGHER : Step.LOWER;
        var neighbor = level.getBlockState(neighborPos);
        if (neighbor.getBlock() instanceof BlockSmartCornice) {
            // If the other piece has two possible joins on this side, leave both disconnected.
            var other = neighborPos.relative(side.getOpposite()).relative(higher ? up : up.getOpposite());
            if (accepts(level, other, outward, up, side, step == Step.HIGHER ? Step.LOWER : Step.HIGHER)) {
                return Step.NONE;
            }
        }
        return step;
    }

    private static boolean accepts(LevelReader level, BlockPos pos, Direction outward, Direction up,
                                   Direction towardUs, Step towardsOurHeight) {
        var shape = mountedCornice(level, pos, outward, up);
        if (shape == null) {
            return false;
        }
        var south = Direction.getApproximateNearest(up.getUnitVec3().cross(outward.getUnitVec3()));
        var atSouthEnd = south == towardUs;
        return switch (shape) {
            case CORNICE_SMART -> !continuesLevelRun(level, pos, outward, up, south);
            case CORNICE_LH -> atSouthEnd == (towardsOurHeight == Step.HIGHER);
            case CORNICE_RH -> atSouthEnd == (towardsOurHeight == Step.LOWER);
            case CORNICE_END_LH -> atSouthEnd && towardsOurHeight == Step.HIGHER;
            case CORNICE_END_RH -> !atSouthEnd && towardsOurHeight == Step.HIGHER;
            case CORNICE_RIDGE -> towardsOurHeight == Step.LOWER;
            case CORNICE_VALLEY -> towardsOurHeight == Step.HIGHER;
            default -> false;
        };
    }

    private static boolean continuesLevelRun(LevelReader level, BlockPos pos, Direction outward, Direction up,
                                             Direction south) {
        return isLevelTrim(mountedCornice(level, pos.relative(south), outward, up))
                || isLevelTrim(mountedCornice(level, pos.relative(south.getOpposite()), outward, up));
    }

    private static boolean isLevelTrim(@Nullable EnumShape shape) {
        return shape == EnumShape.CORNICE_SMART || shape == EnumShape.CORNICE_BOTTOM;
    }

    private static @Nullable EnumShape mountedCornice(LevelReader level, BlockPos pos, Direction outward,
                                                      Direction up) {
        if (!level.hasChunkAt(pos) || !(level.getBlockState(pos) instanceof BlockStateShape state)
                || !(state.getBlock() instanceof BlockShape<?> block) || !isCornice(block.getShape())) {
            return null;
        }
        var frame = state.getTransform();
        return frame.transformDirection(Direction.WEST) == outward && frame.transformDirection(Direction.UP) == up
                ? block.getShape() : null;
    }

    static void scheduleUpdates(ServerLevel level, BlockPos pos, BlockStateShape state) {
        var frame = state.getTransform();
        var up = frame.transformDirection(Direction.UP);
        var south = frame.transformDirection(Direction.SOUTH);
        // Changing a level run can also release or invalidate one of its diagonal neighbours.
        for (int across = -2; across <= 2; across++) {
            for (int height = -2; height <= 2; height++) {
                scheduleAt(level, pos.relative(south, across).relative(up, height));
            }
        }
    }

    private static void scheduleAt(ServerLevel level, BlockPos pos) {
        if (level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof BlockSmartCornice cornice) {
            level.scheduleTick(pos, cornice, 1);
        }
    }

    private enum Step {
        LOWER, HIGHER, NONE
    }
}
