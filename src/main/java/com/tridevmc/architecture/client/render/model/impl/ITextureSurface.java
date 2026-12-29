package com.tridevmc.architecture.client.render.model.impl;

import com.tridevmc.architecture.client.render.model.baked.TextureProjection;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

sealed interface ITextureSurface permits ITextureSurface.Plane, ITextureSurface.Band, ITextureSurface.Round {
    static ITextureSurface of(IPolygon<?> polygon) {
        if (!TextureProjection.isCurved(polygon)) return Plane.of(polygon);
        // A cylinder has a straight edge along its axis. Its UVs tell us which way the texture winds.
        var a = polygon.getVertex(polygon.getVertexCount() - 1);
        for (int i = 0; i < polygon.getVertexCount(); i++) {
            var b = polygon.getVertex(i);
            double x = b.getX() - a.getX(), y = b.getY() - a.getY(), z = b.getZ() - a.getZ();
            var side = Direction.getApproximateNearest((float) x, (float) y, (float) z);
            var axis = side.getAxis();
            double length = Math.abs(axis.choose(x, y, z));
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) - length < TextureProjection.NORMAL_EPSILON * length
                    && isStraight(polygon, axis)) {
                double u = b.getU() - a.getU(), v = b.getV() - a.getV();
                boolean alongU = Math.abs(u) > Math.abs(v);
                return new Band((alongU ? u : v) > 0 ? side : side.getOpposite(),
                        alongU ? Direction.EAST : Direction.DOWN);
            }
            a = b;
        }
        return Round.INSTANCE;
    }

    private static boolean isStraight(IPolygon<?> polygon, Direction.Axis axis) {
        for (int i = 0; i < polygon.getVertexCount(); i++) {
            var normal = polygon.getVertex(i).getNormal();
            if (Math.abs(axis.choose(normal.x(), normal.y(), normal.z())) > TextureProjection.NORMAL_EPSILON) return false;
        }
        return true;
    }

    // Unroll the curve onto one south-facing tile: U increases east, V increases down.
    default Direction face() {
        return Direction.SOUTH;
    }

    Map<BlockPos, BlockState> project(BlockPos origin, BlockState material, Map<BlockPos, BlockState> contacts);

    void collect(IPolygon<?> polygon, ImmutableListMultimap.Builder<Direction, TextureSeams.Edge> edges,
                 ImmutableSet.Builder<TextureSeams.Curve> curves);

    // A cap and its inset column can face the same direction on different planes.
    record Plane(Direction face, Vec3i normal, int depth) implements ITextureSurface {
        static Plane of(IPolygon<?> polygon) {
            var normal = TextureSeams.grid(polygon.getFace().getNormal());
            var pos = polygon.getVertex(0).getPos();
            int depth = (int) Math.round(normal.getX() * pos.x() + normal.getY() * pos.y() + normal.getZ() * pos.z());
            return new Plane(polygon.getPolygonData().face().toDirection(), normal, depth);
        }

        @Override
        public Map<BlockPos, BlockState> project(BlockPos origin, BlockState material, Map<BlockPos, BlockState> contacts) {
            return contacts;
        }

        @Override
        public void collect(IPolygon<?> polygon, ImmutableListMultimap.Builder<Direction, TextureSeams.Edge> edges,
                            ImmutableSet.Builder<TextureSeams.Curve> curves) {
            TextureSeams.addEdges(edges, polygon, this, this);
        }

        Plane across(Direction side) {
            int shift = this.normal.get(side.getAxis()) * side.getAxisDirection().getStep();
            return shift == 0 ? this : new Plane(this.face, this.normal, this.depth - shift);
        }
    }

    record Band(Direction axis, Direction along) implements ITextureSurface {
        @Override
        public Map<BlockPos, BlockState> project(BlockPos origin, BlockState material, Map<BlockPos, BlockState> contacts) {
            var result = Maps.<BlockPos, BlockState>newHashMap();
            var around = this.along == Direction.EAST ? Direction.DOWN : Direction.EAST;
            for (int row = -1; row <= 1; row++) {
                var state = row == 0 ? material : contacts.get(origin.relative(this.axis, row));
                if (state == null) continue;
                var centre = origin.relative(this.along, row);
                if (row != 0) result.put(centre, state);
                // Repeat the adjoining row too, so a stacked column has no corner marks.
                result.put(centre.relative(around), state);
                result.put(centre.relative(around.getOpposite()), state);
            }
            return result;
        }

        @Override
        public void collect(IPolygon<?> polygon, ImmutableListMultimap.Builder<Direction, TextureSeams.Edge> edges,
                            ImmutableSet.Builder<TextureSeams.Curve> curves) {
            curves.add(new TextureSeams.Curve(this, polygon.getPolygonData().textureIndex() != 0));
            TextureSeams.addEdges(edges, polygon, Plane.of(polygon), this);
        }
    }

    enum Round implements ITextureSurface {
        INSTANCE;

        @Override
        public Map<BlockPos, BlockState> project(BlockPos origin, BlockState material, Map<BlockPos, BlockState> contacts) {
            var result = Maps.<BlockPos, BlockState>newHashMap();
            for (int u = -1; u <= 1; u++) {
                for (int v = -1; v <= 1; v++) {
                    if (u != 0 || v != 0) result.put(origin.offset(u, v, 0), material);
                }
            }
            return result;
        }

        @Override
        public void collect(IPolygon<?> polygon, ImmutableListMultimap.Builder<Direction, TextureSeams.Edge> edges,
                            ImmutableSet.Builder<TextureSeams.Curve> curves) {
            curves.add(new TextureSeams.Curve(this, polygon.getPolygonData().textureIndex() != 0));
        }
    }
}
