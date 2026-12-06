package com.fantamomo.mc.amongus.manager

import com.fantamomo.mc.adventure.text.*
import com.fantamomo.mc.amongus.AmongUs
import com.fantamomo.mc.amongus.ability.AbilityManager
import com.fantamomo.mc.amongus.ai.AiService
import com.fantamomo.mc.amongus.data.AmongUsDebug
import com.fantamomo.mc.amongus.events.meeting.MeetingCallEvent
import com.fantamomo.mc.amongus.events.meeting.MeetingEndEvent
import com.fantamomo.mc.amongus.game.Game
import com.fantamomo.mc.amongus.game.GamePhase
import com.fantamomo.mc.amongus.languages.LanguageManager
import com.fantamomo.mc.amongus.languages.component
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.manager.ItemManager.mark
import com.fantamomo.mc.amongus.manager.ItemManager.markWithGame
import com.fantamomo.mc.amongus.player.*
import com.fantamomo.mc.amongus.player.bot.mangement.BotVoteTargetController
import com.fantamomo.mc.amongus.player.info.DeadReason
import com.fantamomo.mc.amongus.role.Team
import com.fantamomo.mc.amongus.role.crewmates.MayorRole
import com.fantamomo.mc.amongus.role.imposters.WitchRole
import com.fantamomo.mc.amongus.settings.SettingsKey
import com.fantamomo.mc.amongus.util.Cooldown
import com.fantamomo.mc.amongus.util.HasGame
import com.fantamomo.mc.amongus.util.internal.NMS
import com.fantamomo.mc.amongus.util.log.elements.MeetingActionElement
import com.fantamomo.mc.amongus.util.sendComponent
import com.fantamomo.mc.amongus.util.textComponent
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ResolvableProfile
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.TitlePart
import net.kyori.adventure.util.TriState
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.craftbukkit.entity.CraftEntity
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.ArmorStand
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.MenuType.STONECUTTER
import org.bukkit.inventory.StonecuttingRecipe
import org.bukkit.inventory.view.StonecutterView
import org.bukkit.persistence.PersistentDataType
import java.util.*
import kotlin.time.Duration
import kotlin.time.DurationUnit

/**
 * Manages the logic and events related to meetings in the game.
 *
 * This class handles the state and functionality of meetings, including their initiation,
 * ongoing processes, and any associated gameplay mechanics.
 *
 * @author Fantamomo
 * @since 1.0-SNAPSHOT
 */
class MeetingManager(override val game: Game) : HasGame {

    var meeting: Meeting? = null
        private set

    val meetingBlock: Location =
        game.area.meetingBlock ?: error("Meeting block not found")

    private val ejectionFallPoint: Location =
        game.area.ejectedFallPoint ?: error("Ejection fall point not found")

    private val ejectionViewPoint: Location =
        game.area.ejectedViewPoint ?: error("Ejection view point not found")

    private val buttonCooldown = Cooldown(game.settings[SettingsKey.MEETING.MEETING_BUTTON_COOLDOWN], true)

    var currentMeetingNumber = 0
        private set

    private val actionBar = game.actionBarManager.ActionBarPart(
        "meeting",
        ActionBarManager.ActionBarPartType.CENTER,
        500,
        false,
        null
    ).addComponentProvider(false)

    private val actionBarDead = game.actionBarManager.ActionBarPart(
        "meetingDead",
        ActionBarManager.ActionBarPartType.CENTER,
        500,
        false,
        null
    ).addComponentProvider(true)

    private fun ActionBarManager.ActionBarPart.addComponentProvider(dead: Boolean) = apply {
        componentProvider = {
            val meeting = meeting
            if (meeting == null) null
            else when (game.phase) {
                GamePhase.CALLING_MEETING -> ACTIONBAR_MEETING_CALLING
                GamePhase.DISCUSSION -> ACTIONBAR_MEETING_DISCUSSING
                GamePhase.VOTING -> if (dead) ACTIONBAR_MEETING_VOTING_DEAD else ACTIONBAR_MEETING_VOTING
                GamePhase.ENDING_MEETING -> ACTIONBAR_MEETING_ENDING
                else -> ACTIONBAR_MEETING_ERROR
            }
        }
    }

    internal val cameraAnchor: ArmorStand =
        ejectionViewPoint.world.spawn(ejectionViewPoint, ArmorStand::class.java) {
            it.isVisible = false
            it.setCanMove(false)
            it.setGravity(false)
            it.isMarker = true
            it.isVisibleByDefault = false
            EntityManager.addEntityToRemoveOnEnd(game, it)
        }

    private val bossBar: BossBar = BossBar.bossBar(
        Component.text(""),
        1f,
        BossBar.Color.BLUE,
        BossBar.Overlay.PROGRESS
    )

    fun tick() {
        meeting?.tick()
    }

    fun isCurrentlyAMeeting(): Boolean = meeting != null

    fun callMeeting(
        caller: AmongUsPlayer,
        reason: MeetingReason,
        force: Boolean = reason == MeetingReason.BODY,
        updateStatistics: Boolean = true,
        body: AmongUsPlayer? = null
    ) {
        if (meeting != null) return
        caller.internal
        if (!caller.isAlive()) return
        val body = if (reason == MeetingReason.BODY) body
            ?: game.killManager.nearestCorpse(caller.location)?.owner else body
        if (force) {
            meeting = Meeting(caller, reason, body)
            return
        }

        if (caller.isInGhostForm()) {
            caller.audience.sendMessage(Component.translatable("meeting.ghost_form"))
            return
        }

        if (game.sabotageManager.isCurrentlySabotage()) {
            caller.audience.sendMessage(Component.translatable("meeting.sabotage_in_progress"))
            return
        }
        if (buttonCooldown.isRunning()) {
            caller.audience.sendMessage(textComponent {
                translatable("meeting.button_cooldown") {
                    args { string("time", buttonCooldown.remaining().toString(DurationUnit.SECONDS, 0)) }
                }
            })
            return
        }
        if (caller.meetingButtonsPressed >= game.settings[SettingsKey.MEETING.MEETING_BUTTONS]) {
            caller.audience.sendMessage(Component.translatable("meeting.button_limit_reached"))
            return
        }
        caller.meetingButtonsPressed++
        buttonCooldown.reset()
        meeting = Meeting(caller, reason, body)
        if (updateStatistics && caller.isHuman) {
            val statistics = caller.statistics
            statistics.calledEmergency.increment()
            when (reason) {
                MeetingReason.BUTTON -> statistics.buttonPressed.increment()
                MeetingReason.BODY -> statistics.foundBodies.increment()
            }
        }
        game.invalidateAbilities()
    }

    @Suppress("UnstableApiUsage")
    inner class Meeting(
        private val caller: AmongUsPlayer,
        private val reason: MeetingReason,
        private val foundBody: AmongUsPlayer?
    ) {
        private var timer: Cooldown? = null
        internal val votes: MutableMap<Voter, Vote> = mutableMapOf()
        var respawnLocation: Location? = null
            private set
        var ejectedPlayer: AmongUsPlayer? = null
            private set
        val recipes: MutableMap<NamespacedKey, StonecuttingRecipe> = mutableMapOf()
        val voteInventories: MutableMap<AmongUsPlayer, StonecutterView> = mutableMapOf()
        var currentlyEjecting: Boolean = false
            private set
        var disableEventHandler: Boolean = false
            private set
        val foundBodies: List<AmongUsPlayer> = game.killManager.getCorpses().map { it.owner }
        val number: Int = currentMeetingNumber++

        init {
            for (player in game.players) {
                val witch = player.role as? WitchRole.AssignedWitchRole ?: continue
                val currentTarget = witch.currentTarget ?: continue
                if (currentTarget.isAlive()) {
                    game.killManager.killAsWitch(player)
                }
            }

            registerRecipes()
            startMeeting()
        }

        private fun registerRecipes() {
            val server = AmongUs.server
            for (amongUsPlayer in game.players) {
                if (!amongUsPlayer.isAlive()) continue
                val key = NamespacedKey(AmongUs, "meeting/voting/${amongUsPlayer.uuid}")
                recipeKeys.add(key)

                val recipe = server.getRecipe(key)
                if (recipe != null) {
                    recipes[key] = recipe as StonecuttingRecipe
                    continue
                }

                val result = ItemStack(Material.PLAYER_HEAD).apply {
                    setData(
                        DataComponentTypes.PROFILE,
                        ResolvableProfile.resolvableProfile(amongUsPlayer.profile)
                    )
                    val value = textComponent(LanguageManager.ROOT_LOCALE) {
                        translatable("meeting.voting.vote_for") {
                            args {
                                string("player", amongUsPlayer.name)
                            }
                        }
                    }
                    setData(
                        DataComponentTypes.CUSTOM_NAME,
                        value.decoration(TextDecoration.ITALIC, false)
                    )
                    editPersistentDataContainer {
                        it.set(VOTING_KEY, PersistentDataType.STRING, amongUsPlayer.uuid.toString())
                    }
                }

                result.markWithGame()

                val stonecutter = StonecuttingRecipe(key, result, Material.BARRIER)
                server.addRecipe(stonecutter)
                recipes[key] = stonecutter
            }
            val key = NamespacedKey(AmongUs, "meeting/voting/skip")
            recipeKeys.add(key)
            val recipe = server.getRecipe(key)
            if (recipe != null) {
                recipes[key] = recipe as StonecuttingRecipe
                return
            }
            val result = ItemStack(Material.STRUCTURE_VOID).apply {
                setData(
                    DataComponentTypes.ITEM_NAME,
                    textComponent(LanguageManager.ROOT_LOCALE) {
                        translatable("meeting.voting.vote_skip")
                    }
                )
                editPersistentDataContainer {
                    it.set(VOTING_KEY, PersistentDataType.STRING, "skip")
                }
            }
            result.markWithGame()
            val stonecutter = StonecuttingRecipe(key, result, Material.BARRIER)
            server.addRecipe(stonecutter)
            recipes[key] = stonecutter
        }

        private fun startMeeting() {
            game.actionLog.add(MeetingActionElement.Called(caller.uuid, reason, foundBody?.uuid))

            game.eventManager.call(MeetingCallEvent(caller, reason, foundBody))

            setPhase(GamePhase.CALLING_MEETING)

            game.logger.info("Meeting started by ${caller.name} for ${reason.name}")

            game.sabotageManager.currentSabotageType()
                ?.takeIf { it.isCrisis }
                ?.let { game.sabotageManager.endSabotage() }

            game.sabotageManager.currentSabotage()?.pause()

            game.killManager.removeAllCorpses()

            game.morphManager.unmorphAll()

            game.ghostFormManager.exitAll()

            game.taskManager.updateBossbar(meeting = true)

            val title = Component.translatable("meeting.called.title")
            val subtitle = textComponent {
                translatable(reason.calledTranslationKey) {
                    args {
                        component("player") {
                            objectComponent {
                                playerHead {
                                    id(caller.uuid)
                                }
                            }
                            space()
                            text(caller.name)
                        }
                    }
                }
            }

            val chatMessage: Component =
                if (foundBodies.isEmpty()) Component.translatable("meeting.called.info.no_bodies")
                else textComponent {
                    translatable("meeting.called.info.bodies") {
                        args { numeric("count", foundBodies.size) }
                    }
                    for (body in foundBodies) {
                        newLine()
                        objectComponent {
                            playerHead {
                                id(body.uuid)
                            }
                        }
                        space()
                        translatable(if (body === foundBody) "meeting.called.info.body.found" else "meeting.called.info.body") {
                            args { string("player", body.name) }
                        }
                    }
                }

            val meetingSpawn = meetingBlock.toCenterLocation().add(0.0, 1.0, 0.0)

            game.players.forEach { p ->
                if (p.isInCams()) game.cameraManager.leaveCams(p)
                if (p.isVented()) game.ventManager.ventOut(p)

                p.teleport(meetingSpawn)

                if (p.isHuman) {
                    p.humanOrNull?.player?.apply {
                        closeInventory()
                        sendTitlePart(TitlePart.TITLE, title)
                        sendTitlePart(TitlePart.SUBTITLE, subtitle)
                        sendMessage(chatMessage)
                        showBossBar(bossBar)
                    }

                    game.actionBarManager.bar(p).add(if (p.isAlive()) actionBar else actionBarDead)
                }
            }

            if (AiService.isEnabled()) {
                if (AiService.isNotAvailable()) {
                    game.audienceAll.sendComponent {
                        translatable("meeting.ai_service_not_available")
                    }
                }
            }

            startDiscussion()
        }

        private fun startDiscussion() {
            setPhase(GamePhase.DISCUSSION)
            val duration = game.settings[SettingsKey.MEETING.MEETING_DISCUSSION_TIME]
            if (duration <= Duration.ZERO) {
                startVoting()
                return
            }
            timer = Cooldown(duration, true)
        }

        private fun startVoting() {
            val players = game.players
            for (amongUsPlayer in players) {
                if (amongUsPlayer.isBot) continue
                val player = amongUsPlayer.player ?: continue
                for (key in recipes.keys) {
                    player.discoverRecipe(key)
                }
            }
            setPhase(GamePhase.VOTING)
            votes.clear()
            timer = Cooldown(game.settings[SettingsKey.MEETING.MEETING_VOTING_TIME], true)
            if (game.settings[SettingsKey.MEETING.MEETING_DISCUSSION_TIME] >= Duration.ZERO) {
                game.sendTitle(TitlePart.TITLE, Component.translatable("meeting.voting.start"))
                game.audienceAlive.sendTitlePart(
                    TitlePart.SUBTITLE,
                    Component.translatable("meeting.voting.start.subtitle")
                )
                game.audienceDead.sendTitlePart(
                    TitlePart.SUBTITLE,
                    Component.translatable("meeting.voting.start.subtitle.dead")
                )
            }

//            for (amongUsPlayer in players) {
//                if (amongUsPlayer.isHuman) continue
//                if (!amongUsPlayer.isAlive()) continue
//                val voteTargetController = amongUsPlayer.controller.voteTargetController ?: continue
//                if (!voteTargetController.executesAtTheStartOfTheMeeting()) continue
//                when (val target = voteTargetController.getTarget()) {
//                    is BotVoteTargetController.Target.Player -> voteFor(amongUsPlayer, target.player)
//                    BotVoteTargetController.Target.Skip -> voteSkip(amongUsPlayer)
//                    else -> {}
//                }
//            }
        }

        private fun endVoting() {
            if (game.phase == GamePhase.ENDING_MEETING) return
            setPhase(GamePhase.ENDING_MEETING)
            timer = null

            ejectedPlayer = calculateVoteResult()
            respawnLocation = ejectedPlayer?.location
            showVoteResult(ejectedPlayer)
            showVoteDetails()

            game.eventManager.call(MeetingEndEvent(ejectedPlayer, votes, this))

            game.actionLog.add(MeetingActionElement.MeetingResult(ejectedPlayer?.uuid))

            votes.entries.forEach { [voter, vote] ->
                val player = voter.player
                val playerStatistics = player.humanOrNull?.statistics
                playerStatistics?.voted?.increment()
                when (vote) {
                    is Vote.For -> {
                        val target = vote.target
                        if (player.isBot && target.isBot) return@forEach
                        if (target === player) playerStatistics?.votedSelf?.increment()
                        val targetStatistics = target.humanOrNull?.statistics
                        targetStatistics?.accused?.increment()
                        targetStatistics?.accusedAs[target.role.definition]?.increment()
                        playerStatistics?.votedAt[target.role.definition]?.increment()
                        if (target.role.definition.team == Team.IMPOSTERS) {
                            playerStatistics?.votedCorrect?.increment()
                            targetStatistics?.accusedCorrect?.increment()
                        } else {
                            playerStatistics?.votedWrong?.increment()
                            targetStatistics?.accusedWrong?.increment()
                        }
                    }

                    Vote.Skip -> if (player.isHuman) player.statistics.votedSkip.increment()
                }
            }

            for (player in game.players) {
                if (player.isBot) continue
                if (player !== ejectedPlayer && player.isAlive()) {
                    player.statistics.emergencyMeetingsSurvived.increment()
                }
                player.player?.closeInventory()
            }

            game.logger.info("Meeting ended. Ejected player: ${ejectedPlayer?.name ?: "None"}")

            Bukkit.getScheduler().runTaskLater(AmongUs, { ->
                startEjection(ejectedPlayer)
            }, 60L)
        }

        fun voteFor(voter: AmongUsPlayer, target: AmongUsPlayer): Boolean {
            val mayorVote = voter.role.definition === MayorRole && hasVoted(voter)
            return voteFor(voter, target, mayorVote)
        }

        fun voteFor(voter: AmongUsPlayer, target: AmongUsPlayer, mayorVote: Boolean): Boolean {
            val voter = if (mayorVote) Voter.MayorVoter(voter) else Voter.NormalPlayer(voter)
            if (game.phase != GamePhase.VOTING || voter in votes) return false
            if (!target.isAlive()) return false
            votes[voter] = Vote.For(target)
            game.actionLog.add(MeetingActionElement.VoteFor(voter.player.uuid, target.uuid, mayorVote))
            mayEndVoting()
            return true
        }

        private fun mayEndVoting(second: Boolean = false) {
            val ignoreBots = second && AmongUsDebug.DebugValues.IGNORE_BOT_VOTES_ON_MEETING_END_CHECK.isEnabled()
            val end = game.players.all { !it.isAlive() || hasVoted(it) || (ignoreBots && it.isBot) }
            if (end) {
                endVoting()
                return
            }
            if (second) return
            if (AiService.isEnabled()) return
            val endByPlayer = game.players.all { !it.isAlive() || hasVoted(it) || it.isBot }
            if (endByPlayer) {
                for (auPlayer in game.players) {
                    if (auPlayer.isHuman) continue
                    if (!auPlayer.isAlive()) continue
                    if (hasVoted(auPlayer)) continue
                    val voteTargetController = auPlayer.controller.voteTargetController ?: continue
//                    if (voteTargetController.executesAtTheStartOfTheMeeting()) continue
                    when (val target = voteTargetController.getTarget()) {
                        is BotVoteTargetController.Target.Player -> voteFor(auPlayer, target.player)
                        BotVoteTargetController.Target.Skip -> voteSkip(auPlayer)
                        else -> {}
                    }
                }
                mayEndVoting(second = true)
            }
        }

        fun voteSkip(voter: AmongUsPlayer): Boolean {
            val mayorVote = voter.role.definition === MayorRole && hasVoted(voter)
            return voteSkip(voter, mayorVote)
        }

        fun voteSkip(voter: AmongUsPlayer, mayorVote: Boolean): Boolean {
            val voter = if (mayorVote) Voter.MayorVoter(voter) else Voter.NormalPlayer(voter)
            if (game.phase != GamePhase.VOTING || voter in votes) return false
            votes[voter] = Vote.Skip
            game.actionLog.add(MeetingActionElement.VoteSkip(voter.player.uuid, mayorVote))
            mayEndVoting()
            return true
        }

        fun hasVoted(player: AmongUsPlayer, mayorVote: Boolean = false): Boolean {
            val voter = if (mayorVote) Voter.MayorVoter(player) else Voter.NormalPlayer(player)
            return voter in votes
        }

        fun getVoteTarget(voter: AmongUsPlayer, mayorVote: Boolean = false): AmongUsPlayer? {
            val voter = if (mayorVote) Voter.MayorVoter(voter) else Voter.NormalPlayer(voter)
            return votes[voter]?.let { if (it is Vote.For) it.target else null }
        }

        private fun calculateVoteResult(): AmongUsPlayer? {
            val counts = mutableMapOf<AmongUsPlayer, Int>()
            var skipVotes = 0

            votes.values.forEach { vote ->
                when (vote) {
                    Vote.Skip -> skipVotes++
                    is Vote.For -> counts[vote.target] = (counts[vote.target] ?: 0) + 1
                }
            }

            val highest = counts.maxByOrNull { it.value } ?: return null
            if (highest.value <= skipVotes) return null
            val sameVotes = counts.values.count { it == highest.value }

            return if (sameVotes == 1) highest.key else null
        }

        private fun showVoteResult(player: AmongUsPlayer?) {
            val component = player?.let {
                textComponent {
                    translatable("meeting.result.ejected") {
                        args {
                            component("player") {
                                objectComponent {
                                    playerHead {
                                        id(it.uuid)
                                    }
                                }
                                space()
                                text(it.name)
                            }
                        }
                    }
                }
            } ?: Component.translatable("meeting.result.skip")

            game.sendTitle(TitlePart.TITLE, component)
            game.sendTitle(TitlePart.SUBTITLE, Component.empty())
        }

        private fun showVoteDetails() {
            if (!game.settings[SettingsKey.MEETING.SHOW_VOTES]) return

            val anonymous = game.settings[SettingsKey.MEETING.ANONYMOUS_VOTING]

            val playerVotes: MutableMap<AmongUsPlayer, MutableList<Voter>> = mutableMapOf()
            val skipVoters: MutableList<Voter> = mutableListOf()

            votes.entries.shuffled().forEach { [voter, vote] ->
                when (vote) {
                    Vote.Skip -> skipVoters.add(voter)
                    is Vote.For -> playerVotes
                        .getOrPut(vote.target) { mutableListOf() }
                        .add(voter)
                }
            }

            fun KComponentBuilder<*, *>.voterComponent(voter: Voter) {
                objectComponent {
                    when (voter) {
                        is Voter.MayorVoter -> {
                            sprite(Key.key("minecraft:map_decorations"), Key.key("target_x"))
                            hoverEvent(KHoverEventType.ShowText, textComponent(Locale.US) {
                                translatable("meeting.votes.mayor")
                            })
                        }

                        is Voter.NormalPlayer -> {
                            playerHead { id(voter.player.uuid) }
                            hoverEvent(KHoverEventType.ShowText, Component.text(voter.player.name))
                        }
                    }
                }
            }

            val sortedEntries = playerVotes.entries.sortedByDescending { it.value.size }

            val message = textComponent {
                repeat(3) { newLine() }
                translatable("meeting.votes.header")

                for ([target, voters] in sortedEntries) {
                    newLine()

                    objectComponent { playerHead { id(target.uuid) } }
                    space()
                    if (target == ejectedPlayer) text(target.name, NamedTextColor.RED)
                    else text(target.name)

                    translatable("meeting.votes.entry") {
                        args { numeric("count", voters.size) }
                    }

                    if (!anonymous && voters.isNotEmpty()) {
                        for (voter in voters) {
                            space()
                            voterComponent(voter)
                        }
                    }
                }

                if (skipVoters.isNotEmpty()) {
                    newLine()

                    objectComponent {
                        sprite(Key.key("minecraft:items"), Key.key("item/structure_void"))
                    }
                    space()

                    translatable("meeting.votes.skip") {
                        args { numeric("count", skipVoters.size) }
                    }

                    if (!anonymous) {
                        for (voter in skipVoters) {
                            space()
                            voterComponent(voter)
                        }
                    }
                }
            }
            game.sendChatMessage(message)
        }

        @NMS
        private fun startEjection(player: AmongUsPlayer?) {
            if (player == null || !player.isAlive()) {
                finishMeeting()
                return
            }

            val handle = (cameraAnchor as CraftEntity).handle

            game.players
                .filter { it != player }
                .forEach {
                    it.mannequinController.freeze()
                    if (it.isHuman) {
                        it.player?.visualFire = TriState.FALSE
                        it.player?.showEntity(AmongUs, cameraAnchor)
                        @Suppress("UsePropertyAccessSyntax")
                        (it.player as? CraftPlayer)?.handle?.setCamera(handle)
                    }
                }

            player.teleport(ejectionFallPoint)
            currentlyEjecting = true

            val statistics = player.humanOrNull?.statistics

            if (statistics != null) {
                statistics.ejected.increment()

                if (player.role.definition.team == Team.IMPOSTERS) {
                    statistics.ejectedCorrect.increment()
                } else {
                    statistics.ejectedWrong.increment()
                }

                statistics.ejectedAs[player.role.definition]?.increment()
            }

            Bukkit.getScheduler().runTaskLater(AmongUs, { ->
                if (currentlyEjecting) finishMeeting(true)
            }, 200L)
        }

        fun onDeath(event: PlayerDeathEvent) {
            val dead = PlayerManager.getPlayer(event.player) ?: return
            if (dead != ejectedPlayer) return

            event.showDeathMessages = false
            event.isCancelled = true
            val player = dead.player
            if (player != null) {
                player.health = 20.0
                player.fireTicks = 0
                player.visualFire = TriState.FALSE
                respawnLocation?.let { player.teleport(it) }
            }

            Bukkit.getScheduler().runTaskLater(AmongUs, { ->
                if (currentlyEjecting) finishMeeting(true)
            }, 40L)
        }

        fun openVoteInventory(player: HumanAmongUsPlayer) {
            if (hasVoted(player) && player.role.definition !== MayorRole || hasVoted(player, true)) {
                voteInventories.remove(player)
                return
            }
            val mayorVoting = player.role.definition === MayorRole && hasVoted(player, false)
            val view = STONECUTTER.builder()
                .title(Component.translatable("meeting.voting.title" + if (mayorVoting) ".mayor" else ""))
                .build(player.player ?: return)

            val item = ItemStack(Material.BARRIER).apply {
                setData(
                    DataComponentTypes.ITEM_NAME,
                    textComponent(player.locale) {
                        translatable("meeting.voting.close")
                    }
                )
                editPersistentDataContainer {
                    it.set(VOTING_KEY, PersistentDataType.STRING, "close")
                }
            }
            item.markWithGame()
            voteInventories[player] = view
            view.topInventory.setItem(0, item)
            view.open()
            view.topInventory.setItem(0, item)
        }

        fun timeLeft(): Duration? = timer?.remaining()

        fun tick() {
            val timer = timer ?: return

            val remaining = timer.remaining().inWholeMilliseconds
            val total = timer.startDuration().inWholeMilliseconds

            when (game.phase) {
                GamePhase.DISCUSSION -> updateBossBar("meeting.bossbar.discussion", remaining, total)
                GamePhase.VOTING -> updateBossBar("meeting.bossbar.voting", remaining, total)
                else -> {}
            }

            if (!timer.isFinished()) return

            when (game.phase) {
                GamePhase.DISCUSSION -> startVoting()
                GamePhase.VOTING -> endVoting()
                else -> {}
            }
        }

        private fun updateBossBar(key: String, time: Long, total: Long) {
            bossBar.name(textComponent {
                translatable(key) {
                    args { numeric("time", (time / 1000).toInt()) }
                }
            })
            bossBar.progress(time / total.toFloat())
        }

        @NMS
        private fun finishMeeting(hasEjected: Boolean = false) {
            game.sabotageManager.currentSabotage()?.resume()

            currentlyEjecting = false

            disableEventHandler = true
            val ejectedPlayer = ejectedPlayer
            game.players.forEach { p ->

                if (hasEjected && p != ejectedPlayer) {
                    if (p.isHuman) {
                        (p.player as? CraftPlayer)?.handle?.setCamera(null)
                        p.player?.hideEntity(AmongUs, cameraAnchor)
                        p.mannequinController.getEntity()?.let { p.player?.teleport(it.location) }
                    }
                    p.mannequinController.unfreeze()
                }
                if (p.isHuman) {
                    val player = p.player
                    if (player != null) {
                        player.hideBossBar(bossBar)
                        player.fireTicks = 0
                        player.visualFire = TriState.NOT_SET
                    }
                }

                actionBar.remove()
                actionBarDead.remove()
            }
            disableEventHandler = false

            for (key in recipes.keys) {
                Bukkit.removeRecipe(key)
            }

            game.meetingAiService.clear()

            Bukkit.updateRecipes()

            ejectedPlayer?.let { player ->
                player.humanOrNull?.statistics?.timeUntilDead?.timerStop()
                player.humanOrNull?.statistics?.timeUntilVotedOut?.timerStop()
                respawnLocation?.let { loc -> player.humanOrNull?.player?.teleport(loc) }
                player.mannequinController.getEntity()?.let { mannequin ->
                    mannequin.fireTicks = 0
                }
                game.killManager.kill(player, DeadReason.Ejected, false)
            }

            recipes.clear()
            voteInventories.clear()

            meeting = null
            buttonCooldown.start()
            setPhase(GamePhase.RUNNING)
            AbilityManager.resetCooldownsAfterMeeting(game)
        }

        private fun setPhase(phase: GamePhase) {
            require(phase.isMeeting || phase == GamePhase.RUNNING) {
                "Invalid meeting phase: $phase"
            }
            if (game.phase != GamePhase.FINISHED) game.phase = phase
        }
    }

    companion object {
        private val recipeKeys: MutableSet<NamespacedKey> = mutableSetOf()
        private val ACTIONBAR_MEETING_CALLING = Component.translatable("meeting.actionbar.calling")
        private val ACTIONBAR_MEETING_DISCUSSING = Component.translatable("meeting.actionbar.discussing")
        private val ACTIONBAR_MEETING_VOTING = Component.translatable("meeting.actionbar.voting")
        private val ACTIONBAR_MEETING_VOTING_DEAD = Component.translatable("meeting.actionbar.voting.dead")
        private val ACTIONBAR_MEETING_ENDING = Component.translatable("meeting.actionbar.ending")
        private val ACTIONBAR_MEETING_ERROR = Component.text("<error>")

        internal fun dispose() {
            recipeKeys.forEach { Bukkit.removeRecipe(it) }
        }

        val VOTING_KEY = NamespacedKey(AmongUs, "meeting/voting")
    }

    sealed interface Voter {
        val player: AmongUsPlayer

        data class NormalPlayer(override val player: AmongUsPlayer) : Voter
        data class MayorVoter(override val player: AmongUsPlayer) : Voter
    }

    sealed interface Vote {
        data object Skip : Vote
        data class For(val target: AmongUsPlayer) : Vote
    }

    enum class MeetingReason(val calledTranslationKey: String) {
        BUTTON("meeting.called.subtitle.button"),
        BODY("meeting.called.subtitle.body")
    }
}