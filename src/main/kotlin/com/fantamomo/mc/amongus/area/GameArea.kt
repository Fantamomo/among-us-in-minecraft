package com.fantamomo.mc.amongus.area

import com.fantamomo.mc.amongus.util.SerializableLocation
import org.bukkit.Location
import org.bukkit.World
import java.util.*
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KProperty1

data class GameArea(
    val name: String,
    val uuid: UUID,
    val worldId: UUID,
    var worldFolder: String
) {
    var minCorner: Location? = null
    var maxCorner: Location? = null

    var lobbySpawn: Location? = null
    var gameSpawn: Location? = null
    var wardrobe: Location? = null

    var meetingRoomMin: Location? = null
    var meetingRoomMax: Location? = null
    var meetingBlock: Location? = null
        set(value) {
            field = value?.toBlockLocation()
        }
    var ejectedFallPoint: Location? = null
    var ejectedViewPoint: Location? = null

    var cameraJoinPointMin: Location? = null
        set(value) {
            field = value?.toBlockLocation()
        }
    var cameraJoinPointMax: Location? = null
        set(value) {
            field = value?.toBlockLocation()
        }
    var lightPosMin: Location? = null
    var lightPosMax: Location? = null
    var seismicStabilizers1: Location? = null
        set(value) {
            field = value?.toBlockLocation()
        }
    var seismicStabilizers2: Location? = null
        set(value) {
            field = value?.toBlockLocation()
        }
    var seismicStabilizers1Particle: Location? = null
        set(value) {
            field = value?.toCenterLocation()
        }
    var seismicStabilizers2Particle: Location? = null
        set(value) {
            field = value?.toCenterLocation()
        }
    var communications: Location? = null
        set(value) {
            field = value?.toBlockLocation()
        }
    var outgoingCommunicationBeam: Location? = null

    var cams: MutableMap<String, Location> = mutableMapOf()
        private set
    var vents: MutableList<VentGroup> = mutableListOf()
        private set
    var lightLevers: MutableList<Location> = mutableListOf()
        private set
    var tasks: MutableMap<String, MutableSet<Location>> = mutableMapOf()

    fun isValid(): Boolean {
        minCorner ?: return false
        maxCorner ?: return false
        lobbySpawn ?: return false
        gameSpawn ?: return false
        meetingBlock ?: return false
        ejectedFallPoint ?: return false
        ejectedViewPoint ?: return false
        return !(cameraJoinPointMin == null && cameraJoinPointMax == null)
    }

    fun getMissedLocations(): List<String> {
        if (isValid()) return listOf()
        val missed = mutableListOf<String>()
        if (minCorner == null) missed.add("min_corner")
        if (maxCorner == null) missed.add("max_corner")
        if (lobbySpawn == null) missed.add("lobby_spawn")
        if (gameSpawn == null) missed.add("game_spawn")
        if (meetingBlock == null) missed.add("meeting_block")
        if (ejectedFallPoint == null) missed.add("ejected_fall_point")
        if (ejectedViewPoint == null) missed.add("ejected_view_point")
        if (cameraJoinPointMin == null || cameraJoinPointMax == null) {
            if (cameraJoinPointMin == null) missed.add("camera_join_point_min")
            else missed.add("camera_join_point_max")
        }
        return missed
    }

    fun withWorld(world: World): GameArea {
        val clone = this.copy()
        clone.minCorner = minCorner?.withWorld(world)
        clone.maxCorner = maxCorner?.withWorld(world)
        clone.lobbySpawn = lobbySpawn?.withWorld(world)
        clone.gameSpawn = gameSpawn?.withWorld(world)
        clone.wardrobe = wardrobe?.withWorld(world)
        clone.meetingRoomMin = meetingRoomMin?.withWorld(world)
        clone.meetingRoomMax = meetingRoomMax?.withWorld(world)
        clone.meetingBlock = meetingBlock?.withWorld(world)
        clone.ejectedFallPoint = ejectedFallPoint?.withWorld(world)
        clone.ejectedViewPoint = ejectedViewPoint?.withWorld(world)
        clone.cameraJoinPointMin = cameraJoinPointMin?.withWorld(world)
        clone.cameraJoinPointMax = cameraJoinPointMax?.withWorld(world)
        clone.lightPosMin = lightPosMin?.withWorld(world)
        clone.lightPosMax = lightPosMax?.withWorld(world)
        clone.seismicStabilizers1 = seismicStabilizers1?.withWorld(world)
        clone.seismicStabilizers2 = seismicStabilizers2?.withWorld(world)
        clone.seismicStabilizers1Particle = seismicStabilizers1Particle?.withWorld(world)
        clone.seismicStabilizers2Particle = seismicStabilizers2Particle?.withWorld(world)
        clone.communications = communications?.withWorld(world)
        clone.outgoingCommunicationBeam = outgoingCommunicationBeam?.withWorld(world)

        cams.forEach { clone.cams[it.key] = it.value.withWorld(world) }
        vents.forEach { clone.vents.add(it.withWorld(world)) }
        lightLevers.forEach { clone.lightLevers.add(it.withWorld(world)) }
        tasks.forEach { entry -> clone.tasks[entry.key] = entry.value.mapTo(mutableSetOf()) { it.withWorld(world) } }
        return clone
    }

    private fun Location.withWorld(world: World) = this.clone().apply { this.world = world }

    companion object {

        data class GameAreaProperties(
            val area: KMutableProperty1<GameArea, Location?>,
            val dto: KProperty1<GameAreaDTO, SerializableLocation?>
        ) {
            operator fun set(area: GameArea, location: Location) = this.area.set(area, location)
            operator fun get(area: GameArea) = this.area.get(area)
            operator fun get(dto: GameAreaDTO) = this.dto.get(dto)
        }

        private infix fun Pair<String, KMutableProperty1<GameArea, Location?>>.and(
            property: KProperty1<GameAreaDTO, SerializableLocation?>
        ) = first to GameAreaProperties(second, property)

        val properties: Map<String, GameAreaProperties> = mapOf(
            "minCorner" to GameArea::minCorner and GameAreaDTO::minCorner,
            "maxCorner" to GameArea::maxCorner and GameAreaDTO::maxCorner,
            "lobbySpawn" to GameArea::lobbySpawn and GameAreaDTO::lobbySpawn,
            "gameSpawn" to GameArea::gameSpawn and GameAreaDTO::gameSpawn,
            "wardrobe" to GameArea::wardrobe and GameAreaDTO::wardrobe,
            "meetingRoomMin" to GameArea::meetingRoomMin and GameAreaDTO::meetingRoomMin,
            "meetingRoomMax" to GameArea::meetingRoomMax and GameAreaDTO::meetingRoomMax,
            "meetingBlock" to GameArea::meetingBlock and GameAreaDTO::meetingBlock,
            "ejectedFallPoint" to GameArea::ejectedFallPoint and GameAreaDTO::ejectedFallPoint,
            "ejectedViewPoint" to GameArea::ejectedViewPoint and GameAreaDTO::ejectedViewPoint,
            "cameraJoinPointMin" to GameArea::cameraJoinPointMin and GameAreaDTO::cameraJoinPointMin,
            "cameraJoinPointMax" to GameArea::cameraJoinPointMax and GameAreaDTO::cameraJoinPointMax,
            "seismicStabilizers1" to GameArea::seismicStabilizers1 and GameAreaDTO::seismicStabilizers1,
            "seismicStabilizers2" to GameArea::seismicStabilizers2 and GameAreaDTO::seismicStabilizers2,
            "seismicStabilizers1Particle" to GameArea::seismicStabilizers1Particle and GameAreaDTO::seismicStabilizers1Particle,
            "seismicStabilizers2Particle" to GameArea::seismicStabilizers2Particle and GameAreaDTO::seismicStabilizers2Particle,
            "lightPosMin" to GameArea::lightPosMin and GameAreaDTO::lightPosMin,
            "lightPosMax" to GameArea::lightPosMax and GameAreaDTO::lightPosMax,
            "communications" to GameArea::communications and GameAreaDTO::communications,
            "outgoingCommunicationBeam" to GameArea::outgoingCommunicationBeam and GameAreaDTO::outgoingCommunicationBeam,
        )
    }
}