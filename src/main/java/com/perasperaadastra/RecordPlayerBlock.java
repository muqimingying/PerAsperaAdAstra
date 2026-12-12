package com.perasperaadastra;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * 黑胶唱片机。
 * <p>
 * 与原版唱片机行为一致，但它是我们自己的方块，
 * 因此需要自己实现"放入唱片 / 取出唱片 / 计时 / 比较器输出"。
 */
public class RecordPlayerBlock extends BaseEntityBlock {

    public static final MapCodec<RecordPlayerBlock> CODEC = simpleCodec(RecordPlayerBlock::new);
    public static final BooleanProperty HAS_RECORD = BlockStateProperties.HAS_RECORD;
    /** 正面朝向：放置时面向玩家，决定唱臂转轴在世界的哪一侧。 */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 透明防尘盖是否打开。 */
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /**
     * 已不再使用：双声道现在只取决于耳机有没有戴在头上。
     * 这个属性保留下来只是为了兼容旧存档——以前配对过的唱片机会把它写进存档，删掉的话这些方块会读不回来。
     */
    @Deprecated
    public static final BooleanProperty STEREO = BooleanProperty.create("stereo");

    public RecordPlayerBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(HAS_RECORD, Boolean.valueOf(false))
                .setValue(OPEN, Boolean.valueOf(false))
                .setValue(STEREO, Boolean.valueOf(false)));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public MapCodec<RecordPlayerBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /**
     * 机器实际占据的范围：机身是 14 像素宽，防尘盖打开后最高接近 16 像素。
     * <p>
     * 改动机柜尺寸时这里要一起改（见客户端的 RecordPlayerRenderer）。
     * <p>
     * 必须如实返回：如果按默认的"整块方块"算，游戏会认为它把贴着的地面完全遮住，
     * 于是不再绘制地面朝上的那一面；而模型四周其实留有空隙，
     * 从空隙看过去就直接看穿了地面，看起来像机器周围有一圈是透明的。
     */
    /** 盖子关着时的高度：机身 4.2 像素加盖子 3.3 像素。 */
    private static final VoxelShape SHAPE_CLOSED = Shapes.box(
            1.0 / 16.0, 0.0, 1.0 / 16.0,
            15.0 / 16.0, 7.5 / 16.0, 15.0 / 16.0);
    /**
     * 盖子打开时（朝北摆放）：机身加盖子。盖子绕后缘的铰链向上转了 100°，立在机身后沿并略向后仰
     * （模型见 RecordPlayerRenderer 的 drawLid）。盖子上端会伸到后面的方块里，
     * 方块的选中范围只能在本格内，所以只算落在本格里的部分。
     */
    private static final VoxelShape SHAPE_BODY = Shapes.box(
            1.0 / 16.0, 0.0, 1.0 / 16.0,
            15.0 / 16.0, 4.2 / 16.0, 15.0 / 16.0);
    /**
     * 盖子立起来后向后仰，落在本格里的部分是后沿一块斜向上的薄板：贴着后沿处高到约 7.5 像素，
     * 到格子边缘处高到约 10.3 像素，宽 14 像素。这里用两级台阶来近似这个斜面。
     */
    private static final double LOW = 3.5 / 16.0, MID = 7.45 / 16.0, HIGH = 10.3 / 16.0;
    /** 盖子打开时的范围，按方块朝向转好：下标是方向的 2D 值（南 0、西 1、北 2、东 3）。 */
    private static final VoxelShape[] SHAPES_OPEN = {
            // 南：盖子在机身的北侧
            openShape(1.0 / 16.0, LOW, 0.0, 15.0 / 16.0, HIGH, 0.5 / 16.0,
                    1.0 / 16.0, LOW, 0.5 / 16.0, 15.0 / 16.0, MID, 1.1 / 16.0),
            // 西：盖子在机身的东侧
            openShape(15.5 / 16.0, LOW, 1.0 / 16.0, 1.0, HIGH, 15.0 / 16.0,
                    14.9 / 16.0, LOW, 1.0 / 16.0, 15.5 / 16.0, MID, 15.0 / 16.0),
            // 北：盖子在机身的南侧（模型的原始朝向）
            openShape(1.0 / 16.0, LOW, 15.5 / 16.0, 15.0 / 16.0, HIGH, 1.0,
                    1.0 / 16.0, LOW, 14.9 / 16.0, 15.0 / 16.0, MID, 15.5 / 16.0),
            // 东：盖子在机身的西侧
            openShape(0.0, LOW, 1.0 / 16.0, 0.5 / 16.0, HIGH, 15.0 / 16.0,
                    0.5 / 16.0, LOW, 1.0 / 16.0, 1.1 / 16.0, MID, 15.0 / 16.0)
    };

    private static VoxelShape openShape(double... box) {
        return Shapes.or(SHAPE_BODY,
                Shapes.box(box[0], box[1], box[2], box[3], box[4], box[5]),
                Shapes.box(box[6], box[7], box[8], box[9], box[10], box[11]));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? SHAPES_OPEN[state.getValue(FACING).get2DDataValue()] : SHAPE_CLOSED;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.getShape(state, level, pos, context);
    }

    /** 站在上面或贴着方块时的接触范围，也按盖子打开时的真实外形算，而不是整个方块。 */
    @Override
    protected VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return this.getShape(state, level, pos, CollisionContext.empty());
    }

    /**
     * 空手右键：防尘盖关着时把它掀开；已经掀开时，
     * 如果里面还有唱片，就把唱片退出来，盖子保持打开；没有唱片时把盖子合上。
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (state.getValue(OPEN)) {
            if (!level.isClientSide) {
                if (state.getValue(HAS_RECORD) && level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity playerBE) {
                    // 只退出唱片，不动盖子：取唱片时不应该顺手把盖子合上
                    playerBE.popOutTheItem();
                } else {
                    setLid(level, pos, state, false);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            setLid(level, pos, state, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** 切换防尘盖的状态，并播放与箱子相同的声音。 */
    private static void setLid(Level level, BlockPos pos, BlockState state, boolean open) {
        level.setBlock(pos, state.setValue(OPEN, Boolean.valueOf(open)), 3);
        level.playSound(null, pos,
                open ? net.minecraft.sounds.SoundEvents.CHEST_OPEN : net.minecraft.sounds.SoundEvents.CHEST_CLOSE,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, open ? 1.3F : 0.9F);
    }

    /** 手持唱片右键：放入并开始播放。 */
    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        // 注意：拿着耳机按住 Shift 右键时，游戏不会走到这里（按住 Shift 时游戏默认直接使用手里的物品）。
        // 绑定耳机的处理写在 PerAsperaAdAstraModCommon.onRightClickBlock 里。
        if (state.getValue(HAS_RECORD)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!stack.has(DataComponents.JUKEBOX_PLAYABLE)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }        if (!level.isClientSide) {
            // 放唱片时先把防尘盖掀开，能看到唱片落到转盘上
            if (!state.getValue(OPEN)) {
                setLid(level, pos, state, true);
                state = level.getBlockState(pos);
            }
            ItemStack itemstack = stack.consumeAndReturn(1, player);
            if (level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity playerBE) {
                playerBE.setTheItem(itemstack);
                level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, state));
            }
            player.awardStat(net.minecraft.stats.Stats.PLAY_RECORD);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** 方块被拆掉时，把唱片吐出来。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity playerBE) {
                playerBE.popOutTheItem();
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RecordPlayerBlockEntity(pos, state);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity playerBE
                && playerBE.getSongPlayer().isPlaying()) {
            return 15;
        }
        return 0;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** 比较器可以读出当前唱片绑定的 0-15 数值。 */
    @Override
    protected int getAnalogOutputSignal(BlockState blockState, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RecordPlayerBlockEntity playerBE
                ? playerBE.getComparatorOutput()
                : 0;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HAS_RECORD, OPEN, STEREO);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return state.getValue(HAS_RECORD)
                ? createTickerHelper(blockEntityType, PerAsperaAdAstraMod.RECORD_PLAYER_BE.get(), RecordPlayerBlockEntity::tick)
                : null;
    }
}
