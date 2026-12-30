package com.example.stranger;

import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Controls when CraftGamer817 joins, what he does and when he leaves. */
public class Visits {
    private static final String NAME = "CraftGamer817";
    // This particular UUID gives the classic Steve skin in the player list.
    private static final UUID FAKE_ID = new UUID(0L, 15L);

    private static final int FIRST_DELAY = 20 * 5;    // 5 seconds after spawning
    private static final int RETURN_DELAY = 20 * 90;  // 90 seconds between visits

    private UUID target;
    private CraftGamerEntity stranger;
    private int timer;
    private int stare;
    private int visit;

    @SubscribeEvent
    public void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (target != null) return;
        target = event.getEntity().getUUID();
        timer = FIRST_DELAY;
        visit = 0;
    }

    @SubscribeEvent
    public void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().getUUID().equals(target)) return;
        if (stranger != null) leave(event.getEntity().getServer());
        target = null;
    }

    @SubscribeEvent
    public void onStop(ServerStoppedEvent event) {
        target = null;
        stranger = null;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || target == null) return;
        MinecraftServer server = event.getServer();
        ServerPlayer player = server.getPlayerList().getPlayer(target);
        if (player == null) return;

        if (stranger == null) {
            if (timer > 0) timer--;
            else if (player.isAlive() && player.level().dimension() == Level.OVERWORLD) arrive(server, player);
            return;
        }

        if (!stranger.isAlive() || !player.isAlive() || stranger.level() != player.level()) {
            leave(server);
            return;
        }

        ServerLevel level = player.serverLevel();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                player.getBlockX(), player.getBlockZ());
        boolean underground = player.getY() < surface - 3;

        ItemStack held = underground ? new ItemStack(Items.IRON_PICKAXE) : ItemStack.EMPTY;
        if (!stranger.getItemInHand(InteractionHand.MAIN_HAND).is(held.getItem())) {
            stranger.setItemSlot(EquipmentSlot.MAINHAND, held);
        }

        boolean close = stranger.distanceTo(player) < 2.5F && stranger.hasLineOfSight(player);

        // First visit: stop, stare for 4 seconds, leave.
        if (visit == 1 && (close || stare > 0)) {
            stranger.getNavigation().stop();
            stranger.setSprinting(false);
            stranger.getLookControl().setLookAt(player, 30.0F, 30.0F);
            if (++stare >= 80) leave(server);
            return;
        }

        stranger.chase(player, underground);

        // Later visits: he does not stop.
        if (visit > 1 && close && stranger.tickCount % 15 == 0) {
            stranger.swing(InteractionHand.MAIN_HAND);
            stranger.doHurtTarget(player);
        }
    }

    private void arrive(MinecraftServer server, ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double angle = level.random.nextDouble() * Math.PI * 2;
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * 40);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * 40);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, y, z);

        CraftGamerEntity entity = StrangerMod.CRAFTGAMER.get().create(level);
        if (entity == null) return;
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        entity.setCustomName(Component.literal(NAME));
        entity.setCustomNameVisible(true);
        entity.setInvulnerable(true);
        if (!level.addFreshEntity(entity)) return;

        stranger = entity;
        stare = 0;
        visit++;

        ServerPlayer fake = FakePlayerFactory.get(level, new GameProfile(FAKE_ID, NAME));
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(EnumSet.of(
                ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE), List.of(fake)));
        announce(server, "multiplayer.player.joined");
    }

    private void leave(MinecraftServer server) {
        stranger.discard();
        stranger = null;
        timer = RETURN_DELAY;
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(FAKE_ID)));
        announce(server, "multiplayer.player.left");
    }

    private void announce(MinecraftServer server, String key) {
        server.getPlayerList().broadcastSystemMessage(
                Component.translatable(key, NAME).withStyle(ChatFormatting.YELLOW), false);
    }
}
