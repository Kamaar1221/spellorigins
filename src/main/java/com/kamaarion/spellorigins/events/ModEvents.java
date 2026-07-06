package com.kamaarion.spellorigins.events;

import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;


import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.capabilities.magic.SummonManager;
import io.redspace.ironsspellbooks.entity.mobs.SummonedVex;
import io.redspace.ironsspellbooks.registries.EntityRegistry;
import io.redspace.ironsspellbooks.registries.MobEffectRegistry;
import io.redspace.ironsspellbooks.spells.fire.HeatSurgeSpell;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Objects;


@Mod.EventBusSubscriber
public class ModEvents {

    @SubscribeEvent
    public static void spelldmgevent(SpellDamageEvent event) {
        if (!(event.getSpellDamageSource().getEntity() instanceof LivingEntity attacker)) return;

        if (attacker instanceof ServerPlayer player) {

            // ommand source
            CommandSourceStack silentSource = player.createCommandSourceStack()
                    .withSuppressedOutput() // suppress success/failure feedback
                    .withPermission(4);     // make sure it can run admin commands


            // command run
            if (player.getServer().getCommands().performPrefixedCommand(silentSource, "power has " + player.getName().getString() + " spellorigins:fire/spellflame") == 1) {
                event.getEntity().setSecondsOnFire((int) (10 * player.getAttributeValue(AttributeRegistry.FIRE_SPELL_POWER.get())));
                if (Math.random() <= 0.3 * attacker.getAttributeValue(AttributeRegistry.FIRE_SPELL_POWER.get())) {
                    AbstractSpell spell = (new HeatSurgeSpell());
                    spell.castSpell(player.level(), 3, player, MagicData.getPlayerMagicData(player).getCastSource(), false);
                }
            } else if (player.getServer().getCommands().performPrefixedCommand(silentSource, "power has " + player.getName().getString() + " spellorigins:spellfreeze") == 1) {
                event.getEntity().setTicksFrozen(10);

            } else if (player.getServer().getCommands().performPrefixedCommand(silentSource, "power has " + player.getName().getString() + " spellorigins:nature/naturesblight") == 1) {
                event.getEntity().addEffect(new MobEffectInstance(MobEffectRegistry.BLIGHT.get(), 20000, 2));
                System.out.println("de");

            } else if (player.getServer().getCommands().performPrefixedCommand(silentSource, "power has " + player.getName().getString() + " spellorigins:holy/smite") == 1) {
                if (event.getEntity().getMobType() == MobType.UNDEAD) {
                    event.setAmount((float) (event.getAmount() * 2));
                }
            } else if (player.getServer().getCommands().performPrefixedCommand(silentSource, "power has " + player.getName().getString() + " spellorigins:lightning/lightningsummon") == 1) {
                // 30% chance * lightning power
                if (Math.random() <= 0.3 * attacker.getAttributeValue(AttributeRegistry.LIGHTNING_SPELL_POWER.get())) {


                    player.getServer().getCommands().performPrefixedCommand(silentSource, "summon minecraft:lightning_bolt " + (event.getEntity().getX() + 5) + " " + event.getEntity().getY() + " " + event.getEntity().getZ());
                    player.getServer().getCommands().performPrefixedCommand(silentSource, "summon minecraft:lightning_bolt " + (event.getEntity().getX() + 5) + " " + event.getEntity().getY() + " " + event.getEntity().getZ());
                    player.getServer().getCommands().performPrefixedCommand(silentSource, "summon minecraft:lightning_bolt " + event.getEntity().getX() + " " + event.getEntity().getY() + " " + (event.getEntity().getZ() + 5));
                    player.getServer().getCommands().performPrefixedCommand(silentSource, "summon minecraft:lightning_bolt " + event.getEntity().getX() + " " + event.getEntity().getY() + " " + (event.getEntity().getZ() - 5));
                } else {
                    player.getServer().getCommands().performPrefixedCommand(silentSource, "summon minecraft:lightning_bolt " + player.getX() + " " + player.getY() + " " + player.getZ());
                }
            } else if (player.getServer().getCommands().performPrefixedCommand(
                    silentSource,
                    "power has " + player.getName().getString() + " spellorigins:evocation/evocationsummon") == 1) {

                System.out.println("[SpellOrigins] Passed power check.");

                double spellPower = attacker.getAttributeValue(AttributeRegistry.EVOCATION_SPELL_POWER.get());
                System.out.println("[SpellOrigins] Evocation Spell Power: " + spellPower);

                double chance = 0.1 * spellPower;
                double roll = Math.random();

                System.out.println("[SpellOrigins] Roll: " + roll + " | Required: <= " + chance);

                if (roll <= chance) {
                    System.out.println("[SpellOrigins] Passed random chance.");

                    CompoundTag persistentData = player.getPersistentData();
                    long gameTime = player.level().getGameTime();
                    long cooldownUntil = persistentData.getLong("spellorigins:vex_summon_cooldown");

                    System.out.println("[SpellOrigins] Game Time: " + gameTime);
                    System.out.println("[SpellOrigins] Cooldown Until: " + cooldownUntil);

                    if (gameTime < cooldownUntil) {
                        System.out.println("[SpellOrigins] Still on cooldown.");
                        return;
                    }

                    int summonTime = 20 * 60 * 10; // 10 minutes

                    System.out.println("[SpellOrigins] Entity Type: " + EntityRegistry.SUMMONED_VEX.get());

                    // summon 2 vex
                    for (int i = 0; i < 2; i++) {
                        System.out.println("[SpellOrigins] Creating vex #" + (i + 1));

                        SummonedVex vex = new SummonedVex(EntityRegistry.SUMMONED_VEX.get(), player.level());

                        // Spawn them farther apart
                        vex.moveTo(
                                player.getX() + Utils.getRandomScaled(4),
                                player.getEyeY(),
                                player.getZ() + Utils.getRandomScaled(4)
                        );

                        vex.finalizeSpawn(
                                (ServerLevel) player.level(),
                                player.level().getCurrentDifficultyAt(vex.getOnPos()),
                                MobSpawnType.MOB_SUMMONED,
                                null,
                                null
                        );

                        // Register the owner
                        SummonManager.setOwner(vex, player);

                        // Force the vex to attack the entity that triggered the summon
                        vex.setTarget(event.getEntity());
                        vex.setLastHurtMob(event.getEntity());

                        boolean spawned = player.level().addFreshEntity(vex);
                        System.out.println("[SpellOrigins] Spawn success: " + spawned);
                    }

                    persistentData.putLong("spellorigins:vex_summon_cooldown", gameTime + summonTime);
                    System.out.println("[SpellOrigins] Cooldown reset.");
                } else {
                    System.out.println("[SpellOrigins] Failed random chance.");
                }
            }
        }
    }

    @SubscribeEvent
    public static void spellcast(SpellPreCastEvent event){
        if(event.getEntity().getServer().getCommands().performPrefixedCommand(event.getEntity().createCommandSourceStack().withSuppressedOutput().withPermission(4), "power has " + event.getEntity().getName().getString() + " spellorigins:holy/bowonlytogod") == 1) {

            if (event.getSchoolType() == SchoolRegistry.BLOOD.get() | event.getSchoolType() == SchoolRegistry.ELDRITCH.get()) {
                event.setCanceled(true);
                event.getEntity().sendSystemMessage(Component.literal("Bow only to god"));
            }
        }
        if(event.getEntity().getServer().getCommands().performPrefixedCommand(event.getEntity().createCommandSourceStack().withSuppressedOutput().withPermission(4), "power has " + event.getEntity().getName().getString() + " spellorigins:nospells") == 1) {
            if (!Objects.equals(event.getSpellId(), "irons_spellbooks:counterspell")) {
                event.setCanceled(true);
                System.out.println(event.getSpellId());
            }
        }
    }
    @SubscribeEvent
    public static void takelightningdamage(LivingDamageEvent event) {
        if (event.getSource().is(DamageTypes.LIGHTNING_BOLT)) {
            // server only
            if (event.getEntity() instanceof ServerPlayer player) {

                if (player.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withSuppressedOutput() .withPermission(4) , "power has " + player.getName().getString() + " spellorigins:lightning/lightningsummon") == 1) {

                    event.setAmount(event.getAmount() / 3);
                }
            }
        }
    }
    @SubscribeEvent
    public static void onTeleport(EntityTeleportEvent event) {
        // server only
        if (event.getEntity() instanceof ServerPlayer player) {
            if (player.getServer().getCommands().performPrefixedCommand(event.getEntity().createCommandSourceStack().withSuppressedOutput().withPermission(4), "power has " + player.getName().getString() + " spellorigins:ender/enderbility") == 1) {

                player.addEffect(new MobEffectInstance(MobEffectRegistry.EVASION.get(), (int) (300 * player.getAttributeValue(AttributeRegistry.ENDER_SPELL_POWER.get())), 1, false, false, true));
            }

        }
    }
    @SubscribeEvent
    public static void onEndermanAnger(EnderManAngerEvent event) {
        // server only
        if (event.getPlayer() instanceof ServerPlayer player) {
            if (player.getServer().getCommands().performPrefixedCommand(event.getEntity().createCommandSourceStack().withSuppressedOutput().withPermission(4), "power has " + player.getName().getString() + " spellorigins:ender/enderspellresist") == 1) {
                event.setCanceled(true);
            }
        }
    }
    @SubscribeEvent
    public static void onRecieveEffect(MobEffectEvent.Applicable event) {
        // server only
        if (event.getEntity() instanceof ServerPlayer player) {
            if (player.getServer().getCommands().performPrefixedCommand(event.getEntity().createCommandSourceStack().withSuppressedOutput().withPermission(4), "power has " + player.getName().getString() + " spellorigins:icespellresist") == 1) {

                if (event.getEffectInstance().getEffect() == MobEffectRegistry.CHILLED.get()) {
                    event.setCanceled(true);
                }
            }
        }
    }

}