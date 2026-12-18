package com.tridevmc.architecture.common.shape;

import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public enum BalustradeLayout {
    MIXED_LEFT(End.SOUTH_WEST, End.EAST),
    MIXED_RIGHT(End.SOUTH_EAST, End.WEST),
    T_NORTH_WEST(End.NORTH_WEST, End.WEST, End.EAST),
    T_NORTH_EAST(End.NORTH_EAST, End.WEST, End.EAST),
    T_SOUTH_WEST(End.SOUTH_WEST, End.WEST, End.EAST),
    T_SOUTH_EAST(End.SOUTH_EAST, End.WEST, End.EAST),
    CROSS(End.NORTH_WEST, End.WEST, End.EAST, End.SOUTH_WEST),
    CROSS_SPLIT_WEST(End.NORTH_WEST, End.WEST, End.EAST, End.SOUTH_EAST),
    CROSS_SPLIT_EAST(End.NORTH_EAST, End.WEST, End.EAST, End.SOUTH_WEST);

    private final List<End> ends;

    BalustradeLayout(End branch, End... run) {
        var ends = new ArrayList<>(List.of(run));
        ends.add(branch);
        this.ends = List.copyOf(ends);
    }

    public List<End> ends() {
        return this.ends;
    }

    List<String> parts(Style style) {
        var parts = new ArrayList<String>();
        boolean through = this.ends.contains(End.EAST) && this.ends.contains(End.WEST);
        parts.add(through ? "run" : this.ends.contains(End.EAST) ? "trimmed_west" : "trimmed_east");
        var postEdges = EnumSet.noneOf(Direction.class);
        for (var end : this.ends) {
            if (end.face().getAxis() == Direction.Axis.Z) {
                parts.add(end.name().toLowerCase(Locale.ROOT));
                postEdges.add(end.edge());
            }
        }
        if (style == Style.FANCY) {
            for (var side : List.of(Direction.WEST, Direction.EAST)) {
                if (postEdges.contains(side)) {
                    parts.add("newel_" + side.getName());
                } else if (through) {
                    parts.add("spindle_" + side.getName());
                }
            }
        }
        return List.copyOf(parts);
    }

    Variant variant(Style style) {
        return new Variant(this, style);
    }

    record Variant(BalustradeLayout layout, Style style) {
    }

    public enum Style {
        PLAIN, FANCY
    }

    public enum End {
        WEST(Direction.WEST, Direction.SOUTH),
        EAST(Direction.EAST, Direction.SOUTH),
        NORTH_WEST(Direction.NORTH, Direction.WEST),
        NORTH_EAST(Direction.NORTH, Direction.EAST),
        SOUTH_WEST(Direction.SOUTH, Direction.WEST),
        SOUTH_EAST(Direction.SOUTH, Direction.EAST);

        private final Direction face;
        private final Direction edge;

        End(Direction face, Direction edge) {
            this.face = face;
            this.edge = edge;
        }

        public Direction face() {
            return this.face;
        }

        public Direction edge() {
            return this.edge;
        }
    }
}
