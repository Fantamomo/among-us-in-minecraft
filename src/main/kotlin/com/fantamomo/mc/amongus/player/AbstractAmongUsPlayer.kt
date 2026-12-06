package com.fantamomo.mc.amongus.player

import com.destroystokyo.paper.profile.PlayerProfile
import com.fantamomo.mc.amongus.ability.Ability
import com.fantamomo.mc.amongus.ability.AbilityManager
import com.fantamomo.mc.amongus.ability.AssignedAbility
import com.fantamomo.mc.amongus.ability.abilities.ReportAbility
import com.fantamomo.mc.amongus.ability.item.AbilityItem
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.manager.ItemManager.markWithGame
import com.fantamomo.mc.amongus.modification.AssignedModification
import com.fantamomo.mc.amongus.modification.Modification
import com.fantamomo.mc.amongus.player.info.DeadReason
import com.fantamomo.mc.amongus.role.AssignedRole
import com.fantamomo.mc.amongus.role.crewmates.CrewmateRole
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.task.TaskManager
import com.fantamomo.mc.amongus.util.TickContext
import com.fantamomo.mc.amongus.util.log.elements.AssignActionElements
import de.maxhenkel.voicechat.api.VoicechatConnection
import net.kyori.adventure.audience.Audience
import org.bukkit.Location
import org.bukkit.entity.Mannequin
import org.bukkit.inventory.meta.trim.ArmorTrim
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.*
import kotlin.time.Instant

/**
 * Represents an abstract implementation of an Among Us player, defining core properties and behaviors
 * that all player types must implement or override. This includes details such as name, color, abilities,
 * and role management within the game.
 *
 * @see AmongUsPlayer
 * @see HumanAmongUsPlayer
 * @see BotAmongUsPlayer
 *
 * @author Fantamomo
 * @since 2.0-SNAPSHOT
 */
sealed class AbstractAmongUsPlayer(
    override val uuid: UUID,
    override val game: Game
) : AmongUsPlayer {
    abstract override val name: String
    abstract override val locale: Locale
    abstract override val profile: PlayerProfile

    abstract override var color: PlayerColor
        internal set

    abstract override var armorTrim: ArmorTrim?
        internal set

    override val visibleColor: PlayerColor
        get() {
            val camouflageTarget = game.morphManager.camouflageTarget()
            if (camouflageTarget != null) return camouflageTarget.color
            val morphPlayer = game.morphManager.getMorphedPlayer(this)
            return morphPlayer?.target?.color ?: color
        }

    internal var assignedRole: AssignedRole<*, *>? = null
    override val role: AssignedRole<*, *>
        get() = assignedRole ?: throw IllegalStateException("Role not assigned")

    override var modification: AssignedModification<*, *>? = null
        internal set

    override val tasks: Set<TaskManager.RegisteredTask>
        get() = game.taskManager.get(this)

    @Suppress("PropertyName")
    internal val _abilities: MutableList<AssignedAbility<*, *>> = mutableListOf()
    override val abilities: List<AssignedAbility<*, *>>
        get() = _abilities

    override var deadReason: DeadReason? = null
        internal set

    override val location: Location
        get() = mannequinController.getEntity()?.location ?: throw IllegalStateException("No location available")
    override val mannequinController = MannequinController(this)
    override var meetingButtonsPressed: Int = 0
    override var lastKillTime: Instant? = null
        internal set
    abstract override val audience: Audience

    /**
     * The returned instance should be retrieved every time it is needed, as it may change and no longer be up-to-date.
     *
     * This method will **not** return `null` if [Game.voiceChatEnabled] is `false`.
     *
     * On a [BotAmongUsPlayer], it will always return `null`.
     *
     * We can declare this property even though it would through an exception if [com.fantamomo.mc.amongus.AmongUsConstants.VOICE_CHAT_AVAILABLE] is `false`,
     * because [VoicechatConnection] would not be available. But because it is abstract and only a function at runtime, no exception will be thrown.
     */
    abstract val voiceChatConnection: VoicechatConnection?


    // Functions

    internal open fun updateHelmet() {
        val helmet = color.toItemStack(armorTrim)
        helmet.markWithGame()
        if (this is HumanAmongUsPlayer) {
            @Suppress("UsePropertyAccessSyntax")
            player?.inventory?.setHelmet(helmet)
            @Suppress("UsePropertyAccessSyntax")
            if (_wardrobeMannequin is Mannequin) wardrobeMannequin?.equipment?.setHelmet(helmet)
        }
        if (!game.morphManager.isMorphed(this)) {
            @Suppress("UsePropertyAccessSyntax")
            mannequinController.getEntity()?.equipment?.setHelmet(helmet)
        }
        game.updateAllWardrobeInventories()
    }

    fun addNewAbility(ability: Ability<*, *>) {
        if (!game.phase.isPlaying && game.phase != GamePhase.REVEALING_ROLES) throw IllegalStateException("Cannot add ability in this phase")
        if (!ability.canAssignTo(this)) throw IllegalArgumentException("Ability cannot be assigned to this player")
        val assigned = ability.assignTo(this)
        AbilityManager.registerAbility(assigned)
        _abilities.add(assigned)
        if (game.phase == GamePhase.REVEALING_ROLES) return
        val player = (this as? HumanAmongUsPlayer)?.player
        for (item in assigned.items) {
            item.startCooldown()
            player?.inventory?.addItem(item.get())
        }
    }

    internal open fun notifyAbilityItemChange(item: AbilityItem) {}

    internal open fun preStart() {
        var role = assignedRole
        if (role == null) {
            role = CrewmateRole.assignTo(this)
            assignedRole = role
        }
        addNewAbility(ReportAbility)
        role.definition.defaultAbilities.forEach { addNewAbility(it) }
    }

    internal open fun start() {
        var role = assignedRole
        if (role == null) {
            role = CrewmateRole.assignTo(this)
            assignedRole = role
        }
        var modification = modification
        if (modification == null && game.settings[SettingsKey.MODIFIER.ENABLED]) {
            modification = Modification.randomModification(this)
            if (modification != null) {
                game.actionLog.add(AssignActionElements.AssignModification(uuid, modification.definition.id))
                this.modification = modification
            }
        }
        modification?.onStart()
        modification?.onGameStart()

        for (assigned in abilities) {
            for (item in assigned.items) {
                item.startCooldown()
            }
        }

        for (player in game.players) {
            if (player === this || player.isBot) continue
            val p = player.player ?: continue
            mannequinController.updateNameTag(p)
        }
    }

    internal fun addGhostImprovements() {
        if (isAlive()) return
        internalEntity?.addPotionEffect(GHOST_SPEED)
    }

    override fun hasAbility(ability: Ability<*, *>) = abilities.any { it.definition === ability }

    override fun canSee(other: AmongUsPlayer): Boolean {
        if (other === this) return false
        if (other.game !== game) return false
        if (other.isVented()) return false
        if (!other.isAlive() && this.isAlive()) return false
        return true
    }

    internal open fun tick(tickContext: TickContext) {
        modification?.onTick(tickContext)
        mannequinController.syncFromOwner()
    }

    companion object {
        private val GHOST_SPEED = PotionEffect(PotionEffectType.SPEED, -1, 1, false, false)
    }
}