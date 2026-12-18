package com.tridevmc.architecture.common.ui;

import com.tridevmc.architecture.common.ArchitectureMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.IContainerFactory;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ArchitectureUIHooks {
    private ArchitectureUIHooks() {
    }

    public static <C extends AbstractContainerMenu> MenuType<C> register(RegisterEvent.RegisterHelper<MenuType<?>> registry,
                                                                         Class<C> menuClass) {
        MenuType<C> containerType = IMenuTypeExtension.create(getFactory(menuClass));
        registry.register(Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, "containers"), containerType);
        return containerType;
    }

    private static <C extends AbstractContainerMenu> IContainerFactory<C> getFactory(Class<C> menuClass) {
        return (windowId, inv, data) -> {
            UIType type = UIType.byId(data.readByte());
            CreateMenuContext context = new CreateMenuContext(windowId, inv.player, inv);
            var world = inv.player.level();

            IElementProvider<?> provider = switch (type) {
                case TILE -> {
                    var pos = data.readBlockPos();
                    var state = world.getBlockState(pos);
                    var tile = world.getBlockEntity(pos);
                    context.setPos(pos).setBlockState(state).setBlockEntity(tile);
                    if (tile instanceof IElementProvider<?> tileProvider) {
                        yield tileProvider;
                    }
                    yield state.getBlock() instanceof IElementProvider<?> blockProvider ? blockProvider : null;
                }
                case ENTITY -> {
                    var entity = world.getEntity(data.readVarInt());
                    context.setEntity(entity);
                    yield entity instanceof IElementProvider<?> entityProvider ? entityProvider : null;
                }
                case OTHER -> null;
            };
            return provider == null ? null : menuClass.cast(provider.createMenu(context));
        };
    }

    public static void openGui(Player player, IElementProvider<AbstractContainerMenu> provider) {
        if (player instanceof ServerPlayer) {
            if (provider instanceof BlockEntity be) {
                openGui((ServerPlayer) player, provider, be);
            } else if (provider instanceof Entity e) {
                openGui((ServerPlayer) player, provider, e);
            }
        } else {
            throw new ClassCastException(String.format("Unable to cast type %s to ServerPlayerEntity", player.getClass().getName()));
        }
    }

    public static void openGui(ServerPlayer player, IElementProvider<? extends AbstractContainerMenu> provider, BlockEntity blockEntity) {
        player.openMenu(new MenuProvider() {
            @Nullable
            @Override
            public AbstractContainerMenu createMenu(int pContainerId, @NotNull Inventory inventory, @NotNull Player player) {
                return provider.createMenu(new CreateMenuContext(pContainerId, player, inventory).setBlockState(blockEntity.getBlockState()).setBlockEntity(blockEntity).setPos(blockEntity.getBlockPos()));
            }

            @Override
            public @NotNull Component getDisplayName() {
                return provider.getDisplayName();
            }
        }, data -> {
            data.writeByte(UIType.TILE.getId());
            data.writeBlockPos(blockEntity.getBlockPos());
        });
    }

    public static void openGui(ServerPlayer player, IElementProvider<? extends AbstractContainerMenu> provider, BlockPos pos) {
        player.openMenu(new MenuProvider() {
            @Nullable
            @Override
            public AbstractContainerMenu createMenu(int pContainerId, @NotNull Inventory inventory, @NotNull Player player) {
                return provider.createMenu(new CreateMenuContext(pContainerId, player, inventory).setPos(pos));
            }

            @Override
            public @NotNull Component getDisplayName() {
                return provider.getDisplayName();
            }
        }, data -> {
            data.writeByte(UIType.TILE.getId());
            data.writeBlockPos(pos);
        });
    }

    public static void openGui(ServerPlayer player, IElementProvider<? extends AbstractContainerMenu> provider, Entity entity) {
        player.openMenu(new MenuProvider() {
            @Nullable
            @Override
            public AbstractContainerMenu createMenu(int pContainerId, @NotNull Inventory inventory, @NotNull Player player) {
                return provider.createMenu(new CreateMenuContext(pContainerId, player, inventory).setEntity(entity));
            }

            @Override
            public @NotNull Component getDisplayName() {
                return provider.getDisplayName();
            }
        }, data -> {
            data.writeByte(UIType.ENTITY.getId());
            data.writeVarInt(entity.getId());
        });
    }

    private enum UIType {
        TILE(0), ENTITY(1), OTHER(2);

        private static final UIType[] TYPES;

        static {
            TYPES = new UIType[]{TILE, ENTITY, OTHER};
        }

        private final int id;

        UIType(int id) {
            this.id = id;
        }

        public static UIType byId(int id) {
            return id >= 0 && id < TYPES.length ? TYPES[id] : OTHER;
        }

        public int getId() {
            return this.id;
        }
    }

}
