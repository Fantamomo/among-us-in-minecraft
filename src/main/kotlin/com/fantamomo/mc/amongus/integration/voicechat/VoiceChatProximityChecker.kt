package com.fantamomo.mc.amongus.integration.voicechat

import com.fantamomo.mc.amongus.data.AmongUsConfig
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.integration.voicechat.VoiceChatProximityChecker.ACTIVE_REFRESH_TICKS
import com.fantamomo.mc.amongus.integration.voicechat.VoiceChatProximityChecker.IDLE_REFRESH_TICKS
import com.fantamomo.mc.amongus.player.AmongUsPlayer
import com.fantamomo.mc.amongus.player.humanOrNull
import com.fantamomo.mc.amongus.player.isAlive
import com.fantamomo.mc.amongus.player.isBot
import com.fantamomo.mc.amongus.util.TickContext
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Openable
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

/**
 * Acoustic proximity model for the in-game voice chat.
 *
 * ## Model
 *
 * Loudness follows the inverse distance law (−6 dB per doubling of distance). Every obstacle on the way adds
 * a *transmission loss* in dB. Both are combined into a single **effective distance**: the distance at which
 * the voice would sound equally loud in open air:
 *
 * ```
 * effective = distance · 10^(loss / 20)
 * ```
 *
 * A voice is audible if `effective <= voice-chat.in-game-distance`, so the configured distance is a hard upper
 * bound that obstacles can only shrink, never extend. The effective distance is sent to the client as the
 * distance of a locational sound, so Simple Voice Chat's own falloff makes muffled voices quieter, and the
 * voice comes from the direction the sound actually arrives from.
 *
 * Sound reaches a listener on two kinds of paths; the louder one wins:
 * - **Direct**: several rays (mouth/chest to ear/chest) are traced through the blocks. Air and plants cost
 *   nothing, fences, bars, chains, ladders and leaves cost a little, solid blocks cost a lot (wood < stone <
 *   obsidian, wool absorbs best). Glass is acoustically dense: you can see through it but barely hear through it.
 *   Thicker walls add less per extra block (mass law). Partial blocks (slabs, stairs, panes, doors) are tested
 *   against their real collision shape.
 * - **Diffracted** (only if `in-game-ignore-walls` is true): sound flows around corners and through doorways.
 *   A bounded Dijkstra search through air and porous blocks finds the shortest path, then a diffraction
 *   loss that grows with the detour is applied. The voice then appears to come from the opening it came through.
 *
 * If `in-game-ignore-walls` is false, only direct paths are used and any non-porous block on the way blocks
 * the voice completely (line of sight, where fences and bars count as see-through and glass does not).
 * If `in-game-distance` is `0`, there is no distance limit and line of sight is always required.
 *
 * ## Threading
 *
 * Block and entity access happens only on the main thread in [tick], which publishes an immutable
 * [Snapshot] per speaker. The voice chat thread only reads those snapshots in [resolve], so packet handling
 * is O(1) and never touches the world. Speakers are refreshed every [ACTIVE_REFRESH_TICKS] ticks while
 * talking and every [IDLE_REFRESH_TICKS] ticks while silent, so the first syllable already has fresh data.
 *
 * This class must not reference Simple Voice Chat API types: it is loaded from [Game.tick].
 *
 * @author Claude Code with Opus 5.5 (prompted by Fantamomo)
 */
object VoiceChatProximityChecker {

    private val logger: Logger = LoggerFactory.getLogger(VoiceChatProximityChecker::class.java)

    // region tuning

    /** Ticks between propagation passes. */
    private const val PASS_INTERVAL_TICKS = 2L

    /** Refresh interval for players who are currently talking. */
    private const val ACTIVE_REFRESH_TICKS = 2L

    /** Refresh interval for silent players (keeps data warm for the first packet). */
    private const val IDLE_REFRESH_TICKS = 10L

    /** How long after the last packet a player counts as talking. */
    private const val SPEAKING_WINDOW_NANOS = 1_500_000_000L

    /** Snapshots older than this are not trusted (server lag, game paused). */
    private const val STALE_SNAPSHOT_NANOS = 2_000_000_000L

    /** Snapshots older than this are removed. */
    private const val EXPIRED_SNAPSHOT_NANOS = 10_000_000_000L

    /** Whispering reduces the hearing range to this fraction. */
    private const val WHISPER_RANGE_FACTOR = 0.5

    /** The voice is never placed closer to the hard limit than this fraction, so the client does not cut it off. */
    private const val MAX_VIRTUAL_DISTANCE_FACTOR = 0.98

    /** Body heights relative to the feet. */
    private const val MOUTH_HEIGHT = 1.5
    private const val EAR_HEIGHT = 1.6
    private const val CHEST_HEIGHT = 0.9

    /** Losses above this are treated as complete silence. */
    private const val MAX_LOSS_DB = 60.0

    /** Ray segments shorter than this inside a block are ignored (grazing a corner). */
    private const val GRAZE_LENGTH = 0.08

    /** Each additional block of a contiguous wall adds only this fraction of its loss (mass law). */
    private const val WALL_THICKNESS_FACTOR = 0.5

    /** Diffraction: base loss for leaving line of sight, and additional loss per doubling of the detour. */
    private const val DIFFRACTION_BASE_DB = 1.0
    private const val DIFFRACTION_DB_PER_DOUBLING = 5.0
    private const val DIFFRACTION_MAX_DB = 12.0

    /** A direct path with at least this much loss also tries the diffracted path. */
    private const val DIFFRACTION_TRIGGER_DB = 0.5

    /** The diffraction search area is capped for performance, regardless of the configured distance. */
    private const val MAX_FIELD_RADIUS = 32
    private const val MAX_FIELD_VERTICAL_RADIUS = 12

    /** How far along the path (from the listener) the apparent source of a diffracted voice is placed. */
    private const val APPARENT_SOURCE_LOOKAHEAD = 3.0

    // endregion

    // region public api

    sealed interface Audibility {
        /** Send without any spatialisation (e.g. dead players talking to each other). */
        data object Unrestricted : Audibility

        /**
         * Send as a locational sound at ([x], [y], [z]) with the given hearing [range].
         * The position already encodes how loud and from which direction the voice is perceived.
         */
        class Positional(val x: Double, val y: Double, val z: Double, val range: Double) : Audibility
    }

    /**
     * Must be called every tick from the main thread for every game. Does nothing unless proximity voice chat
     * is relevant for the current phase.
     */
    fun tick(game: Game, tickContext: TickContext) {
        if (!tickContext.isBy(PASS_INTERVAL_TICKS)) return
        if (!game.voiceChatEnabled) return
        if (!isProximityPhase(game.phase)) return
        try {
            runPass(game, tickContext.ticks)
        } catch (e: Exception) {
            logger.error("Error while computing voice chat propagation", e)
        }
    }

    /** Records that [sender] is currently talking. Thread-safe. */
    fun markSpeaking(sender: AmongUsPlayer) {
        lastSpoke[sender.uuid] = System.nanoTime()
    }

    /**
     * Resolves how [receiver] hears [sender] under the in-game restrictions, or `null` if they cannot hear them.
     * Thread-safe and allocation-light; intended to be called from the voice chat thread.
     *
     * @param unlimitedRange The hearing range used when `in-game-distance` is `0` (unlimited),
     * usually Simple Voice Chat's own voice distance.
     */
    fun resolve(
        sender: AmongUsPlayer,
        receiver: AmongUsPlayer,
        whispering: Boolean = false,
        unlimitedRange: Double = DEFAULT_UNLIMITED_RANGE,
    ): Audibility? {
        // Dead players hear each other regardless of distance and obstacles (voice-chat.dead-players-enabled).
        if (!sender.isAlive() && !receiver.isAlive()) return Audibility.Unrestricted
        if (!sender.isAlive()) return null

        val snapshot = snapshots[sender.uuid] ?: return null
        if (System.nanoTime() - snapshot.createdAt > STALE_SNAPSHOT_NANOS) return null
        val hearing = snapshot.hearings[receiver.uuid] ?: return null

        val configured = AmongUsConfig.VoiceChat.inGameDistance
        val unlimited = configured <= 0.0
        var range = if (unlimited) unlimitedRange.coerceAtLeast(1.0) else configured
        if (whispering) range *= WHISPER_RANGE_FACTOR

        // In unlimited mode only whispering is range-limited; normal voices are clamped into the audible range.
        if ((!unlimited || whispering) && hearing.effectiveDistance > range) return null

        val virtualDistance = min(hearing.effectiveDistance, range * MAX_VIRTUAL_DISTANCE_FACTOR)
        return Audibility.Positional(
            hearing.earX + hearing.dirX * virtualDistance,
            hearing.earY + hearing.dirY * virtualDistance,
            hearing.earZ + hearing.dirZ * virtualDistance,
            range
        )
    }

    /** Whether [receiver] can hear [sender] at all under the in-game restrictions. Thread-safe. */
    fun shouldSendAudio(sender: AmongUsPlayer, receiver: AmongUsPlayer): Boolean =
        resolve(sender, receiver) != null

    // endregion

    // region snapshots

    private const val DEFAULT_UNLIMITED_RANGE = 48.0

    private class Hearing(
        /** Distance in open air that would sound equally loud. */
        val effectiveDistance: Double,
        /** Where the listener's camera is (the client positions sounds relative to it). */
        val earX: Double, val earY: Double, val earZ: Double,
        /** Unit vector from the listener towards the apparent source. */
        val dirX: Double, val dirY: Double, val dirZ: Double,
    )

    private class Snapshot(val tick: Long, val createdAt: Long, val hearings: Map<UUID, Hearing>)

    private val snapshots = ConcurrentHashMap<UUID, Snapshot>()
    private val lastSpoke = ConcurrentHashMap<UUID, Long>()

    private fun isProximityPhase(phase: GamePhase): Boolean = when (phase) {
        GamePhase.RUNNING -> AmongUsConfig.VoiceChat.inGameEnabled
        GamePhase.CALLING_MEETING,
        GamePhase.DISCUSSION,
        GamePhase.VOTING,
        GamePhase.ENDING_MEETING -> !AmongUsConfig.VoiceChat.meetingEnabled
        else -> false
    }

    private class Pose(
        val uuid: UUID,
        /** Acoustic body position (feet). */
        val x: Double, val y: Double, val z: Double,
        /** Camera position used to place the sound on the client. */
        val camX: Double, val camY: Double, val camZ: Double,
    )

    private fun poseOf(player: AmongUsPlayer, world: World): Pose? {
        val body = runCatching { player.location }.getOrNull()
            ?: runCatching { player.realLocation }.getOrNull()
            ?: return null
        if (body.world != world) return null
        val camera: Location = player.humanOrNull?.player?.eyeLocation?.takeIf { it.world == world }
            ?: body.clone().add(0.0, EAR_HEIGHT, 0.0)
        return Pose(player.uuid, body.x, body.y, body.z, camera.x, camera.y, camera.z)
    }

    private fun runPass(game: Game, ticks: Long) {
        val now = System.nanoTime()
        pruneExpired(now)

        val world = game.world
        val configured = AmongUsConfig.VoiceChat.inGameDistance
        val range = if (configured > 0.0) configured else Double.POSITIVE_INFINITY
        // "0 means always line of sight and ignore walls is always disabled"
        val ignoreWalls = AmongUsConfig.VoiceChat.inGameIgnoreWalls && configured > 0.0
        val deadCanHear = AmongUsConfig.VoiceChat.deadPlayersCanHearAlive

        var listeners: List<Pose>? = null
        sampler.reset(world)

        for (sender in game.players) {
            if (sender.isBot || !sender.isAlive()) {
                snapshots.remove(sender.uuid)
                continue
            }
            val previous = snapshots[sender.uuid]
            val speaking = lastSpoke[sender.uuid]?.let { now - it < SPEAKING_WINDOW_NANOS } == true
            val interval = if (speaking) ACTIVE_REFRESH_TICKS else IDLE_REFRESH_TICKS
            if (previous != null && ticks - previous.tick < interval && ticks >= previous.tick) continue

            val source = poseOf(sender, world)
            if (source == null) {
                snapshots.remove(sender.uuid)
                continue
            }
            val receivers = listeners ?: game.players
                .filter { !it.isBot && (it.isAlive() || deadCanHear) }
                .mapNotNull { poseOf(it, world) }
                .also { listeners = it }

            val hearings = try {
                Propagation.compute(source, receivers, range, ignoreWalls)
            } catch (e: Exception) {
                logger.error("Error while computing voice propagation for ${sender.name}", e)
                emptyMap()
            }
            snapshots[sender.uuid] = Snapshot(ticks, now, hearings)
        }
    }

    private fun pruneExpired(now: Long) {
        snapshots.values.removeIf { now - it.createdAt > EXPIRED_SNAPSHOT_NANOS }
        lastSpoke.values.removeIf { now - it > EXPIRED_SNAPSHOT_NANOS }
    }

    // endregion

    // region propagation

    private object Propagation {

        private class Pending(val receiver: Pose, val distance: Double, val directEffective: Double)

        fun compute(source: Pose, receivers: List<Pose>, range: Double, ignoreWalls: Boolean): Map<UUID, Hearing> {
            val result = HashMap<UUID, Hearing>()
            var pending: MutableList<Pending>? = null

            val mouthX = source.x
            val mouthY = source.y + MOUTH_HEIGHT
            val mouthZ = source.z

            for (receiver in receivers) {
                if (receiver.uuid == source.uuid) continue
                val earY = receiver.y + EAR_HEIGHT
                val distance = dist(mouthX, mouthY, mouthZ, receiver.x, earY, receiver.z)
                if (distance > range) continue

                // The largest loss that can still be heard at this distance.
                val budgetDb = if (range.isFinite()) {
                    20.0 * log10(range / max(distance, 1.0))
                } else MAX_LOSS_DB

                val lossDb = directLoss(source, receiver, losOnly = !ignoreWalls, budgetDb = budgetDb)
                val directEffective = if (lossDb.isFinite()) effectiveDistance(distance, lossDb) else Double.POSITIVE_INFINITY

                if (ignoreWalls && lossDb > DIFFRACTION_TRIGGER_DB && range.isFinite()) {
                    (pending ?: ArrayList<Pending>().also { pending = it })
                        .add(Pending(receiver, distance, directEffective))
                    continue
                }
                if (directEffective <= range) {
                    result[receiver.uuid] = hearing(receiver, directEffective, mouthX, mouthY, mouthZ)
                }
            }

            pending?.let { diffract(source, it, range, result) }
            return result
        }

        /** `distance` scaled by the loss; with no loss it is exactly `distance`. */
        private fun effectiveDistance(distance: Double, lossDb: Double): Double {
            if (lossDb <= 0.0) return distance
            return distance + max(distance, 1.0) * (10.0.pow(lossDb / 20.0) - 1.0)
        }

        private fun hearing(receiver: Pose, effective: Double, towardsX: Double, towardsY: Double, towardsZ: Double): Hearing {
            var dx = towardsX - receiver.x
            var dy = towardsY - (receiver.y + EAR_HEIGHT)
            var dz = towardsZ - receiver.z
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            if (len < 1.0E-6) {
                dx = 0.0; dy = 0.0; dz = 1.0
            } else {
                dx /= len; dy /= len; dz /= len
            }
            return Hearing(effective, receiver.camX, receiver.camY, receiver.camZ, dx, dy, dz)
        }

        /**
         * Best (lowest) transmission loss over several mouth/chest → ear/chest rays.
         * Returns +∞ if every ray is blocked.
         */
        private fun directLoss(source: Pose, receiver: Pose, losOnly: Boolean, budgetDb: Double): Double {
            var best = Double.POSITIVE_INFINITY
            for (from in SOURCE_HEIGHTS) {
                for (to in RECEIVER_HEIGHTS) {
                    val loss = traceLoss(
                        source.x, source.y + from, source.z,
                        receiver.x, receiver.y + to, receiver.z,
                        losOnly, min(best, budgetDb)
                    )
                    if (loss < best) best = loss
                    if (best <= 0.0) return 0.0
                }
            }
            return best
        }

        private val SOURCE_HEIGHTS = doubleArrayOf(MOUTH_HEIGHT, CHEST_HEIGHT)
        private val RECEIVER_HEIGHTS = doubleArrayOf(EAR_HEIGHT, CHEST_HEIGHT)

        /**
         * Traces a segment through the voxel grid (Amanatides & Woo) and sums the transmission loss.
         * Returns +∞ if blocked (line of sight mode) or once the loss exceeds [budgetDb].
         */
        private fun traceLoss(
            ax: Double, ay: Double, az: Double,
            bx: Double, by: Double, bz: Double,
            losOnly: Boolean, budgetDb: Double,
        ): Double {
            val dx = bx - ax
            val dy = by - ay
            val dz = bz - az
            val length = sqrt(dx * dx + dy * dy + dz * dz)
            if (length < 1.0E-6) return 0.0

            var x = floor(ax).toInt()
            var y = floor(ay).toInt()
            var z = floor(az).toInt()
            val endX = floor(bx).toInt()
            val endY = floor(by).toInt()
            val endZ = floor(bz).toInt()

            val stepX = sign(dx).toInt()
            val stepY = sign(dy).toInt()
            val stepZ = sign(dz).toInt()
            val tDeltaX = if (dx != 0.0) abs(1.0 / dx) else Double.POSITIVE_INFINITY
            val tDeltaY = if (dy != 0.0) abs(1.0 / dy) else Double.POSITIVE_INFINITY
            val tDeltaZ = if (dz != 0.0) abs(1.0 / dz) else Double.POSITIVE_INFINITY
            var tMaxX = if (dx > 0) (x + 1 - ax) / dx else if (dx < 0) (x - ax) / dx else Double.POSITIVE_INFINITY
            var tMaxY = if (dy > 0) (y + 1 - ay) / dy else if (dy < 0) (y - ay) / dy else Double.POSITIVE_INFINITY
            var tMaxZ = if (dz > 0) (z + 1 - az) / dz else if (dz < 0) (z - az) / dz else Double.POSITIVE_INFINITY

            var loss = 0.0
            var inWall = false
            var tEnter = 0.0
            val maxSteps = abs(endX - x) + abs(endY - y) + abs(endZ - z) + 1
            var first = true

            for (step in 0..maxSteps) {
                val tExit = min(min(tMaxX, tMaxY), min(tMaxZ, 1.0))
                val last = (x == endX && y == endY && z == endZ) || tExit >= 1.0
                val segment = (tExit - tEnter) * length

                if (segment > 0.0) {
                    val acoustic = sampler.get(x, y, z)
                    when (acoustic.kind) {
                        Kind.OPEN -> inWall = false
                        Kind.POROUS -> {
                            inWall = false
                            loss += acoustic.lossDb * min(segment, 1.0)
                        }

                        Kind.SOLID -> {
                            // A player stuck inside a block must not silence themselves.
                            if (!first && !last && segment >= GRAZE_LENGTH) {
                                if (losOnly) return Double.POSITIVE_INFINITY
                                loss += acoustic.lossDb * if (inWall) WALL_THICKNESS_FACTOR else 1.0
                                inWall = true
                            } else {
                                inWall = false
                            }
                        }

                        Kind.SHAPED -> {
                            val inside = acoustic.intersectionLength(
                                ax + dx * tEnter - x, ay + dy * tEnter - y, az + dz * tEnter - z,
                                ax + dx * tExit - x, ay + dy * tExit - y, az + dz * tExit - z,
                            )
                            if (inside > 0.02) {
                                if (losOnly) return Double.POSITIVE_INFINITY
                                // Thin partitions (panes, doors) are a whole wall on their own.
                                loss += acoustic.lossDb * if (inWall) WALL_THICKNESS_FACTOR else 1.0
                                inWall = true
                            } else {
                                inWall = false
                            }
                        }
                    }
                    if (loss > budgetDb || loss > MAX_LOSS_DB) return Double.POSITIVE_INFINITY
                }

                if (last) break
                first = false
                tEnter = tExit
                if (tMaxX < tMaxY) {
                    if (tMaxX < tMaxZ) {
                        x += stepX; tMaxX += tDeltaX
                    } else {
                        z += stepZ; tMaxZ += tDeltaZ
                    }
                } else {
                    if (tMaxY < tMaxZ) {
                        y += stepY; tMaxY += tDeltaY
                    } else {
                        z += stepZ; tMaxZ += tDeltaZ
                    }
                }
            }
            return loss
        }

        /**
         * Finds paths around obstacles (through doorways, around corners) for all [pending] listeners
         * with one bounded Dijkstra search from the speaker.
         */
        private fun diffract(source: Pose, pending: List<Pending>, range: Double, result: MutableMap<UUID, Hearing>) {
            val mouthX = source.x
            val mouthY = source.y + MOUTH_HEIGHT
            val mouthZ = source.z

            // Even the shortest diffracted path pays the base loss, so longer paths can never be heard.
            val budget = range / 10.0.pow(DIFFRACTION_BASE_DB / 20.0)
            val radius = min(ceil(budget).toInt() + 1, MAX_FIELD_RADIUS)
            val vertical = min(ceil(budget).toInt() + 1, MAX_FIELD_VERTICAL_RADIUS)

            val field = SoundField
            field.prepare(floor(mouthX).toInt(), floor(mouthY).toInt(), floor(mouthZ).toInt(), radius, vertical)

            // Targets: the listener's head and chest cells.
            var targetCount = 0
            for (p in pending) {
                targetCount += field.markTarget(p.receiver.x, p.receiver.y + EAR_HEIGHT, p.receiver.z)
                targetCount += field.markTarget(p.receiver.x, p.receiver.y + CHEST_HEIGHT, p.receiver.z)
            }

            if (targetCount > 0) {
                field.seed(mouthX, mouthY, mouthZ)
                field.seed(mouthX, source.y + CHEST_HEIGHT, mouthZ)
                field.solve(budget, targetCount)
            }

            for (p in pending) {
                val receiver = p.receiver
                val earY = receiver.y + EAR_HEIGHT

                var best = p.directEffective
                var towardsX = mouthX
                var towardsY = mouthY
                var towardsZ = mouthZ

                if (targetCount > 0) {
                    for (height in RECEIVER_HEIGHTS) {
                        val cell = field.indexOf(receiver.x, receiver.y + height, receiver.z)
                        if (cell < 0) continue
                        val pathLength = field.costAt(cell, receiver.x, earY, receiver.z)
                        if (!pathLength.isFinite()) continue

                        val ratio = max(pathLength / max(p.distance, 1.0E-3), 1.0)
                        val diffractionDb = min(
                            DIFFRACTION_BASE_DB + DIFFRACTION_DB_PER_DOUBLING * log2(ratio),
                            DIFFRACTION_MAX_DB
                        )
                        val effective = pathLength * 10.0.pow(diffractionDb / 20.0)
                        if (effective < best) {
                            best = effective
                            val apparent = field.apparentSource(cell, APPARENT_SOURCE_LOOKAHEAD)
                            if (apparent != null) {
                                towardsX = apparent[0]; towardsY = apparent[1]; towardsZ = apparent[2]
                            } else {
                                towardsX = mouthX; towardsY = mouthY; towardsZ = mouthZ
                            }
                        }
                    }
                }

                if (best <= range) {
                    result[receiver.uuid] = hearing(receiver, best, towardsX, towardsY, towardsZ)
                }
            }
        }

        private fun dist(ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double): Double {
            val dx = bx - ax
            val dy = by - ay
            val dz = bz - az
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
    }

    /**
     * Dense, reusable grid around the speaker for the diffraction search. Main thread only.
     * Uses epoch stamps instead of clearing arrays between searches.
     */
    private object SoundField {
        // 18-neighbourhood: 6 faces and 12 edges. Corners are reached via two moves.
        private val OFFSETS: Array<IntArray>
        private val LENGTHS: FloatArray

        /** For edge moves: the indices of the two face moves that must be passable (no corner cutting). */
        private val COMPONENTS: Array<IntArray?>

        init {
            val offsets = ArrayList<IntArray>()
            val faces = listOf(
                intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
                intArrayOf(0, 1, 0), intArrayOf(0, -1, 0),
                intArrayOf(0, 0, 1), intArrayOf(0, 0, -1)
            )
            offsets += faces
            for (dx in -1..1) for (dy in -1..1) for (dz in -1..1) {
                if (abs(dx) + abs(dy) + abs(dz) == 2) offsets += intArrayOf(dx, dy, dz)
            }
            OFFSETS = offsets.toTypedArray()
            LENGTHS = FloatArray(OFFSETS.size) { i ->
                val o = OFFSETS[i]
                sqrt((o[0] * o[0] + o[1] * o[1] + o[2] * o[2]).toFloat())
            }
            COMPONENTS = Array(OFFSETS.size) { i ->
                val o = OFFSETS[i]
                if (abs(o[0]) + abs(o[1]) + abs(o[2]) != 2) return@Array null
                val parts = ArrayList<Int>(2)
                for (axis in 0..2) {
                    if (o[axis] == 0) continue
                    val face = IntArray(3).also { it[axis] = o[axis] }
                    parts += faces.indexOfFirst { it.contentEquals(face) }
                }
                parts.toIntArray()
            }
        }

        private var originX = 0
        private var originY = 0
        private var originZ = 0
        private var sizeX = 0
        private var sizeY = 0
        private var sizeZ = 0

        private var cost = FloatArray(0)
        private var parent = ByteArray(0)
        private var costStamp = IntArray(0)
        private var multiplier = FloatArray(0)
        private var multiplierStamp = IntArray(0)
        private var forcedStamp = IntArray(0)
        private var targetStamp = IntArray(0)
        private var epoch = 0

        private var heap = LongArray(1024)
        private var heapSize = 0

        fun prepare(cx: Int, cy: Int, cz: Int, radius: Int, vertical: Int) {
            sizeX = radius * 2 + 1
            sizeY = vertical * 2 + 1
            sizeZ = radius * 2 + 1
            originX = cx - radius
            originY = cy - vertical
            originZ = cz - radius
            val cells = sizeX * sizeY * sizeZ
            if (cost.size < cells) {
                cost = FloatArray(cells)
                parent = ByteArray(cells)
                costStamp = IntArray(cells)
                multiplier = FloatArray(cells)
                multiplierStamp = IntArray(cells)
                forcedStamp = IntArray(cells)
                targetStamp = IntArray(cells)
                epoch = 0
            }
            if (++epoch == Int.MAX_VALUE) {
                costStamp.fill(0); multiplierStamp.fill(0); forcedStamp.fill(0); targetStamp.fill(0)
                epoch = 1
            }
            heapSize = 0
        }

        fun indexOf(x: Double, y: Double, z: Double): Int =
            index(floor(x).toInt() - originX, floor(y).toInt() - originY, floor(z).toInt() - originZ)

        private fun index(lx: Int, ly: Int, lz: Int): Int {
            if (lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ) return -1
            return (lx * sizeY + ly) * sizeZ + lz
        }

        /** Marks a listener cell. Returns 1 if it is a new target inside the field. */
        fun markTarget(x: Double, y: Double, z: Double): Int {
            val idx = indexOf(x, y, z)
            if (idx < 0) return 0
            forcedStamp[idx] = epoch
            if (targetStamp[idx] == epoch) return 0
            targetStamp[idx] = epoch
            return 1
        }

        fun seed(x: Double, y: Double, z: Double) {
            val idx = indexOf(x, y, z)
            if (idx < 0) return
            forcedStamp[idx] = epoch
            val c = centerDistance(idx, x, y, z).toFloat()
            if (costStamp[idx] == epoch && cost[idx] <= c) return
            costStamp[idx] = epoch
            cost[idx] = c
            parent[idx] = -1
            push(c, idx)
        }

        fun solve(budget: Double, targetCount: Int) {
            var remaining = targetCount
            val limit = budget.toFloat()
            while (heapSize > 0) {
                val entry = pop()
                val c = Float.fromBits((entry ushr 32).toInt())
                val idx = (entry and 0xFFFFFFFFL).toInt()
                if (costStamp[idx] != epoch || c > cost[idx]) continue
                if (c > limit) break
                if (targetStamp[idx] == epoch) {
                    targetStamp[idx] = 0 // settled
                    if (--remaining == 0) break
                }

                val lz = idx % sizeZ
                val ly = (idx / sizeZ) % sizeY
                val lx = idx / (sizeZ * sizeY)

                for (n in OFFSETS.indices) {
                    val o = OFFSETS[n]
                    val nIdx = index(lx + o[0], ly + o[1], lz + o[2])
                    if (nIdx < 0) continue
                    val m = multiplierOf(nIdx, lx + o[0], ly + o[1], lz + o[2])
                    if (m.isInfinite()) continue
                    val components = COMPONENTS[n]
                    if (components != null) {
                        var blocked = false
                        for (face in components) {
                            val f = OFFSETS[face]
                            val fIdx = index(lx + f[0], ly + f[1], lz + f[2])
                            if (fIdx < 0 || multiplierOf(fIdx, lx + f[0], ly + f[1], lz + f[2]).isInfinite()) {
                                blocked = true
                                break
                            }
                        }
                        if (blocked) continue
                    }
                    val nc = c + LENGTHS[n] * m
                    if (nc > limit) continue
                    if (costStamp[nIdx] == epoch && nc >= cost[nIdx]) continue
                    costStamp[nIdx] = epoch
                    cost[nIdx] = nc
                    parent[nIdx] = n.toByte()
                    push(nc, nIdx)
                }
            }
        }

        /** Path length to the given listener position through [idx], or +∞ if unreachable. */
        fun costAt(idx: Int, x: Double, y: Double, z: Double): Double {
            if (costStamp[idx] != epoch) return Double.POSITIVE_INFINITY
            return cost[idx] + centerDistance(idx, x, y, z)
        }

        /**
         * Walks the path back from the listener towards the speaker and returns the point [lookahead] blocks
         * along it (e.g. the doorway the voice comes through), or `null` if the speaker is that close.
         */
        fun apparentSource(fromIdx: Int, lookahead: Double): DoubleArray? {
            var idx = fromIdx
            var lx = idx / (sizeZ * sizeY)
            var ly = (idx / sizeZ) % sizeY
            var lz = idx % sizeZ
            var travelled = 0.0
            while (travelled < lookahead) {
                val p = parent[idx].toInt()
                if (p < 0) return null
                val o = OFFSETS[p]
                lx -= o[0]; ly -= o[1]; lz -= o[2]
                travelled += LENGTHS[p]
                idx = index(lx, ly, lz)
                if (idx < 0 || costStamp[idx] != epoch) return null
            }
            return doubleArrayOf(originX + lx + 0.5, originY + ly + 0.5, originZ + lz + 0.5)
        }

        private fun multiplierOf(idx: Int, lx: Int, ly: Int, lz: Int): Float {
            if (multiplierStamp[idx] == epoch) return multiplier[idx]
            val m = if (forcedStamp[idx] == epoch) 1.0f
            else sampler.get(originX + lx, originY + ly, originZ + lz).gridMultiplier
            multiplier[idx] = m
            multiplierStamp[idx] = epoch
            return m
        }

        private fun centerDistance(idx: Int, x: Double, y: Double, z: Double): Double {
            val lz = idx % sizeZ
            val ly = (idx / sizeZ) % sizeY
            val lx = idx / (sizeZ * sizeY)
            val dx = x - (originX + lx + 0.5)
            val dy = y - (originY + ly + 0.5)
            val dz = z - (originZ + lz + 0.5)
            return sqrt(dx * dx + dy * dy + dz * dz)
        }

        // Binary min-heap of (cost bits << 32 | index). Costs are non-negative, so their bit patterns sort correctly.
        private fun push(c: Float, idx: Int) {
            if (heapSize == heap.size) heap = heap.copyOf(heap.size * 2)
            var i = heapSize++
            val entry = (c.toRawBits().toLong() shl 32) or (idx.toLong() and 0xFFFFFFFFL)
            while (i > 0) {
                val p = (i - 1) ushr 1
                if (heap[p] <= entry) break
                heap[i] = heap[p]
                i = p
            }
            heap[i] = entry
        }

        private fun pop(): Long {
            val top = heap[0]
            val last = heap[--heapSize]
            var i = 0
            while (true) {
                val l = i * 2 + 1
                if (l >= heapSize) break
                val r = l + 1
                val child = if (r < heapSize && heap[r] < heap[l]) r else l
                if (heap[child] >= last) break
                heap[i] = heap[child]
                i = child
            }
            if (heapSize > 0) heap[i] = last
            return top
        }
    }

    // endregion

    // region block acoustics

    private enum class Kind {
        /** No collision: air, plants, signs, torches, open doors. */
        OPEN,

        /** Lets sound through with a small loss: fences, bars, chains, ladders, leaves. */
        POROUS,

        /** Partial collision shape; only blocks rays that actually hit the shape. */
        SHAPED,

        /** Full block or liquid. */
        SOLID,
    }

    private class Acoustic(
        val kind: Kind,
        /** Transmission loss in dB per crossing. */
        val lossDb: Double,
        /** Collision boxes relative to the block, as minX, minY, minZ, maxX, maxY, maxZ (SHAPED only). */
        private val boxes: DoubleArray? = null,
        /** Cost multiplier for the diffraction search; +∞ if sound cannot flow through the cell. */
        val gridMultiplier: Float,
    ) {
        /** Longest length of the local segment p0→p1 inside any collision box. */
        fun intersectionLength(
            x0: Double, y0: Double, z0: Double,
            x1: Double, y1: Double, z1: Double,
        ): Double {
            val boxes = boxes ?: return 0.0
            val dx = x1 - x0
            val dy = y1 - y0
            val dz = z1 - z0
            val length = sqrt(dx * dx + dy * dy + dz * dz)
            var best = 0.0
            var i = 0
            while (i < boxes.size) {
                var tMin = 0.0
                var tMax = 1.0
                var hit = true
                for (axis in 0..2) {
                    val o = when (axis) { 0 -> x0; 1 -> y0; else -> z0 }
                    val d = when (axis) { 0 -> dx; 1 -> dy; else -> dz }
                    val min = boxes[i + axis]
                    val max = boxes[i + axis + 3]
                    if (abs(d) < 1.0E-12) {
                        if (o < min || o > max) { hit = false; break }
                    } else {
                        var t1 = (min - o) / d
                        var t2 = (max - o) / d
                        if (t1 > t2) { val t = t1; t1 = t2; t2 = t }
                        if (t1 > tMin) tMin = t1
                        if (t2 < tMax) tMax = t2
                        if (tMin > tMax) { hit = false; break }
                    }
                }
                if (hit) best = max(best, (tMax - tMin) * length)
                i += 6
            }
            return best
        }

        companion object {
            val AIR = Acoustic(Kind.OPEN, 0.0, gridMultiplier = 1.0f)

            /** Unloaded chunks are treated as solid rock. */
            val UNKNOWN = Acoustic(Kind.SOLID, MAX_LOSS_DB, gridMultiplier = Float.POSITIVE_INFINITY)

            fun porous(lossDb: Double) =
                Acoustic(Kind.POROUS, lossDb, gridMultiplier = 10.0.pow(lossDb / 20.0).toFloat())

            fun solid(lossDb: Double) =
                Acoustic(Kind.SOLID, lossDb, gridMultiplier = Float.POSITIVE_INFINITY)
        }
    }

    private object BlockAcoustics {
        // Transmission loss per block in dB (roughly: mass law + absorption, tuned for gameplay).
        private const val FENCE_DB = 1.0
        private const val BARRIER_DB = 0.5
        private const val COBWEB_DB = 2.0
        private const val LEAVES_DB = 3.0
        private const val POWDER_SNOW_DB = 8.0
        private const val WOODEN_DOOR_DB = 12.0
        private const val METAL_DOOR_DB = 20.0
        private const val WATER_DB = 14.0
        private const val LAVA_DB = 24.0
        private const val WOOD_DB = 16.0
        private const val STONE_DB = 24.0
        private const val GLASS_PANE_DB = 22.0
        private const val GLASS_DB = 26.0
        private const val TINTED_GLASS_DB = 28.0
        private const val ABSORBER_DB = 26.0
        private const val WOOL_DB = 30.0
        private const val DENSE_DB = 32.0

        private val cache = HashMap<BlockData, Acoustic>()

        fun of(block: Block): Acoustic {
            val data = block.blockData
            cache[data]?.let { return it }
            if (cache.size > 8192) cache.clear()
            return classify(block, data).also { cache[data] = it }
        }

        private fun classify(block: Block, data: BlockData): Acoustic {
            val type = data.material
            when {
                type.isAir -> return Acoustic.AIR
                type == Material.WATER || type == Material.BUBBLE_COLUMN -> return Acoustic.solid(WATER_DB)
                type == Material.LAVA -> return Acoustic.solid(LAVA_DB)
                type == Material.BARRIER || type == Material.STRUCTURE_VOID -> return Acoustic.porous(BARRIER_DB)
                type == Material.LIGHT -> return Acoustic.AIR
                type == Material.COBWEB -> return Acoustic.porous(COBWEB_DB)
                type == Material.POWDER_SNOW -> return Acoustic.porous(POWDER_SNOW_DB)
                Tag.LEAVES.isTagged(type) -> return Acoustic.porous(LEAVES_DB)
                data is Openable && data.isOpen -> return Acoustic.AIR
                Tag.FENCES.isTagged(type) || Tag.FENCE_GATES.isTagged(type) || Tag.BARS.isTagged(type)
                        || Tag.CHAINS.isTagged(type) || Tag.CLIMBABLE.isTagged(type) -> return Acoustic.porous(FENCE_DB)
                block.isPassable -> return Acoustic.AIR
            }

            val boxes = block.collisionShape.boundingBoxes
            if (boxes.isEmpty()) return Acoustic.AIR

            val loss = lossOf(type)
            val flat = DoubleArray(boxes.size * 6)
            var volume = 0.0
            var verticalPartition = false
            for ((i, box) in boxes.withIndex()) {
                val minX = box.minX.coerceIn(0.0, 1.0)
                val minY = box.minY.coerceIn(0.0, 1.0)
                val minZ = box.minZ.coerceIn(0.0, 1.0)
                val maxX = box.maxX.coerceIn(0.0, 1.0)
                val maxY = box.maxY.coerceIn(0.0, 1.0)
                val maxZ = box.maxZ.coerceIn(0.0, 1.0)
                flat[i * 6] = minX; flat[i * 6 + 1] = minY; flat[i * 6 + 2] = minZ
                flat[i * 6 + 3] = maxX; flat[i * 6 + 4] = maxY; flat[i * 6 + 5] = maxZ
                val w = maxX - minX
                val h = maxY - minY
                val d = maxZ - minZ
                volume += w * h * d
                // A wall-like plate spanning the block (closed door, connected pane) seals it for flowing sound.
                if (h >= 0.85 && (w >= 0.85 || d >= 0.85)) verticalPartition = true
            }

            if (volume >= 0.999) return Acoustic.solid(loss)

            val passable = volume <= 0.5 && !verticalPartition
            return Acoustic(
                Kind.SHAPED, loss, flat,
                gridMultiplier = if (passable) (1.0 + volume * 0.5).toFloat() else Float.POSITIVE_INFINITY
            )
        }

        private fun lossOf(type: Material): Double {
            val name = type.name
            return when {
                name.contains("GLASS") -> when {
                    name.endsWith("PANE") -> GLASS_PANE_DB
                    type == Material.TINTED_GLASS -> TINTED_GLASS_DB
                    else -> GLASS_DB
                }

                Tag.WOOL.isTagged(type) || Tag.WOOL_CARPETS.isTagged(type) -> WOOL_DB
                type == Material.SPONGE || type == Material.WET_SPONGE || type == Material.HAY_BLOCK -> ABSORBER_DB
                Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type) ->
                    if (name.contains("IRON") || name.contains("COPPER")) METAL_DOOR_DB else WOODEN_DOOR_DB

                type.blastResistance >= 600f -> DENSE_DB
                Tag.PLANKS.isTagged(type) || Tag.LOGS.isTagged(type) || type.isFlammable -> WOOD_DB
                else -> STONE_DB
            }
        }
    }

    /** Per-pass cache of block acoustics by position (open addressing). Main thread only. */
    private val sampler = BlockSampler()

    private class BlockSampler {
        private var world: World? = null
        private var minY = 0
        private var maxY = 0
        private var keys = LongArray(INITIAL_CAPACITY).also { it.fill(EMPTY) }
        private var values = arrayOfNulls<Acoustic>(INITIAL_CAPACITY)
        private var size = 0

        fun reset(world: World) {
            this.world = world
            minY = world.minHeight
            maxY = world.maxHeight
            if (size > 0) {
                keys.fill(EMPTY)
                values.fill(null)
                size = 0
            }
        }

        fun get(x: Int, y: Int, z: Int): Acoustic {
            if (y < minY || y >= maxY) return Acoustic.AIR
            val key = pack(x, y, z)
            val mask = keys.size - 1
            var i = mix(key) and mask
            while (true) {
                val k = keys[i]
                if (k == key) return values[i]!!
                if (k == EMPTY) break
                i = (i + 1) and mask
            }
            val acoustic = load(x, y, z)
            keys[i] = key
            values[i] = acoustic
            if (++size * 2 > keys.size) grow()
            return acoustic
        }

        private fun load(x: Int, y: Int, z: Int): Acoustic {
            val world = world ?: return Acoustic.UNKNOWN
            if (!world.isChunkLoaded(x shr 4, z shr 4)) return Acoustic.UNKNOWN
            return BlockAcoustics.of(world.getBlockAt(x, y, z))
        }

        private fun grow() {
            val oldKeys = keys
            val oldValues = values
            keys = LongArray(oldKeys.size * 2).also { it.fill(EMPTY) }
            values = arrayOfNulls(oldKeys.size * 2)
            val mask = keys.size - 1
            for (j in oldKeys.indices) {
                val k = oldKeys[j]
                if (k == EMPTY) continue
                var i = mix(k) and mask
                while (keys[i] != EMPTY) i = (i + 1) and mask
                keys[i] = k
                values[i] = oldValues[j]
            }
        }

        private companion object {
            const val INITIAL_CAPACITY = 4096
            const val EMPTY = Long.MIN_VALUE

            fun pack(x: Int, y: Int, z: Int): Long =
                ((x.toLong() and 0x3FFFFFF) shl 38) or ((z.toLong() and 0x3FFFFFF) shl 12) or (y.toLong() and 0xFFF)

            fun mix(key: Long): Int {
                var h = key * -0x61c8864680b583ebL
                h = h xor (h ushr 32)
                return h.toInt() xor (h ushr 16).toInt()
            }
        }
    }

    // endregion
}
