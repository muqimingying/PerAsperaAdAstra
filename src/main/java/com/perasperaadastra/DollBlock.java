package com.perasperaadastra;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 玩偶：一个可以摆在方块上的小摆件。放下去时脸朝着玩家，
 * 右键点它会跳一下并叫一声。外形由客户端的 {@code DollRenderer} 绘制。
 */
public class DollBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 大丑鱼玩偶在 {@link #COLOR} 里的编号。 */
    public static final int UGLY_FISH_COLOR = 5;
    /**
     * 玩偶的样式，同时也是贴图的下标：
     * 0 白色、1 灰色、2 棕色、3 蓝色、4 粉色的小嗵，5 大丑鱼（一张和丑鱼实体一样的纸片）。
     */
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, UGLY_FISH_COLOR);
    /** 大丑鱼是否正飘在空中洒水：飘着的时候下面不留碰撞箱，客户端也靠它播放升降动画。 */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty SPRAYING =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("spraying");

    /** 小嗵玩偶实际占的范围，比整个方块小，四周留出空隙。 */
    private static final VoxelShape SHAPE = Shapes.box(3.0 / 16.0, 0.0, 4.4 / 16.0, 13.0 / 16.0, 9.9 / 16.0, 12.2 / 16.0);
    /** 大丑鱼是一张竖着的纸片：贴着方块中线薄薄的一片。 */
    private static final VoxelShape FISH_SHAPE_NS = Shapes.box(1.0 / 16.0, 0.0, 7.2 / 16.0, 15.0 / 16.0, 7.5 / 16.0, 8.8 / 16.0);
    private static final VoxelShape FISH_SHAPE_EW = Shapes.box(7.2 / 16.0, 0.0, 1.0 / 16.0, 8.8 / 16.0, 7.5 / 16.0, 15.0 / 16.0);

    public DollBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(COLOR, 0)
                .setValue(SPRAYING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLOR, SPRAYING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** 中键选取：拿到的是这一种样式的物品，而不是一律白色小嗵。 */
    @Override
    public net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
        int color = net.minecraft.util.Mth.clamp(state.getValue(COLOR), 0, PerAsperaAdAstraMod.DOLL_ITEMS.size() - 1);
        return new net.minecraft.world.item.ItemStack(PerAsperaAdAstraMod.DOLL_ITEMS.get(color).get());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // 大丑鱼是一张纸片：右键后向上飘一格，在空中洒 3 秒水再落回原处
        if (state.getValue(COLOR) == UGLY_FISH_COLOR) {
            if (!state.getValue(SPRAYING) && level.getBlockEntity(pos) instanceof DollBlockEntity fish) {
                fish.startSpray();
                // 标记成「正在洒水」：客户端据此播放升降动画，同时这一段时间里下面不留碰撞箱
                level.setBlock(pos, state.setValue(SPRAYING, true), Block.UPDATE_ALL);
                level.scheduleTick(pos, this, DollBlockEntity.SPRAY_TICKS);
            }
            return InteractionResult.CONSUME;
        }
        // 小嗵玩偶：右键跳一下并叫一声
        if (level.getBlockEntity(pos) instanceof DollBlockEntity doll) {
            doll.jump();
            level.playSound(null, pos, PerAsperaAdAstraMod.DOLL_AMBIENT.get(),
                    net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DollBlockEntity(pos, state);
    }

    /** 3 秒到了：把「正在洒水」关掉，鱼落回地面，雨声也收掉。 */
    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (state.getValue(SPRAYING)) {
            level.setBlock(pos, state.setValue(SPRAYING, false), Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(pos) instanceof DollBlockEntity fish && fish.isSpraySoundPlaying()) {
            fish.setSpraySoundPlaying(false);
            stopSpraySound(level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5);
        }
    }

    /**
     * 大丑鱼停在最高点洒水期间，每一刻在它下方洒落水滴，并定期溅起水花；所有在附近的玩家都能看到。
     * 雨声只在升到顶时播一次，开始落下时用停止声音的包把它切掉，
     * 否则原版雨声本身有好几秒长，会一直拖到鱼落回地面以后。
     */
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(COLOR) != UGLY_FISH_COLOR) {
            return null;
        }
        return (lvl, pos, blockState, blockEntity) -> {
            if (!(blockEntity instanceof DollBlockEntity fish) || !(lvl instanceof net.minecraft.server.level.ServerLevel server)) {
                return;
            }
            // 粒子从停在最高点的鱼顶上落下
            double x = pos.getX() + 0.5;
            double y = pos.getY() + DollBlockEntity.SPRAY_HEIGHT + 0.5;
            double z = pos.getZ() + 0.5;
            long tick = lvl.getGameTime();
            if (fish.isSprayingAtTop(tick)) {
                if (!fish.isSpraySoundPlaying()) {
                    fish.setSpraySoundPlaying(true);
                    // 用 BLOCKS 这个音源，方便待会儿精确掐掉——原版下雨用的是 WEATHER，不会误伤
                    server.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.WEATHER_RAIN,
                            net.minecraft.sounds.SoundSource.BLOCKS, 0.35F, 1.0F);
                }
                if (tick % 2 == 0) {
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.FALLING_WATER,
                            x, y, z, 4, 0.35, 0.1, 0.35, 0.05);
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.RAIN,
                            x, y + 0.1, z, 3, 0.4, 0.05, 0.4, 0.0);
                }
                if (tick % 8 == 0) {
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,
                            x, pos.getY() + 0.05, z, 4, 0.4, 0.05, 0.4, 0.0);
                }
            } else if (fish.isSpraySoundPlaying()) {
                // 到顶的那一段结束（开始下落），立即停掉雨声
                fish.setSpraySoundPlaying(false);
                stopSpraySound(server, x, y, z);
            }
        };
    }

    /** 让附近玩家停止播放这道洒水雨声。 */
    private static void stopSpraySound(net.minecraft.server.level.ServerLevel server, double x, double y, double z) {
        net.minecraft.network.protocol.game.ClientboundStopSoundPacket packet =
                new net.minecraft.network.protocol.game.ClientboundStopSoundPacket(
                        net.minecraft.sounds.SoundEvents.WEATHER_RAIN.getLocation(),
                        net.minecraft.sounds.SoundSource.BLOCKS);
        double range = 64.0 * 64.0;
        for (net.minecraft.server.level.ServerPlayer player : server.players()) {
            if (player.distanceToSqr(x, y, z) <= range) {
                player.connection.send(packet);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        // 洒到一半被拆掉也把雨声收掉，不留尾巴
        if (!state.is(newState.getBlock()) && setSpraySoundOff(level, pos)) {
            stopSpraySound((net.minecraft.server.level.ServerLevel) level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static boolean setSpraySoundOff(Level level, BlockPos pos) {
        if (level instanceof net.minecraft.server.level.ServerLevel
                && level.getBlockEntity(pos) instanceof DollBlockEntity fish && fish.isSpraySoundPlaying()) {
            fish.setSpraySoundPlaying(false);
            return true;
        }
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, CollisionContext context) {
        // 飘在空中洒水时下面什么都不留，走过去不会撞到看不见的箱子
        if (state.getValue(SPRAYING)) {
            return Shapes.empty();
        }
        if (state.getValue(COLOR) == UGLY_FISH_COLOR) {
            return switch (state.getValue(FACING)) {
                case EAST, WEST -> FISH_SHAPE_EW;
                default -> FISH_SHAPE_NS;
            };
        }
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.getShape(state, level, pos, context);
    }

    @Override
    protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.MODEL;
    }
}
