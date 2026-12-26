package com.example.clutchbucket;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;

@Mod(ClutchBucket.MODID)
public class ClutchBucket {
    public static final String MODID = "clutchbucket";
    private static final float MIN_FALL = 4.0F;   // blocks
    private static final int WATER_TICKS = 12;    // how long the splash stays

    private static class Splash {
        final ServerLevel level;
        final BlockPos pos;
        int ticks = WATER_TICKS;

        Splash(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        void remove() {
            if (level.getBlockState(pos).is(Blocks.WATER)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private final List<Splash> splashes = new ArrayList<>();

    public ClutchBucket() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, this::onFall);
        MinecraftForge.EVENT_BUS.addListener(this::onTick);
        MinecraftForge.EVENT_BUS.addListener(this::onStopping);
    }

    private void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getDistance() <= MIN_FALL
                || player.isShiftKeyDown()          // sneak to turn it off
                || player.getAbilities().mayfly
                || !hasWaterBucket(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        if (level.dimensionType().ultraWarm() || !level.getBlockState(pos).isAir()) {
            return; // no water in the Nether, and never replace a block
        }

        event.setCanceled(true);
        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        splashes.add(new Splash(level, pos));
        player.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.SPLASH,
                player.getX(), player.getY() + 0.2, player.getZ(), 60, 0.6, 0.2, 0.6, 0.2);
    }

    private static boolean hasWaterBucket(ServerPlayer player) {
        if (player.getOffhandItem().is(Items.WATER_BUCKET)) {
            return true;
        }
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (player.getInventory().getItem(slot).is(Items.WATER_BUCKET)) {
                return true;
            }
        }
        return false;
    }

    private void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Iterator<Splash> iterator = splashes.iterator();
        while (iterator.hasNext()) {
            Splash splash = iterator.next();
            if (--splash.ticks <= 0) {
                splash.remove(); // the water goes "back in the bucket"
                splash.level.playSound(null, splash.pos,
                        SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                iterator.remove();
            }
        }
    }

    private void onStopping(ServerStoppingEvent event) {
        splashes.forEach(Splash::remove);
        splashes.clear();
    }
}
