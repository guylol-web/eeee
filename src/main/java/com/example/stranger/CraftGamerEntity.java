package com.example.stranger;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.entity.player.Player;

public class CraftGamerEntity extends PathfinderMob {
    private BlockPos digging;
    private int digTicks;

    public CraftGamerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 96.0)
                .add(Attributes.ATTACK_DAMAGE, 7.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Called every tick while he is coming for the player. */
    public void chase(Player player, boolean underground) {
        getLookControl().setLookAt(player, 30.0F, 30.0F);
        setSprinting(true);

        if (digging != null) {
            dig();
            return;
        }
        if (tickCount % 10 != 0) return;

        Path path = getNavigation().createPath(player, 1);
        if (path != null && (path.canReach() || !underground)) {
            getNavigation().moveTo(path, 1.0);
            return;
        }

        getNavigation().stop();
        BlockPos next = findBlockToDig(player);
        if (next != null) {
            digging = next;
            digTicks = 0;
        } else {
            Direction dir = directionTo(player);
            BlockPos front = blockPosition().relative(dir);
            getMoveControl().setWantedPosition(front.getX() + 0.5, getY(), front.getZ() + 0.5, 1.0);
            if (player.getY() > getY() + 1) getJumpControl().jump();
        }
    }

    private Direction directionTo(Player player) {
        double dx = player.getX() - getX();
        double dz = player.getZ() - getZ();
        return Direction.getNearest(dx, 0, dz);
    }

    /** Picks the next block for a tunnel or staircase toward the player. */
    private BlockPos findBlockToDig(Player player) {
        BlockPos pos = blockPosition();
        double dx = player.getX() - getX();
        double dz = player.getZ() - getZ();
        double dy = player.getY() - getY();
        BlockPos front = pos.relative(directionTo(player));

        BlockPos[] wanted;
        if (dx * dx + dz * dz < 2.0 && dy < -1) {
            wanted = new BlockPos[] { pos.below() };
        } else if (dy < -1) {
            wanted = new BlockPos[] { front.above(), front, front.below() };
        } else if (dy > 1) {
            wanted = new BlockPos[] { pos.above(2), front.above(2), front.above() };
        } else {
            wanted = new BlockPos[] { front.above(), front };
        }
        for (BlockPos p : wanted) {
            if (canDig(p)) return p;
        }
        return null;
    }

    private boolean canDig(BlockPos p) {
        BlockState state = level().getBlockState(p);
        // Leaves chests, furnaces, bedrock and water/lava alone.
        return !state.getCollisionShape(level(), p).isEmpty()
                && !state.hasBlockEntity()
                && state.getDestroySpeed(level(), p) >= 0;
    }

    private void dig() {
        ServerLevel level = (ServerLevel) level();
        if (!canDig(digging)) {
            digging = null;
            return;
        }
        getNavigation().stop();
        getLookControl().setLookAt(digging.getX() + 0.5, digging.getY() + 0.5, digging.getZ() + 0.5);
        digTicks++;
        if (digTicks % 4 == 1) {
            swing(InteractionHand.MAIN_HAND);
            SoundType sound = level.getBlockState(digging).getSoundType();
            level.playSound(null, digging, sound.getHitSound(), SoundSource.BLOCKS, 1.0F, 0.8F);
        }
        level.destroyBlockProgress(getId(), digging, digTicks * 10 / 14);
        if (digTicks >= 14) {
            level.destroyBlockProgress(getId(), digging, -1);
            level.destroyBlock(digging, false, this);
            digging = null;
        }
    }
}
