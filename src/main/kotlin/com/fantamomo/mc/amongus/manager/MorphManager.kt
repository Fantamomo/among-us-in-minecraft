package com.fantamomo.mc.amongus.manager

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.ability.builder.AbilityTimer
import com.fantamomo.mc.amongus.events.roles.MorphStartEvent
import com.fantamomo.mc.amongus.events.roles.MorphStopEvent
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.manager.ItemManager.mark
import com.fantamomo.mc.amongus.player.*
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.task.GuiAssignedTask
import com.fantamomo.mc.amongus.util.CustomPersistentDataTypes
import com.fantamomo.mc.amongus.util.GameProvider
import com.fantamomo.mc.amongus.util.internal.MorphSkinManager
import com.fantamomo.mc.amongus.util.log.elements.MorphActionElements
import com.fantamomo.mc.amongus.util.textComponent
import io.papermc.paper.datacomponent.DataComponentTypes
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.uuid.toJavaUuid
import kotlin.uuid.toKotlinUuid

class MorphManager(override val game: Game) : GameProvider {
    private val morphs: MutableMap<AmongUsPlayer, MorphedPlayer> = mutableMapOf()
    private val morphsToRemove: MutableSet<AmongUsPlayer> = mutableSetOf()
    private var camouflageStart: Instant? = null
    private var camouflageTarget: AmongUsPlayer? = null

    inner class MorphedPlayer(
        val player: AmongUsPlayer,
        val target: AmongUsPlayer,
        val abilityTimer: AbilityTimer? = null,
        var frames: List<MorphSkinManager.Skin>? = null,
        val start: Instant = Clock.System.now()
    ) {
        val remainingTime: Duration
            get() = (player.game.settings[SettingsKey.ROLES.MORPHLING.MORPH_DURATION] - (Clock.System.now() - start)).takeIf { it > Duration.ZERO }
                ?: Duration.ZERO

        val actionBar = if (player.isHuman) player.game.actionBarManager.part(
            player,
            "morph",
            ActionBarManager.ActionBarPartType.RIGHT,
            100
        ) else null

        var morphing: Boolean? = null
            private set
        private var animationFrames: List<MorphSkinManager.Skin>? = null
        private var animationIndex: Int = 0
        private var animationDelay: Int = 0
        private var animationOnFinish: (() -> Unit)? = null
        private val animationInterval = 5

        fun isValid() = getMorphedPlayer(player) === this

        fun playForwardAnimation() {
            val frames = this.frames ?: return
            morphing = true
            playAnimation(frames) {
                actionBar?.componentLike = com.fantamomo.mc.adventure.text.textComponent {
                    translatable("actionbar.morph.info") {
                        args {
                            string("player", target.name)
                        }
                    }
                }
            }
        }

        fun playBackwardAnimation(onFinish: () -> Unit) {
            val frames = this.frames ?: return
            morphing = false
            playAnimation(frames.reversed(), onFinish)
        }

        private fun playAnimation(
            frames: List<MorphSkinManager.Skin>,
            onFinish: (() -> Unit)? = null
        ) {
            animationFrames = frames
            animationIndex = 0
            animationDelay = 0
            animationOnFinish = onFinish
        }

        fun unmorph(animation: Boolean = true) {
            game.actionLog.add(MorphActionElements.EndMorph(player.uuid))
            if (animation && frames != null) {
                playBackwardAnimation {
                    if (camouflageStart == null) player.mannequinController.restoreAppearance()
                    actionBar?.remove()
                    morphsToRemove.add(player)
                    abilityTimer?.start(player.game.settings[SettingsKey.ROLES.MORPHLING.MORPH_COOLDOWN])
                }
            } else {
                abilityTimer?.start(player.game.settings[SettingsKey.ROLES.MORPHLING.MORPH_COOLDOWN])
                if (camouflageStart == null) player.mannequinController.restoreAppearance()
                actionBar?.remove()
                morphsToRemove.add(player)
            }
            game.eventManager.call(MorphStopEvent(player, target))
        }

        fun tick() {
            if (morphing != false) {
                if (remainingTime <= Duration.ZERO) {
                    unmorph()
                }
            }

            val frames = animationFrames ?: return

            if (++animationDelay < animationInterval) return
            animationDelay = 0

            if (player.isHuman) {
                val display = when (morphing) {
                    true -> com.fantamomo.mc.adventure.text.textComponent {
                        translatable("actionbar.morph.info.morphing") {
                            args { string("player", target.name) }
                        }
                    }

                    false -> com.fantamomo.mc.adventure.text.textComponent {
                        translatable("actionbar.morph.info.unmorphing")
                    }

                    null -> null
                }

                if (display != null) {
                    actionBar?.componentLike = display
                }
            }

            if (animationIndex >= frames.size) {
                animationFrames = null
                animationOnFinish?.invoke()
                animationOnFinish = null
                return
            }

            when (val frame = frames[animationIndex++]) {
                is MorphSkinManager.Skin.GeneratedSkin -> {
                    if (camouflageStart != null) return
                    player.mannequinController.setSkinTexture(
                        frame.value,
                        frame.signature
                    )
                }

                is MorphSkinManager.Skin.PlayerProfileSkin -> {
                    if (camouflageStart != null) return
                    val profile = frame.profile.id ?: return
                    val amongUsPlayer = PlayerManager.getPlayer(profile)
                    if (amongUsPlayer == null) {
                        logger.warn("Got $profile skin but there is no among us player with that profile")
                        return
                    }
                    player.mannequinController.copyAppearanceFrom(amongUsPlayer)
                }
            }
        }
    }

    fun isMorphed(player: AmongUsPlayer) = morphs.containsKey(player)

    fun getMorphedPlayer(player: AmongUsPlayer) = morphs[player]

    fun tick() {
        val camouflageStart = camouflageStart
        if (camouflageStart != null) {
            val camouflageDuration = game.settings[SettingsKey.ROLES.CAMOUFLAGE.DURATION]
            if (Clock.System.now() - camouflageStart > camouflageDuration) {
                this.camouflageStart = null
                this.camouflageTarget = null
                for (player in game.players) {
                    player.mannequinController.restoreAppearanceFromOriginalOrMorph()
                }
            }
        }
        if (morphs.isEmpty()) return
        if (morphsToRemove.isNotEmpty()) {
            morphs.keys.removeAll(morphsToRemove)
            morphsToRemove.clear()
        }
        for (morphedPlayer in morphs.values) {
            morphedPlayer.tick()
        }
    }

    fun morph(player: AmongUsPlayer, target: AmongUsPlayer, abilityTimer: AbilityTimer? = null) {
        if (isMorphed(player)) return

        game.actionLog.add(MorphActionElements.StartMorph(player.uuid, target.uuid))

        if (!MorphSkinManager.isValid()) {
            morphs[player] = MorphedPlayer(player, target, abilityTimer)
            player.mannequinController.copyAppearanceFrom(target)
            return
        }

        val variants = 10
        val morphed = MorphedPlayer(player, target, abilityTimer)
        game.eventManager.call(MorphStartEvent(morphed))
        morphs[player] = morphed

        val cachedFrames = MorphSkinManager.getCachedFrames(player.profile, target.profile, variants)
        if (cachedFrames != null) {
            morphed.frames = cachedFrames
            morphed.playForwardAnimation()
            return
        }

        if (camouflageStart == null) player.mannequinController.copyAppearanceFrom(target)

        MorphSkinManager.pregenerateFromProfiles(player.profile, target.profile, variants)
            .thenAccept { frames ->
                morphed.frames = frames
                logger.debug("Morph cache generated for ${player.name}")
            }
    }

    fun showMorphInventory(amongUsPlayer: HumanAmongUsPlayer, callback: (Boolean) -> Unit) {
        val player = amongUsPlayer.player ?: return
        val morphInventory = MorphInventory(amongUsPlayer, callback)
        player.openInventory(morphInventory.inventory)
    }

    fun unmorph(player: AmongUsPlayer) {
        morphs[player]?.unmorph()
    }

    fun unmorphAll() {
        morphs.values.forEach { it.unmorph(animation = false) }
        morphs.clear()
        morphsToRemove.clear()
    }

    class MorphInventory(val player: AmongUsPlayer, private val callback: (Boolean) -> Unit) : InventoryHolder {
        private val inv =
            Bukkit.createInventory(this, INVENTORY_SIZE, Component.translatable("role.morphling.inventory.title"))

        override fun getInventory(): Inventory {
            setupInventory()
            return inv
        }

        @Suppress("UnstableApiUsage")
        private fun setupInventory() {
            val borderSlots = GuiAssignedTask.getBorderItemSlots(INVENTORY_SIZE)
            val border = ItemStack(Material.BLACK_STAINED_GLASS_PANE)
            border.mark(player.game)
            borderSlots.forEach { inv.setItem(it, border) }

            val middleSlots = GuiAssignedTask.getMiddleItemSlots(INVENTORY_SIZE)
            var index = 0
            for (player in player.game.players) {
                if (player === this.player) continue
                val playerHead = ItemType.PLAYER_HEAD.createItemStack { skullMeta ->
                    skullMeta.playerProfile = player.profile
                }
                playerHead.mark(player.game)
                playerHead.setData(
                    DataComponentTypes.CUSTOM_NAME, // CUSTOM_NAME is used instead of ITEM_NAME since ITEM_NAME is ineffective on a PLAYER_HEAD that has a texture.
                    textComponent(this.player.locale) {
                        translatable("role.morphling.inventory.player_head") {
                            args {
                                string("player", player.name)
                            }
                        }
                        builder.decoration(TextDecoration.ITALIC, false)
                    }
                )
                playerHead.editPersistentDataContainer {
                    it.set(SELECTED_PLAYER, CustomPersistentDataTypes.UUID, player.uuid.toKotlinUuid())
                }
                inv.setItem(middleSlots[index++], playerHead)
            }
        }

        fun onClick(event: InventoryClickEvent) {
            if (player.game.morphManager.onClick(this, event)) {
                callback(true)
            }
        }

        fun onClose(event: InventoryCloseEvent) {
            callback(false)
        }
    }

    fun remainingCamouflageTime(): Duration? {
        val camouflageStart = camouflageStart ?: return null
        val camouflageDuration = game.settings[SettingsKey.ROLES.CAMOUFLAGE.DURATION]
        return (camouflageDuration - (Clock.System.now() - camouflageStart)).takeIf { it > Duration.ZERO } ?: Duration.ZERO
    }

    fun isCamouflageMode() = camouflageStart != null

    fun camouflageMode() {
        if (camouflageStart != null) return
        camouflageStart = Clock.System.now()
        val selectedPlayer = game.players.random()
        camouflageTarget = selectedPlayer
        for (player in game.players) {
            player.humanOrNull?.statistics?.camouflaged?.increment()
            player.mannequinController.copyAppearanceFrom(selectedPlayer)
        }
    }

    fun camouflageTarget(): AmongUsPlayer? = camouflageTarget

    private fun onClick(inventory: MorphInventory, event: InventoryClickEvent): Boolean {
        val player = inventory.player
        val item = event.currentItem ?: return false
        val selectedPlayer =
            item.persistentDataContainer.get(SELECTED_PLAYER, CustomPersistentDataTypes.UUID) ?: return false
        val target = PlayerManager.getPlayer(selectedPlayer.toJavaUuid()) ?: return false
        player.humanOrNull?.player?.closeInventory()
        morph(player, target)
        return true
    }

    fun removePlayer(player: AmongUsPlayer) {
        unmorph(player)
    }

    companion object {
        private val logger = LoggerFactory.getLogger("AmongUs-MorphManager")
        private const val INVENTORY_SIZE = 54
        val SELECTED_PLAYER = NamespacedKey(AmongUs, "inv/morph/selected_player")
    }
}