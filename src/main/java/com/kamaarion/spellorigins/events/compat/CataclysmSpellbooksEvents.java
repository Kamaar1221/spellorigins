package com.kamaarion.spellorigins.events.compat;

import com.github.L_Ender.cataclysm.init.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Origin powers themed around the Abyssal school (Cataclysm: Spellbooks).
 * Both mechanics key off the player's own damage/position rather than the
 * Abyssal school specifically, but the ready cue pulls the Leviathan Roar
 * sound from base L_Ender's Cataclysm (a hard dependency of Cataclysm:
 * Spellbooks anyway, so this doesn't add a new mod requirement).
 *
 * - firststrike: the first hit dealt (spell or melee) after a 30s cooldown deals +50% damage
 *   (+100% instead if the target hasn't aggroed the player), with a Leviathan Roar cue playing
 *   the moment the cooldown is ready again.
 * - tidalshift: damage dealt and movement speed scale with altitude — weaker high up,
 *   stronger underwater/at low altitude.
 */
@Mod.EventBusSubscriber
public class CataclysmSpellbooksEvents {

    private static final int HIGH_ALTITUDE_Y = 100;
    private static final int LOW_ALTITUDE_Y = 62; // sea level

    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("d4a1e7c2-3f6b-4c9a-8e2d-5b1f9a7c6e3d");
    private static final String SPEED_MODIFIER_NAME = "Abyssal Tidal Shift (Speed)";

    private enum Zone { HIGH, NEUTRAL, LOW }

    // Tracks each player's last-known zone so we only touch the attribute modifier on change
    private static final Map<UUID, Zone> lastZone = new HashMap<>();

    // First-strike cooldown tracking, kept in memory (not NBT) to rule out any
    // persistent-data timing/copy quirks as a source of double-procs
    private static final Map<UUID, Long> firstStrikeReadyTick = new HashMap<>();
    private static final Map<UUID, Boolean> firstStrikeNotified = new HashMap<>();

    private static boolean hasPower(ServerPlayer player, String powerId) {
        return player.getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                "power has " + player.getName().getString() + " " + powerId
        ) == 1;
    }

    private static Zone getZone(double y) {
        if (y > HIGH_ALTITUDE_Y) return Zone.HIGH;
        if (y < LOW_ALTITUDE_Y) return Zone.LOW;
        return Zone.NEUTRAL;
    }

    private static double getDamageMultiplier(Zone zone) {
        return switch (zone) {
            case HIGH -> 0.8;   // -20% damage above Y=100
            case LOW -> 1.2;    // +20% damage below Y=62 (sea level/underwater)
            case NEUTRAL -> 1.0;
        };
    }

    /**
     * True if the target is a Mob that hasn't aggroed the attacking player —
     * either no target at all, or targeting something/someone else.
     * Non-mob targets (e.g. other players) are never considered "unaggroed".
     */
    private static boolean isUnaggroed(LivingEntity target, ServerPlayer player) {
        if (!(target instanceof Mob mob)) return false;
        LivingEntity currentTarget = mob.getTarget();
        return currentTarget == null || currentTarget != player;
    }

    // ---------------------------------------------------------------
    // First strike bonus + altitude damage scaling
    // ---------------------------------------------------------------
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        float amount = event.getAmount();
        boolean modified = false;

        if (hasPower(player, "spellorigins:abyssal/firststrike")) {
            long gameTime = player.level().getGameTime();
            UUID id = player.getUUID();

            // getOrDefault + immediate put closes the window as tightly as this map allows —
            // there's no read-then-later-write gap for a second near-simultaneous hit to slip through
            long cooldownUntil = firstStrikeReadyTick.getOrDefault(id, 0L);

            System.out.println("[SpellOrigins][Abyssal] firststrike check — player=" + player.getName().getString()
                    + " gameTime=" + gameTime
                    + " cooldownUntil=" + cooldownUntil
                    + " damageSource=" + event.getSource().getMsgId()
                    + " incomingAmount=" + amount);

            if (gameTime >= cooldownUntil) {
                boolean ambush = isUnaggroed(event.getEntity(), player);
                float multiplier = ambush ? 2.0f : 1.5f; // +100% ambush vs +50% normal first strike
                amount *= multiplier;
                modified = true;
                firstStrikeReadyTick.put(id, gameTime + 20 * 30); // 30 seconds
                firstStrikeNotified.put(id, false); // re-arm the ready cue

                System.out.println("[SpellOrigins][Abyssal] firststrike PROCCED — ambush=" + ambush
                        + " multiplier=" + multiplier
                        + " new cooldownUntil=" + (gameTime + 20 * 30));
            }
        }

        if (hasPower(player, "spellorigins:abyssal/tidalshift")) {
            Zone zone = getZone(player.getY());
            amount *= getDamageMultiplier(zone);
            modified = true;
        }

        if (modified) {
            event.setAmount(amount);
        }
    }

    // ---------------------------------------------------------------
    // Altitude-based movement speed scaling
    // ---------------------------------------------------------------
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        // Only check every 10 ticks (0.5s) to cut down on command dispatch overhead
        if (player.tickCount % 10 != 0) return;

        checkFirstStrikeReadyCue(player);

        if (!hasPower(player, "spellorigins:abyssal/tidalshift")) {
            clearSpeedModifier(player);
            return;
        }

        Zone zone = getZone(player.getY());
        Zone previous = lastZone.get(player.getUUID());

        if (zone == previous) return; // unchanged, nothing to update
        lastZone.put(player.getUUID(), zone);

        AttributeInstance speedAttribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttribute == null) return;

        speedAttribute.removeModifier(SPEED_MODIFIER_ID);

        double speedFactor = switch (zone) {
            case HIGH -> -0.2;
            case LOW -> 0.2;
            case NEUTRAL -> 0.0;
        };

        if (speedFactor != 0.0) {
            speedAttribute.addTransientModifier(new AttributeModifier(
                    SPEED_MODIFIER_ID,
                    SPEED_MODIFIER_NAME,
                    speedFactor,
                    AttributeModifier.Operation.MULTIPLY_TOTAL
            ));
        }
    }

    /**
     * Plays a one-time cue to the player the moment their first-strike cooldown
     * finishes, so they know the bonus is armed again without needing to swing first.
     */
    private static void checkFirstStrikeReadyCue(ServerPlayer player) {
        if (!hasPower(player, "spellorigins:abyssal/firststrike")) return;

        UUID id = player.getUUID();
        long gameTime = player.level().getGameTime();
        long cooldownUntil = firstStrikeReadyTick.getOrDefault(id, 0L);
        boolean alreadyNotified = firstStrikeNotified.getOrDefault(id, true); // default true = no spurious first cue

        if (cooldownUntil > 0 && gameTime >= cooldownUntil && !alreadyNotified) {
            player.playNotifySound(ModSounds.LEVIATHAN_ROAR.get(), SoundSource.PLAYERS, 0.6f, 1.4f);
            firstStrikeNotified.put(id, true);
        }
    }

    private static void clearSpeedModifier(ServerPlayer player) {
        if (lastZone.remove(player.getUUID()) == null) return; // wasn't tracked, nothing to clear

        AttributeInstance speedAttribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttribute != null) {
            speedAttribute.removeModifier(SPEED_MODIFIER_ID);
        }
    }
}