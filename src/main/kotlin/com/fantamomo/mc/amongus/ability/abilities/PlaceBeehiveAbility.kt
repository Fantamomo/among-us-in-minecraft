package com.fantamomo.mc.amongus.ability.abilities

import com.fantamomo.mc.amongus.ability.Ability
import com.fantamomo.mc.amongus.ability.AssignedAbility
import com.fantamomo.mc.amongus.ability.builder.*
import com.fantamomo.mc.amongus.ability.item.AbilityItem
import com.fantamomo.mc.amongus.player.AmongUsPlayer
import com.fantamomo.mc.amongus.role.crewmates.BeekeeperRole
import com.fantamomo.mc.amongus.settings.SettingsKey
import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemType

object PlaceBeehiveAbility : Ability<PlaceBeehiveAbility, PlaceBeehiveAbility.AssignedPlaceBeehiveAbility> {
    override val id: String = "place_beehive"

    override fun assignTo(player: AmongUsPlayer) = AssignedPlaceBeehiveAbility(player)

    class AssignedPlaceBeehiveAbility(override val player: AmongUsPlayer) : AssignedAbility<PlaceBeehiveAbility, AssignedPlaceBeehiveAbility> {
        override val definition = PlaceBeehiveAbility
        @Suppress("UnstableApiUsage")
        override val items: List<AbilityItem> = listOf(
            abilityItem("place_beehive") {
                val role = player.role as? BeekeeperRole.AssignedBeekeeperRole ?: throw IllegalStateException("PlaceBeehiveAbility can only be used by a Beekeeper")

                val placeCooldown = timer(
                    "cooldown",
                    player.game.settings[SettingsKey.ROLES.BEEKEEPER.COOLDOWN]
                )

                // ---------- BLOCK CONDITIONS ----------

                requiresAlive()

                requiresNotInMeeting()

                condition(
                    BlockReason.custom("notMaxBeehives"),
                    Component.translatable("ability.place_beehive.place_beehive.tooltip")
                ) {
                    role.beehives.size >= role.maxBeehives
                }

                // ---------- ACTIVE ----------

                state(AbilityItemState.ACTIVE) {

                    render {
                        itemType = ItemType.BEE_SPAWN_EGG
                        translationKey = "ability.place_beehive.place_beehive.active"
                    }

                    onRightClick {
                        if (role.placeBeehive()) {

                            placeCooldown.start()
                        }
                    }
                }

                // ---------- BLOCKED ----------

                state(AbilityItemState.BLOCKED) {

                    render {
                        itemType = ItemType.BARRIER
                        when (ctx.getBlockReason()) {
                            BlockReason.Dead ->
                                translationKey = "ability.place_beehive.place_beehive.dead"
                            is BlockReason.Custom ->
                                translationKey = "ability.place_beehive.place_beehive.deactivate"
                            else -> {}
                        }
                    }
                }
            }
        )
    }
}