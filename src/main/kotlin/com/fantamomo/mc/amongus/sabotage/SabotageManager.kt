package com.fantamomo.mc.amongus.sabotage

import com.fantamomo.mc.adventure.text.textComponent
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.events.sabotage.SabotageEndEvent
import com.fantamomo.mc.amongus.events.sabotage.SabotageStartEvent
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.player.AmongUsPlayer
import com.fantamomo.mc.amongus.player.HumanAmongUsPlayer
import com.fantamomo.mc.amongus.player.humanOrNull
import com.fantamomo.mc.amongus.player.isBot
import com.fantamomo.mc.amongus.role.Team
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.util.Cooldown
import com.fantamomo.mc.amongus.util.GameProvider
import com.fantamomo.mc.amongus.util.TickContext
import com.fantamomo.mc.amongus.util.internal.NMS
import com.fantamomo.mc.amongus.util.log.elements.SabotageActionElements
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.TitlePart
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDistancePacket
import net.minecraft.world.level.border.WorldBorder
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import kotlin.time.Duration.Companion.seconds

class SabotageManager(override val game: Game) : GameProvider {

    private val cooldownBetweenSabotages =
        game.settings[SettingsKey.UTILS.SABOTAGE_CRISIS_COOLDOWN].seconds

    private val cooldowns = mutableMapOf<Sabotage<*, *>, Cooldown>()
    var currentSabotageStart: Long? = null
        private set
    private var currentSabotage: Sabotage<*, *>? = null

    val bossBar = BossBar.bossBar(
        Component.empty(),
        0f,
        BossBar.Color.RED,
        BossBar.Overlay.PROGRESS
    )

    val supportedSabotages: Map<SabotageType<*, *>, Sabotage<*, *>> =
        SabotageType.types.mapNotNull { it.create(game) }.associateBy { it.sabotageType }

    @NMS
    private val fakeWordBorder = WorldBorder().apply {
        warningTime = 2
        warningBlocks = 300000000
    }

    fun currentSabotage(): Sabotage<*, *>? = currentSabotage
    fun currentSabotageType(): SabotageType<*, *>? = currentSabotage?.sabotageType
    fun isCurrentlySabotage() = currentSabotage != null
    fun isCrisis() = currentSabotageType()?.isCrisis == true

    /* ------------------- COOLDOWN ------------------- */

    fun cooldown(type: Sabotage<*, *>) =
        cooldowns.getOrPut(type) { Cooldown(10.seconds, true) }

    fun canSabotage(type: Sabotage<*, *>): Boolean =
        type in supportedSabotages.values &&
                currentSabotage == null &&
                cooldown(type).isFinished()

    /* ------------------- FLOW ------------------- */

    fun sabotage(sabotage: Sabotage<*, *>, player: AmongUsPlayer?, ignoreCooldown: Boolean = false): Boolean {
        if (!ignoreCooldown && !canSabotage(sabotage)) return false

        game.actionLog.add(SabotageActionElements.Start(player?.uuid, sabotage.sabotageType.id))

        currentSabotageStart = System.currentTimeMillis()
        currentSabotage = sabotage

        // we call it AFTER setting currentSabotageStart
        game.eventManager.call(SabotageStartEvent(sabotage, player, currentSabotageStart!!))

        game.sendTitle(TitlePart.TITLE, textComponent {
            translatable("sabotage.start.${sabotage.sabotageType.id}")
        })

        sabotage.start()


        if (!ignoreCooldown) {
            cooldown(sabotage).apply {
                set(cooldownBetweenSabotages)
                reset(start = true)
            }
        }

        updateBossbarViewerAndWaypoints()
        return true
    }

    fun tick(tickContext: TickContext) {
        val sabotage = currentSabotage ?: return
        sabotage.tick()
        updateBossbar()
        if (sabotage.sabotageType.isCrisis) {
            tickContext.every(15) {
                sendWorldBorder(tickContext.isBy(30))
            }
        }
    }

    @NMS
    private fun sendWorldBorder(real: Boolean) {
        val packet = if (real) ClientboundSetBorderWarningDistancePacket((game.world as CraftWorld).handle.worldBorder)
        else ClientboundSetBorderWarningDistancePacket(fakeWordBorder)
        for (amongUsPlayer in game.players) {
            if (amongUsPlayer.isBot) continue
            val craftPlayer = amongUsPlayer.player as? CraftPlayer ?: continue
            craftPlayer.handle.connection.send(packet)
        }
    }

    fun endSabotage(updateActionLog: Boolean = true) {
        val sabotage = currentSabotage ?: return

        game.sendTitle(TitlePart.TITLE, textComponent {
            translatable("sabotage.end.${sabotage.sabotageType.id}")
        })

        if (updateActionLog) game.actionLog.add(
            SabotageActionElements.End(
                sabotage.sabotageType.id,
                sabotage.sabotageType.stopOnBodyReport
            )
        )

        game.eventManager.call(SabotageEndEvent(sabotage, currentSabotageStart!!))

        currentSabotageStart = null
        currentSabotage = null

        sabotage.stop(SabotageStopCause.UNKNOWN)

        updateBossbarViewerAndWaypoints()

        sendWorldBorder(true)

        AmongUs.server.scheduler.runTask(AmongUs) { ->
            sendWorldBorder(true)
        }
    }

    fun criticallySabotageNotFixed() {
        val sabotage = currentSabotage ?: return
        endSabotage(false)
        game.actionLog.add(SabotageActionElements.End(sabotage.sabotageType.id, sabotage.sabotageType.stopOnBodyReport))
        for (player in game.players) {
            if (player.isBot) continue
            if (player.role.definition.team == Team.IMPOSTERS) {
                player.statistics.winBySabotage.increment()
            } else {
                player.statistics.loseBySabotage.increment()
            }
        }
        game.letWin(Team.IMPOSTERS)
    }

    fun updateBossbar() {
        val sabotage = currentSabotage ?: return
        val progress = sabotage.progress()
        if (progress != -1.0f) bossBar.progress(progress)
        val name = sabotage.bossbarName()
        if (name != null) bossBar.name(name)
    }

    /* ------------------- BOSSBAR ------------------- */

    private fun updateBossbarViewerAndWaypoints() {
        val sabotage = currentSabotage
        if (sabotage == null) {
            for (it in bossBar.viewers().toList()) {
                bossBar.removeViewer(it as? Player ?: continue)
            }
            for (player in game.players) {
                if (player.isBot) continue
                for (sabotage in supportedSabotages.values) {
                    for (waypoint in sabotage.waypoints) {
                        game.waypointManager.removeWaypoint(player, waypoint)
                    }
                }
            }
            return
        }

        bossBar.name(
            sabotage.bossbarName() ?: Component.translatable("sabotage.bossbar.${sabotage.sabotageType.id}")
        )
        game.players.mapNotNull { it.humanOrNull?.player }.forEach(bossBar::addViewer)

        for (player in game.players) {
            if (player.isBot) continue
            for (waypoint in sabotage.waypoints) {
                game.waypointManager.assignWaypoint(player, waypoint)
            }
        }
    }

    fun removePlayer(player: AmongUsPlayer) {
        when (val sabotage = currentSabotage) {
            is CommunicationsSabotage -> {
                sabotage.removePlayer(player)
            }

            else -> {}
        }
    }

    internal fun onDisconnect(player: AmongUsPlayer) {
        currentSabotage?.pauseFor(player)
    }

    internal fun onPlayerRejoin(player: HumanAmongUsPlayer) {
        if (!isCurrentlySabotage()) return
        if (!isSabotagePaused()) currentSabotage?.resumeFor(player)
        player.player?.let { bossBar.addViewer(it) }
    }

    fun isSabotagePaused() = isCurrentlySabotage() && game.meetingManager.isCurrentlyAMeeting()

    fun isSabotage(type: SabotageType<*, *>): Boolean = currentSabotageType() == type
}