package com.fantamomo.mc.amongus.manager

import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.ability.AbilityManager
import com.fantamomo.mc.amongus.ability.abilities.VentAbility
import com.fantamomo.mc.amongus.events.vents.VentEnterEvent
import com.fantamomo.mc.amongus.events.vents.VentExitEvent
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.manager.waypoint.FixedWaypointPosProvider
import com.fantamomo.mc.amongus.manager.waypoint.WaypointManager
import com.fantamomo.mc.amongus.player.*
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.util.HasGame
import com.fantamomo.mc.amongus.util.TickContext
import com.fantamomo.mc.amongus.util.getClosestLocationOnLine
import com.fantamomo.mc.amongus.util.internal.EntityIdManager
import com.fantamomo.mc.amongus.util.internal.NMS
import com.fantamomo.mc.amongus.util.log.ActionLogLocationObject.Companion.toActionLogLocationObject
import com.fantamomo.mc.amongus.util.log.elements.VentActionElement
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.util.Transformation
import java.util.*
import kotlin.math.roundToInt
import kotlin.uuid.Uuid


class VentManager(override val game: Game) : HasGame {
    val vents: MutableList<Vent> =
        game.area.vents.flatMapTo(mutableListOf()) { group -> group.vents.map { Vent(group.id, it, false) } }
    val ventsById: MutableMap<Uuid, Vent> = vents.associateByTo(mutableMapOf()) { it.uuid }
    val groups = vents.groupBy { it.groupId }.mapTo(mutableSetOf()) { VentGroup(it.key, it.value.toMutableList()) }
    private val ventedPlayers = mutableMapOf<AmongUsPlayer, VentedPlayer>()

    inner class VentedPlayer(
        val player: AmongUsPlayer,
        vent: Vent
    ) {
        private var invalid: Boolean = false
        val displays: Map<Vent, BlockDisplay> = vent.group.vents.associateWith(::createDisplay)
        var vent: Vent = vent
            set(value) {
                checkIsValid()
                if (field == value) return
                val entity = player.internalEntity
                val player = entity as? Player

                val hiddenDisplay = getDisplay(field)
                player?.showEntity(AmongUs, hiddenDisplay)
                if (game.settings[SettingsKey.VENT.VENT_VISIBLY_AS_WAYPOINT]) {
                    if (this.player.isHuman) {
                        game.waypointManager.assignWaypoint(this.player, field.waypoint)
                    }
                }

                val visibleDisplay = getDisplay(value)
                player?.hideEntity(AmongUs, visibleDisplay)
                if (this.player.isHuman) {
                    game.waypointManager.removeWaypoint(this.player, value.waypoint)
                }

                if (entity != null) {
                    val location = value.normalizedLocation.withRotation(entity)
                    this.player.teleport(location)
                    orientationChange(this.player, location)
                }

                val switch = VentActionElement.Switch(
                    this.player.uuid,
                    field.groupId,
                    field.normalizedLocation.toActionLogLocationObject(),
                    value.normalizedLocation.toActionLogLocationObject()
                )
                game.actionLog.add(switch)

                field = value
                _otherVents = null
                _otherVentByLocation = null
            }
        private var _otherVents: List<Vent>? = null
        val otherVents: List<Vent>
            get() {
                checkIsValid()
                return _otherVents ?: vent.otherVents.also { _otherVents = it }
            }
        private var _otherVentByLocation: Map<Location, Uuid>? = null
        internal val otherVentByLocation: Map<Location, Uuid>
            get() {
                checkIsValid()
                return _otherVentByLocation ?: otherVents.associateWith { it.uuid }
                    .mapKeys { it.key.normalizedLocation }.also { _otherVentByLocation = it }
            }

        val actionBar = if (player.isHuman) game.actionBarManager.part(
            player,
            "vent",
            ActionBarManager.ActionBarPartType.CENTER,
            200,
            Component.translatable("actionbar.vent.next")
        ).apply {
            visible = false
        } else null

        init {
            val location = vent.normalizedLocation.withRotation(player.mannequin)
            player.teleport(location)
            orientationChange(this.player, location)
            val ventsAsWaypoints = game.settings[SettingsKey.VENT.VENT_VISIBLY_AS_WAYPOINT]
            for ((key, value) in displays) {
                if (vent == key) continue
                player.humanOrNull?.player?.showEntity(AmongUs, value)
                if (ventsAsWaypoints) {
                    if (this.player.isHuman) {
                        game.waypointManager.assignWaypoint(this.player, key.waypoint)
                    }
                }
            }

            game.actionLog.add(
                VentActionElement.Enter(
                    this.player.uuid,
                    vent.groupId,
                    vent.normalizedLocation.toActionLogLocationObject()
                )
            )

            game.eventManager.call(VentEnterEvent(this.player, this.vent))

            this.player.mannequinController.hideFromAll()
            actionBar?.remove()
        }

        private var lastActive: Vent? = null

        fun setActive(vent: Vent?) {
            if (vent == lastActive) return
            lastActive = vent
            for ([v, display] in displays) {
                if (v == this.vent) continue
                val current = display.glowColorOverride
                val new = if (v == vent) Color.YELLOW else Color.RED
                if (current != new) {
                    display.glowColorOverride = new
                }
            }
            actionBar?.visible = vent != null
        }

        private fun checkIsValid() {
            if (invalid) throw IllegalStateException("VentedPlayer is invalid")
        }

        fun getDisplay(vent: Vent) = displays[vent] ?: throw IllegalArgumentException("No display for $vent")

        private fun createDisplay(vent: Vent): BlockDisplay {
            val location = vent.location
            return location.world.spawn(location.clone(), BlockDisplay::class.java) { display ->
                display.block = Material.OAK_LEAVES.createBlockData()
                display.isGlowing = true
                display.glowColorOverride = Color.RED
                display.isVisibleByDefault = false
            }.also { EntityManager.addEntityToRemoveOnEnd(game, it) }
        }

        fun dispose() {
            checkIsValid()
            invalid = true

            _otherVents = null
            _otherVentByLocation = null

            game.actionLog.add(
                VentActionElement.Exit(
                    this.player.uuid,
                    vent.groupId,
                    vent.normalizedLocation.toActionLogLocationObject()
                )
            )

            displays.forEach { [_, display] ->
                display.remove()
            }
            vent.group.vents.forEach { vent ->
                if (player.isHuman) {
                    game.waypointManager.removeWaypoint(player, vent.waypoint)
                }
            }
            player.mannequinController.showToSeeingPlayers()
            game.eventManager.call(VentExitEvent(this.player, this.vent))
            AbilityManager.invalidatePlayer(this.player)
        }
    }

    inner class VentGroup internal constructor(val groupId: Int, val vents: MutableList<Vent>)

    @NMS
    inner class Vent internal constructor(val groupId: Int, val location: Location, val minerCreated: Boolean = false) {
        val uuid = Uuid.random()
        val group: VentGroup by lazy { ventGroup(groupId) }
        val otherVents: List<Vent>
            get() {
                val vents = group.vents
                return vents.toMutableList().apply { remove(this@Vent) }
            }
        val normalizedLocation = location.clone().add(0.5, 0.0, 0.5)
        val ironTrapDoor = if (minerCreated) location.world.spawn(
            location.clone().subtract(0.0, 0.1, 0.0),
            BlockDisplay::class.java
        ) { display ->
            display.block = Material.IRON_TRAPDOOR.createBlockData()
            display.isVisibleByDefault = true
            EntityManager.addEntityToRemoveOnEnd(game, display)
        } else null
        val displayEntity = location.world.spawn(
            if (minerCreated) location.clone().add(0.0, 0.1, 0.0) else location,
            BlockDisplay::class.java
        ) { display ->
            display.block = Material.STONE.createBlockData()
            display.isGlowing = true
            display.glowColorOverride = Color.RED
            display.isVisibleByDefault = false
            display.transformation = display.transformation.run {
                Transformation(
                    translation,
                    leftRotation,
                    scale.sub(0.0f, 1.0f, 0.0f),
                    rightRotation
                )
            }
        }.also { EntityManager.addEntityToRemoveOnEnd(game, it) }
        val displayEntityVisible: MutableSet<UUID> = mutableSetOf()
        val waypoint = WaypointManager.Waypoint(
            Component.translatable("actionbar.vent.next"), Color.BLUE,
            FixedWaypointPosProvider(location)
        )
    }

    private fun ventGroup(id: Int) = groups.first { it.groupId == id }

    fun isVented(player: AmongUsPlayer): Boolean = player in ventedPlayers

    fun getCurrentVent(player: AmongUsPlayer): Vent? = ventedPlayers[player]?.vent

    fun ventIn(amongUsPlayer: AmongUsPlayer) {
        if (isVented(amongUsPlayer)) return
        val vent = nearestVent(amongUsPlayer) ?: throw IllegalStateException("No nearest vent")
        ventIn(amongUsPlayer, vent)
    }

    fun ventIn(amongUsPlayer: AmongUsPlayer, vent: Vent) {
        if (isVented(amongUsPlayer)) return
        ventedPlayers[amongUsPlayer] = VentedPlayer(amongUsPlayer, vent)
        AbilityManager.invalidatePlayer(amongUsPlayer)
    }

    fun ventOut(amongUsPlayer: AmongUsPlayer) {
        if (!isVented(amongUsPlayer)) return
        val ventedPlayer = ventedPlayers.remove(amongUsPlayer) ?: return
        ventedPlayer.dispose()
    }

    /**
     * Finds the nearest vent to a given location within a specified maximum distance.
     *
     * @param location The location from which the nearest vent is determined.
     * @param maxDistance The maximum allowable squared distance to consider; defaults to Double.MAX_VALUE.
     * @return The nearest vent within the specified maximum distance, or null if no vent is found.
     */
    fun nearestVent(location: Location, maxDistance: Double = Double.MAX_VALUE): Vent? {
        var nearestVent: Vent? = null
        var nearestDistance = maxDistance
        for (vent in vents) {
            val distance = location.distanceSquared(vent.normalizedLocation)
            if (distance > nearestDistance) continue
            nearestVent = vent
            nearestDistance = distance
        }
        return nearestVent
    }

    fun nearestVent(player: AmongUsPlayer, maxDistance: Double = Double.MAX_VALUE): Vent? =
        nearestVent(player.location, maxDistance)

    fun isNearVent(amongUsPlayer: AmongUsPlayer): Boolean {
        val location = amongUsPlayer.location
        val maxDistance = game.settings[SettingsKey.VENT.VENT_DISTANCE].distance
        return vents.any { it.normalizedLocation.distanceSquared(location) < maxDistance * maxDistance }
    }

    fun doVent(player: AmongUsPlayer) {
        if (isVented(player)) {
            ventOut(player)
        } else {
            ventIn(player)
        }
    }

    fun changeVent(amongUsPlayer: AmongUsPlayer, to: Vent) {
        val ventedPlayer = ventedPlayers[amongUsPlayer] ?: return
        val currentVent = ventedPlayer.vent
        if (currentVent.group != to.group) {
            changeVentAndGroup(amongUsPlayer, to)
            return
        }
        ventedPlayer.vent = to
    }

    private fun Location.withRotation(player: LivingEntity) = clone().setRotation(player.yaw, player.pitch)

    private fun changeVentAndGroup(player: AmongUsPlayer, to: Vent) {
        ventOut(player)
        ventIn(player, to)
    }

    fun nextVent(player: AmongUsPlayer) {
        val location: Location = player.location
        val ventedPlayer = ventedPlayers[player] ?: return
        val otherVents = ventedPlayer.otherVentByLocation
        val targetUuid = getClosestLocationOnLine(location, otherVents, 2.0, 0.1) ?: return
        val targetVent = ventsById[targetUuid] ?: return
        changeVent(player, targetVent)
    }

    fun orientationChange(player: AmongUsPlayer, to: Location) {
        val ventedPlayer = ventedPlayers[player] ?: return
        val otherVents = ventedPlayer.otherVentByLocation
        val targetUuid = getClosestLocationOnLine(to, otherVents, 2.0, 0.1)
        if (targetUuid == null) {
            ventedPlayer.setActive(null)
            return
        }
        val targetVent = ventsById[targetUuid] ?: return
        ventedPlayer.setActive(targetVent)
    }

    fun tick(tickContext: TickContext) {
        // if (game.phase != GamePhase.RUNNING) return // todo: uncommit it
        if (!tickContext.isBy(2)) return
        for (amongUsPlayer in game.players) {
            val player = amongUsPlayer.humanOrNull?.player
            if (amongUsPlayer.hasAbility(VentAbility)) {
                val nearestVent = if (isVented(amongUsPlayer)) null else nearestVent(amongUsPlayer, 10.0 * 10.0)
                for (otherVent in vents) {
                    if (otherVent == nearestVent) continue
                    if (!otherVent.displayEntityVisible.remove(amongUsPlayer.uuid)) continue
                    player?.hideEntity(AmongUs, otherVent.displayEntity)
                    break
                }
                if (nearestVent == null) continue
                if (!nearestVent.displayEntityVisible.add(amongUsPlayer.uuid)) continue
                val entity = nearestVent.displayEntity
                player?.showEntity(AmongUs, entity)
            }
        }
        for (creatingVentPlayer in creatingVentPlayers) {
            creatingVentPlayer.value.tick(tickContext)
        }
    }

    internal fun removePlayer0(player: AmongUsPlayer) {
        ventedPlayers.remove(player)?.dispose()
    }

    private val creatingVentPlayers: MutableMap<AmongUsPlayer, VentCreation> = mutableMapOf()

    inner class VentCreation(val player: AmongUsPlayer, private val onStop: (Boolean) -> Unit) {
        private val targets = get3x3BlocksUnderPlayer(player.location)
            .associateWith { EntityIdManager.getFreeId() }
        private val actionBar = if (player.isHuman) game.actionBarManager.part(
            player,
            "create_vent",
            ActionBarManager.ActionBarPartType.CENTER,
            200,
            {
                val filledBars = ((state * 100).roundToInt() / 5).coerceIn(0, BAR_LENGTH)

                val bar = BAR_FILLED.repeat(filledBars) +
                        BAR_EMPTY.repeat(BAR_LENGTH - filledBars)

                Component.text(bar, NamedTextColor.RED)
            }
        ) else null

        private var state = 0.0f
        private var called = false

        init {
            game.actionLog.add(
                VentActionElement.StartCreating(
                    player.uuid,
                    player.uuid.mostSignificantBits.toInt(),
                    player.location.toActionLogLocationObject())
            )
        }

        fun stop() {
            creatingVentPlayers.remove(player)
            if (!called) {
                game.actionLog.add(
                    VentActionElement.FailedCreating(
                        player.uuid,
                        player.uuid.mostSignificantBits.toInt(),
                        player.location.toActionLogLocationObject())
                )
                called = true
                onStop(false)
            }
            targets.values.forEach { i -> EntityIdManager.freeId(i) }
            actionBar?.remove()
            for (player in game.players) {
                val p = player.humanOrNull?.player ?: continue
                for ([loc, id] in targets) {
                    p.sendBlockDamage(loc, 0.0f, id)
                }
            }
        }

        fun tick(tickContext: TickContext) {
            tickContext.every(4) {
                state = (state + 0.05f).coerceIn(0.0f, 1.0f)
            }
            if (state >= 1.0f) {
                place()
                return
            }
            for (player in game.players) {
                val p = player.humanOrNull?.player ?: continue
                for ([loc, id] in targets) {
                    p.sendBlockDamage(loc, state, id)
                }
            }
        }

        private fun place() {
            called = true
            game.actionLog.add(
                VentActionElement.FinishCreating(
                    player.uuid,
                    player.uuid.mostSignificantBits.toInt(),
                    player.location.toActionLogLocationObject())
            )
            onStop(true)
            stop()
            val groupId = player.uuid.mostSignificantBits.toInt()

            val ventGroup =
                groups.find { it.groupId == groupId } ?: VentGroup(groupId, mutableListOf()).also { groups.add(it) }

            val loc = player.location.toBlockLocation()

            loc.yaw = 0.0f
            loc.pitch = 0.0f

            val vent = Vent(ventGroup.groupId, loc, true)

            ventGroup.vents.add(vent)
            vents.add(vent)
            ventsById[vent.uuid] = vent
        }
    }

    fun startCreatingVent(player: AmongUsPlayer, onStop: (Boolean) -> Unit) {
        if (creatingVentPlayers.contains(player)) return
        creatingVentPlayers[player] = VentCreation(player, onStop)
    }

    fun stopCreatingVent(player: AmongUsPlayer) {
        creatingVentPlayers.remove(player)?.stop()
    }

    companion object {
        private fun get3x3BlocksUnderPlayer(loc: Location) = buildList(9) {
            for (x in -1..1) {
                for (z in -1..1) {
                    add(loc.clone().add(x.toDouble(), -1.0, z.toDouble()))
                }
            }
        }

        private const val BAR_LENGTH = 20

        private const val BAR_FILLED = "▌"
        private const val BAR_EMPTY = "▁"
    }
}