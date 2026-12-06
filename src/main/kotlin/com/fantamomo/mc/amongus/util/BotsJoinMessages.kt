package com.fantamomo.mc.amongus.util

import com.fantamomo.mc.amongus.player.BotAmongUsPlayer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object BotsJoinMessages {
    private val logger: Logger = LoggerFactory.getLogger(BotsJoinMessages::class.java)

    private val messages: List<String>

    init {
        val url = this::class.java.classLoader.getResource("util/bots-join-messages.txt")
        var messages: List<String> = listOf()
        if (url != null) {
            try {
                val connection = url.openConnection()
                connection.setUseCaches(false)
                val stream = connection.getInputStream()
                messages = stream?.use { input ->
                    input.bufferedReader()
                        .readLines()
                        .filter {
                            it.isNotBlank() && it.length != 37
                        }
                } ?: listOf()
            } catch (e: Exception) {
                logger.warn("Failed to load bots-join-messages.txt", e)
            }
        }
        if (messages.isEmpty()) {
            logger.warn("No bots join messages found, please report this to the plugin author")
        }
        this.messages = messages
    }

    fun getRandomMessage(bot: BotAmongUsPlayer): String {
        val message = messages.randomOrNull() ?: return "My name is ${bot.name}!"
        return message
            .replace("<name>", bot.name)
            .replace("<color>", bot.color.toString().lowercase())
            .replace("<code>", bot.game.code)
            .replace("<players>", bot.game.players.size.toString())
    }
}