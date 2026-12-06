package com.fantamomo.mc.amongus.role.crewmates

import com.fantamomo.mc.amongus.ability.Ability
import com.fantamomo.mc.amongus.ability.abilities.PlaceBeehiveAbility
import com.fantamomo.mc.amongus.events.AmongUsEvent
import com.fantamomo.mc.amongus.events.player.PlayerKillEvent
import com.fantamomo.mc.amongus.player.AmongUsPlayer
import com.fantamomo.mc.amongus.player.internalEntityOrMannequin
import com.fantamomo.mc.amongus.player.mannequin
import com.fantamomo.mc.amongus.role.AssignedRole
import com.fantamomo.mc.amongus.role.Role
import com.fantamomo.mc.amongus.role.Team
import com.fantamomo.mc.amongus.role.imposters.WitchRole
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.util.TickContext
import com.fantamomo.mc.amongus.util.log.ActionLogLocationObject.Companion.toActionLogLocationObject
import com.fantamomo.mc.amongus.util.log.elements.BeekeeperActionElement
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.BlockType
import org.bukkit.entity.Bee
import org.bukkit.event.entity.CreatureSpawnEvent
import kotlin.math.abs
import kotlin.random.Random

object BeekeeperRole : Role<BeekeeperRole, BeekeeperRole.AssignedBeekeeperRole> {

    override val id: String = "beekeeper"
    override val team: Team = Team.CREWMATES
    override val defaultAbilities: Set<Ability<*, *>> = setOf(PlaceBeehiveAbility)

    override fun assignTo(player: AmongUsPlayer) = AssignedBeekeeperRole(player)

    private fun beeCount(): Int = Random.nextInt(2, 5)

    class AssignedBeekeeperRole(
        override val player: AmongUsPlayer
    ) : AssignedRole<BeekeeperRole, AssignedBeekeeperRole> {

        override val definition = BeekeeperRole

        val beehives = mutableSetOf<Beehive>()

        val maxBeehives = player.game.settings[
            SettingsKey.ROLES.BEEKEEPER.MAX_CONCURRENT_BEEHIVES
        ]

        private var listener: (PlayerKillEvent) -> Unit = {}

        inner class Beehive(
            val fence: Location,
            val beehive: Location
        ) {

            var target: AmongUsPlayer? = null
                private set

            val attacking: Boolean
                get() = target != null

            val bees = mutableSetOf<Bee>()

            var chasingMurder: Boolean = false
                private set

            private var returning = false
            private var followTicksRemaining = 0

            fun attack(target: AmongUsPlayer, isMurder: Boolean, followTicks: Int) {
                if (attacking || returning) return

                val targetEntity = if (isMurder) {
                    target.internalEntityOrMannequin
                } else {
                    target.mannequin.takeUnless { it.isInvisible }
                        ?: target.game.killManager.corpseOf(target)?.mannequin
                        ?: throw IllegalStateException("The dead victim has no corpse")
                }

                if (!targetEntity.isValid || targetEntity.isDead || targetEntity.isInvisible) {
                    return
                }

                this.target = target
                this.chasingMurder = isMurder
                this.followTicksRemaining = followTicks

                repeat(beeCount()) {
                    beehive.world.spawn(
                        beehive,
                        Bee::class.java,
                        CreatureSpawnEvent.SpawnReason.CUSTOM
                    ) { bee ->
                        bees.add(bee)

                        bee.isInvulnerable = true
                        bee.target = targetEntity
                        bee.anger = followTicks
                        bee.cannotEnterHiveTicks = followTicks
                        bee.setHasStung(false)
                    }
                }

                player.game.actionLog.add(
                    BeekeeperActionElement.BeeAttack(
                        target = target.uuid,
                        hivePosition = beehive.toActionLogLocationObject(),
                        hiveOwner = player.uuid
                    )
                )

                if (bees.isEmpty()) finishAttack()
            }

            fun tick() {
                if (!attacking && !returning) return

                if (!returning) {
                    followTicksRemaining--

                    if (followTicksRemaining <= 0) {
                        returning = true

                        bees.forEach { bee ->
                            bee.target = null
                            bee.setHasStung(false)
                        }
                    }

                    return
                }

                bees.removeIf { !it.isValid || it.isDead }

                if (bees.isEmpty()) {
                    finishAttack()
                    return
                }

                val hiveLocation = beehive.clone().add(0.5, 0.5, 0.5)

                bees.toList().forEach { bee ->
                    if (!bee.isValid || bee.isDead) {
                        bees.remove(bee)
                        return@forEach
                    }

                    val direction = hiveLocation.toVector()
                        .subtract(bee.location.toVector())

                    if (direction.length() <= 0.8) {
                        bee.remove()
                        bees.remove(bee)
                        return@forEach
                    }

                    bee.velocity = direction.normalize().multiply(0.35)
                }

                if (bees.isEmpty()) finishAttack()
            }

            private fun finishAttack() {
                bees.forEach { bee ->
                    if (bee.isValid) {
                        bee.remove()
                    }
                }

                bees.clear()

                val target = target

                if (target != null) {
                    // well, when finishAttack is called, target should be none null, but just in case
                    player.game.actionLog.add(
                        BeekeeperActionElement.BeeAttackEnd(
                            target = target.uuid,
                            hivePosition = beehive.toActionLogLocationObject(),
                            hiveOwner = player.uuid
                        )
                    )
                }

                beehive.block.type = Material.AIR
                fence.block.type = Material.AIR

                this.target = null
                chasingMurder = false
                returning = false

                beehives.remove(this)
            }

            fun remove() {
                bees.forEach { bee ->
                    if (bee.isValid) {
                        bee.remove()
                    }
                }

                bees.clear()

                beehive.block.type = Material.AIR
                fence.block.type = Material.AIR

                target = null
                chasingMurder = false
                returning = false
            }
        }

        fun placeBeehive(): Boolean {
            return placeBeehive(player.internalEntityOrMannequin.location)
        }

        private fun placeBeehive(location: Location): Boolean {
            val location = location.toCenterLocation()

            if (beehives.size >= maxBeehives) return false

            if (!location.block.isEmpty) return false

            val blockAbove = location.clone().add(0.0, 1.0, 0.0)

            if (!blockAbove.block.isEmpty) return false

            val blockUnder = location.clone().add(0.0, -1.0, 0.0)

            if (blockUnder.block.isEmpty) return false

            location.block.blockData = BlockType.OAK_FENCE.createBlockData { data ->
                data.allowedFaces.forEach { face ->
                    data.setFace(face, false)
                }
            }

            blockAbove.block.blockData = BlockType.BEE_NEST.createBlockData()

            val beehive = Beehive(location, blockAbove)
            player.game.actionLog.add(
                BeekeeperActionElement.PlaceBeehive(
                    player.uuid,
                    beehive.beehive.let { Triple(it.blockX, it.blockY, it.blockZ) })
            )
            beehives.add(beehive)

            return true
        }

        private fun getVisibilityLocation(
            origin: Location,
            target: Location
        ): Location {
            val targetCenter = target.toCenterLocation()

            val direction = targetCenter.toVector()
                .subtract(origin.toVector())
                .normalize()

            val maxComponent = maxOf(
                abs(direction.x),
                abs(direction.y),
                abs(direction.z)
            )

            if (maxComponent == 0.0) return targetCenter

            val distanceToBlockSurface = 0.5 / maxComponent

            return targetCenter.subtract(direction.multiply(distanceToBlockSurface + 0.05))
        }

        override fun onGameStart() {
            val manager = player.game.eventManager

            @Suppress("UNCHECKED_CAST")
            manager.unregister(listener as (AmongUsEvent) -> Unit)

            listener = listener@{ event ->
                val murderer = event.player
                val victim = event.victim

                val isWitchKill = murderer.role.definition === WitchRole

                val target = if (isWitchKill) victim else murderer

                val targetEntity = target.internalEntityOrMannequin

                val seeDistance = player.game.settings[SettingsKey.ROLES.BEEKEEPER.BEE_SEE_DISTANCE]

                val followDuration = player.game.settings[SettingsKey.ROLES.BEEKEEPER.BEE_FOLLOW_DURATION]

                val followTicks = (followDuration.inWholeMilliseconds / 50L)
                    .coerceIn(1L, Int.MAX_VALUE.toLong())
                    .toInt()

                if (!targetEntity.isValid || targetEntity.isDead) return@listener

                if (beehives.isEmpty()) return@listener

                for (beehive in beehives.toList()) {
                    if (beehive.attacking) continue

                    if (targetEntity.world != beehive.beehive.world) continue

                    val targetLocation = targetEntity.location

                    val beeNestLocation = beehive.beehive.toCenterLocation()
                    val fenceLocation = beehive.fence.toCenterLocation()

                    val nestDistance = targetLocation.distance(beeNestLocation)
                    val fenceDistance = targetLocation.distance(fenceLocation)

                    val distance = minOf(nestDistance, fenceDistance)

                    if (seeDistance != 0 && distance > seeDistance) continue

                    val nestVisibilityLocation = getVisibilityLocation(targetLocation, beeNestLocation)

                    val fenceVisibilityLocation = getVisibilityLocation(targetLocation, fenceLocation)

                    val seesNest = targetEntity.hasLineOfSight(nestVisibilityLocation)

                    val seesFence = targetEntity.hasLineOfSight(fenceVisibilityLocation)

                    if (!seesNest && !seesFence) continue

                    beehive.attack(
                        target = target,
                        isMurder = !isWitchKill,
                        followTicks = followTicks
                    )
                }
            }

            manager.register<PlayerKillEvent>(listener)
        }

        override fun tick(tickContext: TickContext) {
            beehives.toList().forEach { beehive ->
                beehive.tick()
            }
        }

        override fun onGameEnd() {
            val manager = player.game.eventManager

            @Suppress("UNCHECKED_CAST")
            manager.unregister(listener as (AmongUsEvent) -> Unit)

            beehives.toList().forEach { it.remove() }

            beehives.clear()
        }
    }
}