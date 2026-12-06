package com.fantamomo.mc.amongus.manager

import com.fantamomo.mc.amongus.AmongUsConstants
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.player.HumanAmongUsPlayer
import com.fantamomo.mc.amongus.util.CustomPersistentDataTypes
import com.fantamomo.mc.amongus.util.HasGame
import com.fantamomo.mc.amongus.util.removeItemIf
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

@OptIn(ExperimentalContracts::class)
object ItemManager {

    @Suppress("NOTHING_TO_INLINE")
    inline fun ItemStack.mark(): ItemStack {
        contract { returnsParameter(this@mark) }
        return markItem(this)
    }

    @Suppress("NOTHING_TO_INLINE")
    context(hasGame: HasGame)
    inline fun ItemStack.markWithGame(): ItemStack {
        contract { returnsParameter(this@markWithGame) }
        return markItem(this, hasGame.game)
    }

    @Suppress("NOTHING_TO_INLINE")
    inline fun ItemStack.mark(game: Game): ItemStack {
        contract { returnsParameter(this@mark) }
        return markItem(this, game)
    }

    fun markItem(itemStack: ItemStack): ItemStack {
        contract { returnsParameter(itemStack) }

        itemStack.editPersistentDataContainer {
            it.set(RUNTIME_ID_KEY, PersistentDataType.LONG, AmongUsConstants.CURRENT_RUNTIME_ID)
        }

        return itemStack
    }

    fun markItem(itemStack: ItemStack, game: Game): ItemStack {
        contract { returnsParameter(itemStack) }

        itemStack.editPersistentDataContainer {
            it.set(RUNTIME_ID_KEY, PersistentDataType.LONG, AmongUsConstants.CURRENT_RUNTIME_ID)
            it.set(GAME_ID_KEY, CustomPersistentDataTypes.UUID, game.uuid)
        }

        return itemStack
    }

    fun onPlayerJoin(player: Player, amongUsPlayer: HumanAmongUsPlayer?) {
        val inAGame = amongUsPlayer != null
        player.inventory.removeItemIf { stack ->
            val pdc = stack.persistentDataContainer
            if (!pdc.has(RUNTIME_ID_KEY, PersistentDataType.LONG)) return@removeItemIf false
            if (pdc.get(RUNTIME_ID_KEY, PersistentDataType.LONG) != AmongUsConstants.CURRENT_RUNTIME_ID) return@removeItemIf true

            inAGame && pdc.has(GAME_ID_KEY, CustomPersistentDataTypes.UUID) &&
                    pdc.get(GAME_ID_KEY, CustomPersistentDataTypes.UUID) != amongUsPlayer.game.uuid
        }
    }
}