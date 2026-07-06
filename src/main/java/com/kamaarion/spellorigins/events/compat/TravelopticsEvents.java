package com.kamaarion.spellorigins.events.compat;

import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Origin power tied to the Traveloptics compat: applies the "wet" effect to
 * whatever the origin-holder hits with a spell, provided Traveloptics is loaded.
 */
@Mod.EventBusSubscriber
public class TravelopticsEvents {

    /**
     * Convenience wrapper around the "power has" command trick used throughout these classes.
     */
    private static boolean hasPower(ServerPlayer player, String powerId) {
        return player.getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                "power has " + player.getName().getString() + " " + powerId
        ) == 1;
    }

    @SubscribeEvent
    public static void spelldmgevent(SpellDamageEvent event) {
        if (!(event.getSpellDamageSource().getEntity() instanceof LivingEntity attacker)) return;
        if (!(attacker instanceof ServerPlayer player)) return;

        if (hasPower(player, "spellorigins:aqua/wet")) {
            // cast command to only apply if mod loaded, + no dependency needed
            player.getServer().getCommands().performPrefixedCommand(
                    player.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                    "effect give " + event.getEntity().getStringUUID() + " traveloptics:wet 200 2"
            );
        }
    }
}