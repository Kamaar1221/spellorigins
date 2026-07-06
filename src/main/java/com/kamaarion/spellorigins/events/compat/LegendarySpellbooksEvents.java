package com.kamaarion.spellorigins.events.compat;

import dev.higurashi.legendary_spellbooks.registries.LSAttributeRegistry;
import dev.higurashi.legendary_spellbooks.registries.LSSchoolRegistry;
import dev.higurashi.legendary_spellbooks.common.entities.spell.summoned.SummonedAnnihilationPursuerEntity;
import dev.higurashi.legendary_spellbooks.common.entities.spell.summoned.SummonedFlamebornGuardEntity;
import dev.higurashi.legendary_spellbooks.common.entities.spell.summoned.SummonedFlamebornWarriorEntity;
import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Origin powers tied specifically to Legendary Spellbooks' Annihilation school:
 * partial true damage on Annihilation hits, and a chance to summon temporary
 * allies (Flameborn Guards/Warriors or an Annihilation Pursuer) when the
 * origin-holder is hit.
 */
@Mod.EventBusSubscriber
public class LegendarySpellbooksEvents {

    // Holds the "true damage" portion of Annihilation hits until after armor mitigation resolves
    private static final Map<UUID, Float> pendingAnnihilationTrueDamage = new HashMap<>();

    // Tracks Annihilation-summoned allies so they can be removed once their lifespan expires
    private record TimedSummon(Mob entity, ServerLevel level, long expiryTick) {}
    private static final List<TimedSummon> timedAnnihilationSummons = new ArrayList<>();

    /**
     * Convenience wrapper around the "power has" command trick used throughout these classes.
     * Doesn't change the underlying cost of the check (still a full command dispatch),
     * but keeps call sites short and gives a single place to swap the implementation later.
     */
    private static boolean hasPower(ServerPlayer player, String powerId) {
        return player.getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                "power has " + player.getName().getString() + " " + powerId
        ) == 1;
    }

    private static double getAnnihilationSpellPower(LivingEntity entity) {
        Attribute attribute = LSAttributeRegistry.ANNIHILATION_SPELL_POWER.get();
        if (entity.getAttribute(attribute) == null) return 1.0;
        return entity.getAttributeValue(attribute); // 1.0 = baseline/no bonus
    }

    private static boolean isAnnihilationSchool(SpellDamageEvent event) {
        try {
            var school = event.getSpellDamageSource().spell().getSchoolType();
            return school == LSSchoolRegistry.ANNIHILATION.get();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 10% of Annihilation-school damage becomes true damage (bypasses armor/resistance).
     */
    @SubscribeEvent
    public static void spelldmgevent(SpellDamageEvent event) {
        if (!(event.getSpellDamageSource().getEntity() instanceof LivingEntity attacker)) return;
        if (!(attacker instanceof ServerPlayer player)) return;

        if (!isAnnihilationSchool(event)) return;
        if (!hasPower(player, "spellorigins:annihilation/annihilationtrue")) return;

        float trueDamage = event.getAmount() * 0.10f;
        event.setAmount(event.getAmount() - trueDamage);
        pendingAnnihilationTrueDamage.merge(event.getEntity().getUUID(), trueDamage, Float::sum);
    }

    /**
     * Chance to summon allies when the origin-holder takes damage.
     */
    @SubscribeEvent
    public static void livingHurtEvent(LivingHurtEvent event) {
        // Player being damaged
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;

        // Ignore environmental damage
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker))
            return;

        if (!hasPower(player, "spellorigins:annihilation/annihilationsummon"))
            return;

        CompoundTag persistentData = player.getPersistentData();
        long gameTime = player.level().getGameTime();
        long cooldownUntil = persistentData.getLong("spellorigins:annihilation_summon_cooldown");

        if (gameTime < cooldownUntil)
            return;

        ServerLevel level = (ServerLevel) player.level();

        float spellPower = (float) getAnnihilationSpellPower(player);

        // Scale spell level from spell power
        int spellLevel = Mth.clamp(
                1 + (int) ((spellPower - 1.0F) * 2.0F),
                1,
                5
        );

        double knightChance = 0.10 * spellPower;
        double pursuerChance = 0.05 * spellPower;
        double roll = level.random.nextDouble();

        boolean summoned = false;

        if (roll <= knightChance) {

            spawnFlamebornSquad(
                    level,
                    player,
                    attacker,
                    spellLevel,
                    spellPower,
                    gameTime
            );

            summoned = true;

        } else if (roll <= knightChance + pursuerChance) {

            spawnPursuer(
                    level,
                    player,
                    attacker,
                    spellLevel,
                    spellPower,
                    gameTime
            );

            summoned = true;
        }

        if (summoned) {
            persistentData.putLong(
                    "spellorigins:annihilation_summon_cooldown",
                    gameTime + 20 * 60 * 5
            );
        }
    }

    private static void spawnFlamebornSquad(
            ServerLevel level,
            ServerPlayer player,
            LivingEntity attacker,
            int spellLevel,
            float spellPower,
            long gameTime
    ) {
        for (int i = 0; i < 3; i++) {

            Mob mob;

            if (level.random.nextBoolean()) {

                SummonedFlamebornGuardEntity guard =
                        new SummonedFlamebornGuardEntity(level, player);

                guard.setupAttributes(spellLevel, spellPower);
                mob = guard;

            } else {

                SummonedFlamebornWarriorEntity warrior =
                        new SummonedFlamebornWarriorEntity(level, player);

                warrior.setupAttributes(spellLevel, spellPower);
                mob = warrior;
            }

            mob.moveTo(
                    player.getX() + Utils.getRandomScaled(4),
                    player.getY(),
                    player.getZ() + Utils.getRandomScaled(4),
                    player.getYRot(),
                    0
            );

            mob.setTarget(attacker);

            if (level.addFreshEntity(mob)) {
                timedAnnihilationSummons.add(
                        new TimedSummon(
                                mob,
                                level,
                                gameTime + 20 * 60 * 10
                        )
                );
            }
        }
    }

    private static void spawnPursuer(
            ServerLevel level,
            ServerPlayer player,
            LivingEntity attacker,
            int spellLevel,
            float spellPower,
            long gameTime
    ) {
        SummonedAnnihilationPursuerEntity pursuer =
                new SummonedAnnihilationPursuerEntity(level, player);

        pursuer.setupAttributes(spellLevel, spellPower);

        pursuer.moveTo(
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getYRot(),
                0
        );

        pursuer.setTarget(attacker);

        if (level.addFreshEntity(pursuer)) {
            timedAnnihilationSummons.add(
                    new TimedSummon(
                            pursuer,
                            level,
                            gameTime + 20 * 60 * 3
                    )
            );
        }
    }

    /**
     * Applies the Annihilation true-damage portion (stored in spelldmgevent) after
     * armor/potion mitigation has already resolved, so it bypasses those reductions.
     */
    @SubscribeEvent
    public static void applyAnnihilationTrueDamage(LivingDamageEvent event) {
        Float trueDamage = pendingAnnihilationTrueDamage.remove(event.getEntity().getUUID());
        if (trueDamage != null && trueDamage > 0f) {
            event.setAmount(event.getAmount() + trueDamage);
        }
    }

    /**
     * Expires Annihilation-summoned allies once their lifespan runs out.
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || timedAnnihilationSummons.isEmpty()) return;

        timedAnnihilationSummons.removeIf(summon -> {
            if (!summon.entity().isAlive()) return true;
            if (summon.level().getGameTime() >= summon.expiryTick()) {
                summon.entity().discard();
                return true;
            }
            return false;
        });
    }
}