package com.kamaarion.spellorigins.events.compat;

import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Origin power tied to the Geomancy Plus compat: grants a tremor-step effect
 * to the origin-holder when hit by a spell cast by a non-player (e.g. a hostile
 * mob's spell attack), provided Geomancy Plus is loaded.
 */
@Mod.EventBusSubscriber
public class GeomancyPlusEvents {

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
        if (attacker instanceof ServerPlayer) return; // only trigger for spells cast by non-players

        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        if (hasPower(player, "spellorigins:geo/tremor")) {
            player.getServer().getCommands().performPrefixedCommand(
                    player.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                    "effect give " + player.getName().getString() + " gtbcs_geomancy_plus:tremor_step_effect 100 2"
            );
        }
    }
}