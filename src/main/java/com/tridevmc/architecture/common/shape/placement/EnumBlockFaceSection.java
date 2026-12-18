package com.tridevmc.architecture.common.shape.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;


/**
 * Enum representing the section of a block face that was hit by a raytrace, relative to the player's horizontal direction.
 * <p>
 * When looking at the UP or DOWN face of a block, the top and bottom sections are defined as further and closer to the player respectively.
 */
public enum EnumBlockFaceSection {
    TOP("Top"),
    BOTTOM("Bottom"),
    LEFT("Left"),
    RIGHT("Right"),
    MIDDLE("Middle");

    public static final double CENTER_HALF_WIDTH = 1.0 / 8.0;

    private final String name;

    EnumBlockFaceSection(String name) {
        this.name = name;
    }

    public static EnumBlockFaceSection fromHitResult(Direction look, BlockHitResult hitResult) {
        return fromHitResult(look, hitResult.getBlockPos(), hitResult);
    }

    static EnumBlockFaceSection fromHitResult(Direction look, BlockPos origin, BlockHitResult hitResult) {
        var centeredHit = hitResult.getLocation().subtract(Vec3.atCenterOf(origin));
        var coordinates = project(look, hitResult.getDirection(), centeredHit);
        var across = coordinates.across();
        var height = coordinates.height();
        if (Math.abs(across) < CENTER_HALF_WIDTH && Math.abs(height) < CENTER_HALF_WIDTH) {
            return MIDDLE;
        }
        if (Math.abs(height) > Math.abs(across)) {
            return height > 0 ? TOP : BOTTOM;
        }
        return across > 0 ? LEFT : RIGHT;
    }

    public static Coordinates project(Direction look, Direction face, Vec3 centeredHit) {
        var across = switch (look) {
            case NORTH -> -centeredHit.x;
            case SOUTH -> centeredHit.x;
            case WEST -> centeredHit.z;
            case EAST -> -centeredHit.z;
            default -> throw new IllegalArgumentException("Expected a horizontal look direction");
        };
        var height = face.getAxis().isHorizontal() ? centeredHit.y : switch (look) {
            case NORTH -> -centeredHit.z;
            case SOUTH -> centeredHit.z;
            case WEST -> -centeredHit.x;
            case EAST -> centeredHit.x;
            default -> throw new IllegalArgumentException("Expected a horizontal look direction");
        };
        return new Coordinates(across, height);
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return "BlockHitSection{" +
                "name='" + name + '\'' +
                '}';
    }

    public record Coordinates(double across, double height) {
    }
}
