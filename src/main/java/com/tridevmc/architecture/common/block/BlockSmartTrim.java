package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.BalustradeLayout;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverPointedWithSpin;
import com.tridevmc.architecture.core.math.IMatrix4Immutable;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class BlockSmartTrim extends BlockShape<BlockSmartTrim> implements IShapeConnections {
    private static final EnumProperty<Profile> RAIL_PROFILE = EnumProperty.create("profile", Profile.class);
    private static final EnumProperty<Profile> BEAM_PROFILE = EnumProperty.create("profile", Profile.class,
            profile -> profile.layout == null && !profile.isSlope());
    private static final List<IMatrix4Immutable> TURNS = List.of(
            IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 0, 0),
            IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 90, 0),
            IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 180, 0),
            IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 270, 0));
    private static final List<Port> BEAM = List.of(new Port(Direction.WEST, null), new Port(Direction.EAST, null));
    private static final List<Port> BEAM_CORNER = List.of(new Port(Direction.WEST, null), new Port(Direction.SOUTH, null));
    private static final List<Port> RAIL = List.of(new Port(Direction.WEST, Direction.SOUTH), new Port(Direction.EAST, Direction.SOUTH));
    private static final List<Port> RAIL_INNER = List.of(new Port(Direction.WEST, Direction.SOUTH), new Port(Direction.SOUTH, Direction.WEST));
    private static final List<Port> RAIL_OUTER = List.of(new Port(Direction.EAST, Direction.SOUTH), new Port(Direction.NORTH, Direction.WEST));

    public BlockSmartTrim(EnumShape shape) {
        super(shape);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(this.profileProperty());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        if (!(state instanceof BlockStateShape trim)) {
            return state;
        }
        return this.isBalustrade()
                ? this.withProfile(context.getLevel(), context.getClickedPos(), trim)
                : ArchitraveConnections.updateProfile(
                        this, context.getLevel(), context.getClickedPos(), trim);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (!(state instanceof BlockStateShape trim)) {
            return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
        }
        var updated = this.withProfile(level, pos, trim);
        if (updated != state && level instanceof ServerLevel server) {
            if (this.isBalustrade()) {
                this.scheduleDiagonalNeighbors(server, pos, trim);
            } else {
                ArchitraveConnections.scheduleNeighbors(server, pos);
            }
        }
        return updated;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (this.isBalustrade() && level instanceof ServerLevel server && state instanceof BlockStateShape trim) {
            if (oldState instanceof BlockStateShape previous && oldState.is(this)) {
                if (previous.getOrientation().equals(trim.getOrientation())) {
                    return;
                }
                this.scheduleDiagonalNeighbors(server, pos, previous);
            }
            this.scheduleDiagonalNeighbors(server, pos, trim);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (this.isBalustrade() && state instanceof BlockStateShape trim) {
            this.scheduleDiagonalNeighbors(level, pos, trim);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state instanceof BlockStateShape trim) {
            var updated = this.withProfile(level, pos, trim);
            if (updated != state) {
                level.setBlock(pos, updated, Block.UPDATE_ALL);
                if (this.isBalustrade()) {
                    this.scheduleDiagonalNeighbors(level, pos, trim);
                }
            }
        }
    }

    @Override
    public EnumShape getGeometryShape(BlockStateShape state) {
        return this.geometry(state.getValue(this.profileProperty()));
    }

    @Override
    public List<EnumShape> getProfileGeometries() {
        return Arrays.stream(Profile.values()).filter(this::supports).map(this::geometry).distinct().toList();
    }

    @Override
    public ITrans3Immutable getTransformForState(BlockStateArchitecture state) {
        var frame = super.getTransformForState(state);
        var profile = state.getValue(this.profileProperty());
        if (profile.isSlope()) {
            var east = profile.uphill == Direction.EAST;
            // Banisters rise along local +Z and are centered across the run in their meshes.
            return ITrans3.ofImmutable(frame.matrix().asMutable().mul(TURNS.get(east ? 1 : 3))
                    .translate(east ? -0.375 : 0.375, 0, 0));
        }
        return this.turn(frame, profile);
    }

    public @Nullable Direction getRailEdgeForExtension(BlockStateShape state, Direction face) {
        if (!(state.getBlock() instanceof BlockShape<?> support)) {
            return null;
        }
        for (var port : this.connectedPorts(support, state)) {
            if (port.face == face) {
                return port.edge;
            }
        }
        return null;
    }

    @Override
    public ShapeOrientation orientationForPlacement(Level level, BlockPos pos, ShapeOrientation fallback,
                                                    BlockHitResult hit, Player player) {
        return player.isSecondaryUseActive() || this.isBalustrade() ? fallback
                : ArchitraveConnections.orientationForPlacement(level, pos, fallback, hit.getBlockPos());
    }

    private BlockState withProfile(LevelReader level, BlockPos pos, BlockStateShape state) {
        if (!this.isBalustrade()) {
            return ArchitraveConnections.updateProfile(this, level, pos, state);
        }
        var frame = ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state).asImmutable();
        var up = frame.transformDirection(Direction.UP);
        var connected = this.levelConnections(level, pos, frame, up);
        var profile = this.levelProfile(frame, connected);
        if (profile == Profile.STRAIGHT) {
            profile = this.slopeProfile(level, pos, state, up, frame.transformDirection(Direction.EAST), connected);
        }
        return state.setValue(this.profileProperty(), profile);
    }

    Profile levelProfile(ITrans3Immutable frame, Set<Port> connected) {
        if (connected.isEmpty()) {
            return Profile.STRAIGHT;
        }
        var straight = this.geometry(Profile.STRAIGHT);
        var run = ports(straight).stream().map(port -> port.transform(frame)).toList();
        var joined = run.stream().filter(connected::contains).toList();
        var choice = Profile.STRAIGHT;
        int bestConnections = joined.size();
        for (var profile : Profile.LEVEL_VARIANTS) {
            if (!this.supports(profile) || profile.layout != null && profile.layout.ends().size() > connected.size()) {
                continue;
            }
            var transform = this.turn(frame, profile);
            var bend = ports(this.geometry(profile)).stream().map(port -> port.transform(transform)).toList();
            if (bend.stream().noneMatch(run::contains) || !bend.containsAll(joined)) {
                continue;
            }
            var matches = bend.stream().filter(connected::contains).toList();
            if (matches.size() <= joined.size() || (matches.size() != bend.size()
                    && (profile.layout != null || !this.isBalustrade()))) {
                continue;
            }
            if (matches.size() > bestConnections) {
                choice = profile;
                bestConnections = matches.size();
            } else if (matches.size() == bestConnections) {
                choice = Profile.STRAIGHT;
            }
        }
        return choice;
    }

    Set<Port> levelConnections(LevelReader level, BlockPos pos, ITrans3Immutable frame, Direction up) {
        var connected = new HashSet<Port>();
        for (var localFace : List.of(Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH)) {
            var face = frame.transformDirection(localFace);
            var neighbor = pos.relative(face);
            if (level.hasChunkAt(neighbor) && level.getBlockState(neighbor) instanceof BlockStateShape state
                    && state.getBlock() instanceof BlockShape<?> block
                    && state.getTransform().transformDirection(Direction.UP) == up) {
                for (var port : this.connectedPorts(block, state)) {
                    if (port.face == face.getOpposite()) {
                        connected.add(port.opposite());
                    }
                }
            }
        }
        return connected;
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        var links = new ArrayList<IShapeConnections.Link>();
        var frame = ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state).asImmutable();
        var up = frame.transformDirection(Direction.UP);
        var connected = this.levelConnections(level, pos, frame, up);
        for (var port : connected) {
            links.add(new IShapeConnections.Link(pos.relative(port.face()), IShapeConnections.EnumConnectionKind.CONNECTED));
        }
        if (!this.isBalustrade() || this.levelProfile(frame, connected) != Profile.STRAIGHT) {
            return links;
        }
        var east = frame.transformDirection(Direction.EAST);
        var west = east.getOpposite();
        var down = up.getOpposite();
        var rail = new RailFrame(state, frame, up, frame.transformDirection(Direction.SOUTH));
        this.stepTarget(level, pos, rail, east, up, connected)
                .ifPresent(target -> links.add(new IShapeConnections.Link(target, IShapeConnections.EnumConnectionKind.HIGHER)));
        this.stepTarget(level, pos, rail, west, down, connected)
                .ifPresent(target -> links.add(new IShapeConnections.Link(target, IShapeConnections.EnumConnectionKind.LOWER)));
        this.stepTarget(level, pos, rail, west, up, connected)
                .ifPresent(target -> links.add(new IShapeConnections.Link(target, IShapeConnections.EnumConnectionKind.HIGHER)));
        this.stepTarget(level, pos, rail, east, down, connected)
                .ifPresent(target -> links.add(new IShapeConnections.Link(target, IShapeConnections.EnumConnectionKind.LOWER)));
        return links;
    }

    private Profile slopeProfile(LevelReader level, BlockPos pos, BlockStateShape state, Direction up,
                                 Direction east, Set<Port> connected) {
        var west = east.getOpposite();
        var down = up.getOpposite();
        var frame = ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state).asImmutable();
        var edge = frame.transformDirection(Direction.SOUTH);
        var rail = new RailFrame(state, frame, up, edge);
        boolean eastHigher = this.stepTarget(level, pos, rail, east, up, connected).isPresent();
        boolean westLower = this.stepTarget(level, pos, rail, west, down, connected).isPresent();
        boolean westHigher = this.stepTarget(level, pos, rail, west, up, connected).isPresent();
        boolean eastLower = this.stepTarget(level, pos, rail, east, down, connected).isPresent();
        if ((eastHigher || westLower) == (westHigher || eastLower)) {
            return Profile.STRAIGHT;
        }
        if (eastHigher || westLower) {
            return eastHigher ? (westLower ? Profile.RISING_EAST : Profile.BOTTOM_EAST) : Profile.TOP_EAST;
        }
        return westHigher ? (eastLower ? Profile.RISING_WEST : Profile.BOTTOM_WEST) : Profile.TOP_WEST;
    }

    private Optional<BlockPos> stepTarget(LevelReader level, BlockPos pos, RailFrame rail, Direction run, Direction height,
                                          Set<Port> connected) {
        var otherConnections = this.stepConnections(level, pos, rail, run, height, connected);
        if (otherConnections == null) {
            return Optional.empty();
        }
        var target = pos.relative(run).relative(height);
        return this.stepConnections(level, target, rail, run, height.getOpposite(), otherConnections) == null
                && this.stepConnections(level, target, rail, run.getOpposite(), height, otherConnections) == null
                ? Optional.of(target) : Optional.empty();
    }

    private @Nullable Set<Port> stepConnections(LevelReader level, BlockPos pos, RailFrame rail,
                                                 Direction run, Direction height, Set<Port> connected) {
        var target = pos.relative(run).relative(height);
        var end = new Port(run, rail.edge);
        // A rail's placement frame reserves its level end while its profile is changing.
        if (connected.contains(end) || this.isAlignedRail(level, pos.relative(run), rail.state)
                || !this.isAlignedRail(level, target, rail.state)) {
            return null;
        }
        var otherConnections = this.levelConnections(level, target, rail.frame, rail.up);
        if (otherConnections.contains(end.opposite())
                || this.isAlignedRail(level, target.relative(run.getOpposite()), rail.state)
                || this.levelProfile(rail.frame, otherConnections) != Profile.STRAIGHT) {
            return null;
        }
        return otherConnections;
    }

    private boolean isAlignedRail(LevelReader level, BlockPos pos, BlockStateShape state) {
        return level.hasChunkAt(pos) && level.getBlockState(pos) instanceof BlockStateShape neighbor
                && neighbor.is(this) && neighbor.getOrientation().equals(state.getOrientation());
    }

    private void scheduleDiagonalNeighbors(ServerLevel level, BlockPos pos, BlockStateShape state) {
        var frame = ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state);
        var up = frame.transformDirection(Direction.UP);
        var east = frame.transformDirection(Direction.EAST);
        for (var run : List.of(east, east.getOpposite())) {
            for (var height : List.of(up, up.getOpposite())) {
                var neighbor = pos.relative(run).relative(height);
                if (this.isAlignedRail(level, neighbor, state)) {
                    level.scheduleTick(neighbor, this, 1);
                }
            }
        }
    }

    private List<Port> connectedPorts(BlockShape<?> block, BlockStateShape state) {
        if (block == this && state.getValue(this.profileProperty()).isSlope()) {
            var profile = state.getValue(this.profileProperty());
            var direction = switch (profile.segment) {
                case BOTTOM -> profile.uphill.getOpposite();
                case TOP -> profile.uphill;
                case MIDDLE -> null;
            };
            if (direction == null) {
                return List.of();
            }
            var frame = ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state);
            return List.of(new Port(direction, Direction.SOUTH).transform(frame));
        }
        var mesh = block.getGeometryShape(state);
        return block == this || this.isCompatible(mesh)
                ? ports(mesh).stream().map(port -> port.transform(state.getTransform())).toList()
                : List.of();
    }

    public boolean isBalustrade() {
        return this.getShape() != EnumShape.ARCHITRAVE_SMART;
    }

    EnumProperty<Profile> profileProperty() {
        return this.isBalustrade() ? RAIL_PROFILE : BEAM_PROFILE;
    }

    private boolean supports(Profile profile) {
        if (this.isBalustrade()) {
            return profile.bend != Bend.INNER || this.getShape() != EnumShape.BALUSTRADE_FANCY_SMART;
        }
        return BEAM_PROFILE.getPossibleValues().contains(profile);
    }

    private boolean isCompatible(EnumShape shape) {
        return shape == this.geometry(Profile.STRAIGHT) || shape == this.geometry(Profile.INNER)
                || shape == this.geometry(Profile.OUTER);
    }

    EnumShape geometry(Profile profile) {
        if (profile == Profile.STRAIGHT) {
            return this.getShape().getDefaultGeometry();
        }
        if (profile.layout != null) {
            var style = this.getShape() == EnumShape.BALUSTRADE_FANCY_SMART
                    ? BalustradeLayout.Style.FANCY : BalustradeLayout.Style.PLAIN;
            return EnumShape.balustradeGeometry(profile.layout, style);
        }
        if (profile.isSlope()) {
            boolean fancy = this.getShape() == EnumShape.BALUSTRADE_FANCY_SMART;
            return switch (profile.segment) {
                case BOTTOM -> fancy ? EnumShape.BANISTER_FANCY_BOTTOM : EnumShape.BANISTER_PLAIN_BOTTOM;
                case MIDDLE -> fancy ? EnumShape.BANISTER_FANCY : EnumShape.BANISTER_PLAIN;
                case TOP -> fancy ? EnumShape.BANISTER_FANCY_TOP : EnumShape.BANISTER_PLAIN_TOP;
            };
        }
        return switch (this.getShape()) {
            case ARCHITRAVE_SMART -> EnumShape.ARCHITRAVE_CORNER;
            case BALUSTRADE_PLAIN_SMART -> profile.bend == Bend.INNER ? EnumShape.BALUSTRADE_PLAIN_INNER_CORNER
                    : EnumShape.BALUSTRADE_PLAIN_OUTER_CORNER;
            case BALUSTRADE_FANCY_SMART -> EnumShape.BALUSTRADE_FANCY_OUTER_CORNER;
            default -> throw new IllegalStateException("Unsupported smart trim: " + this.getShape());
        };
    }

    ITrans3Immutable turn(ITrans3Immutable frame, Profile profile) {
        var turns = profile.turns;
        if (this.getShape() == EnumShape.ARCHITRAVE_SMART && profile.bend == Bend.OUTER) {
            turns += 2;
        }
        return turns == 0 ? frame : turnFrame(frame, turns);
    }

    static ITrans3Immutable turnFrame(ITrans3 frame, int turns) {
        return ITrans3.ofImmutable(frame.matrix().asMutable().mul(TURNS.get(turns)));
    }

    static List<Port> ports(EnumShape shape) {
        var layout = shape.getBalustradeLayout();
        if (layout != null) {
            return layout.ends().stream().map(end -> new Port(end.face(), end.edge())).toList();
        }
        return switch (shape) {
            case ARCHITRAVE -> BEAM;
            case ARCHITRAVE_CORNER -> BEAM_CORNER;
            case BALUSTRADE_PLAIN, BALUSTRADE_FANCY -> RAIL;
            case BALUSTRADE_PLAIN_INNER_CORNER -> RAIL_INNER;
            case BALUSTRADE_PLAIN_OUTER_CORNER, BALUSTRADE_FANCY_OUTER_CORNER -> RAIL_OUTER;
            default -> List.of();
        };
    }

    record Port(Direction face, @Nullable Direction edge) {
        Port transform(ITrans3 frame) {
            return new Port(frame.transformDirection(this.face), this.edge == null ? null : frame.transformDirection(this.edge));
        }

        Port opposite() {
            return new Port(this.face.getOpposite(), this.edge);
        }
    }

    private record RailFrame(BlockStateShape state, ITrans3Immutable frame, Direction up, Direction edge) {
    }

    enum Profile implements StringRepresentable {
        STRAIGHT(Bend.NONE, 0),
        INNER(Bend.INNER, 0),
        INNER_TURNED(Bend.INNER, 1),
        OUTER(Bend.OUTER, 0),
        OUTER_TURNED(Bend.OUTER, 1),
        BOTTOM_EAST(Direction.EAST, Segment.BOTTOM),
        RISING_EAST(Direction.EAST, Segment.MIDDLE),
        TOP_EAST(Direction.EAST, Segment.TOP),
        BOTTOM_WEST(Direction.WEST, Segment.BOTTOM),
        RISING_WEST(Direction.WEST, Segment.MIDDLE),
        TOP_WEST(Direction.WEST, Segment.TOP),
        MIXED_LEFT(BalustradeLayout.MIXED_LEFT, 0),
        MIXED_LEFT_TURNED(BalustradeLayout.MIXED_LEFT, 1),
        MIXED_RIGHT(BalustradeLayout.MIXED_RIGHT, 0),
        MIXED_RIGHT_TURNED(BalustradeLayout.MIXED_RIGHT, 3),
        T_NORTH_WEST(BalustradeLayout.T_NORTH_WEST, 0),
        T_NORTH_WEST_TURNED(BalustradeLayout.T_NORTH_WEST, 1),
        T_NORTH_EAST(BalustradeLayout.T_NORTH_EAST, 0),
        T_NORTH_EAST_TURNED(BalustradeLayout.T_NORTH_EAST, 3),
        T_SOUTH_WEST(BalustradeLayout.T_SOUTH_WEST, 0),
        T_SOUTH_WEST_TURNED(BalustradeLayout.T_SOUTH_WEST, 1),
        T_SOUTH_EAST(BalustradeLayout.T_SOUTH_EAST, 0),
        T_SOUTH_EAST_TURNED(BalustradeLayout.T_SOUTH_EAST, 3),
        CROSS(BalustradeLayout.CROSS, 0),
        CROSS_TURNED(BalustradeLayout.CROSS, 1),
        CROSS_SPLIT_WEST(BalustradeLayout.CROSS_SPLIT_WEST, 0),
        CROSS_SPLIT_WEST_CLOCKWISE(BalustradeLayout.CROSS_SPLIT_WEST, 1),
        CROSS_SPLIT_WEST_COUNTERCLOCKWISE(BalustradeLayout.CROSS_SPLIT_WEST, 3),
        CROSS_SPLIT_EAST(BalustradeLayout.CROSS_SPLIT_EAST, 0),
        CROSS_SPLIT_EAST_CLOCKWISE(BalustradeLayout.CROSS_SPLIT_EAST, 1),
        CROSS_SPLIT_EAST_COUNTERCLOCKWISE(BalustradeLayout.CROSS_SPLIT_EAST, 3);

        private static final List<Profile> LEVEL_VARIANTS = Arrays.stream(values())
                .filter(profile -> profile != STRAIGHT && !profile.isSlope()).toList();
        private final Bend bend;
        private final int turns;
        private final @Nullable Direction uphill;
        private final @Nullable Segment segment;
        private final @Nullable BalustradeLayout layout;

        Profile(Bend bend, int turns) {
            this.bend = bend;
            this.turns = turns;
            this.uphill = null;
            this.segment = null;
            this.layout = null;
        }

        Profile(Direction uphill, Segment segment) {
            this.bend = Bend.NONE;
            this.turns = 0;
            this.uphill = uphill;
            this.segment = segment;
            this.layout = null;
        }

        Profile(BalustradeLayout layout, int turns) {
            this.bend = Bend.NONE;
            this.turns = turns;
            this.uphill = null;
            this.segment = null;
            this.layout = layout;
        }

        boolean isSlope() {
            return this.segment != null;
        }

        @Override
        public String getSerializedName() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }

    private enum Bend {
        NONE, INNER, OUTER
    }

    private enum Segment {
        BOTTOM, MIDDLE, TOP
    }
}
