package com.fantamomo.mc.amongus.command.subcommands.admin.game

import com.fantamomo.mc.adventure.text.args
import com.fantamomo.mc.adventure.text.translatable
import com.fantamomo.mc.amongus.command.PaperCommand
import com.fantamomo.mc.amongus.command.Permissions
import com.fantamomo.mc.amongus.command.Permissions.required
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerArgumentType
import com.fantamomo.mc.amongus.command.arguments.AmongUsPlayerSelectorArgumentResolver
import com.fantamomo.mc.amongus.command.arguments.TaskIdArgumentType
import com.fantamomo.mc.amongus.command.sendMessage
import com.fantamomo.mc.amongus.languages.numeric
import com.fantamomo.mc.amongus.languages.string
import com.fantamomo.mc.amongus.task.Task
import com.fantamomo.mc.brigadier.*

internal fun PaperCommand.taskGameCommand() = literal("task") {
    Permissions.ADMIN_GAME_TASK.required()
    argument("players", AmongUsPlayerArgumentType.MANY) {
        literal("assign") {
            literalExecute("all") {
                val targetResolver =
                    arg<AmongUsPlayerSelectorArgumentResolver>("players")
                val targets = targetResolver.resolve(source)

                if (targets.isEmpty()) {
                    sendMessage {
                        translatable("command.error.admin.game.task.no_targets")
                    }
                    return@literalExecute 0
                }

                var success = 0
                for (auPlayer in targets) {
                    for (task in Task.tasks) {
                        auPlayer.game.taskManager.assignTask(auPlayer, task)
                        success++
                    }
                }

                if (success == 0) {
                    sendMessage {
                        translatable("command.error.admin.game.task.assign.all.failed") {
                            args {
                                numeric("targets", targets.size)
                            }
                        }
                    }
                    return@literalExecute 0
                }

                sendMessage {
                    translatable("command.success.admin.game.task.assign.all") {
                        args {
                            numeric("targets", success)
                        }
                    }
                }
                SINGLE_SUCCESS
            }
            argument("task", TaskIdArgumentType) {
                val taskRef = argRef()
                execute {
                    val targetResolver =
                        arg<AmongUsPlayerSelectorArgumentResolver>("players")
                    val targets = targetResolver.resolve(source)
                    val task = taskRef.get()

                    if (targets.isEmpty()) {
                        sendMessage {
                            translatable("command.error.admin.game.task.no_targets")
                        }
                        return@execute 0
                    }

                    var success = 0
                    for (auPlayer in targets) {
                        auPlayer.game.taskManager.assignTask(auPlayer, task)
                        success++
                    }

                    if (success == 0) {
                        sendMessage {
                            translatable("command.error.admin.game.task.assign.failed") {
                                args {
                                    string("task", task.id)
                                    numeric("targets", targets.size)
                                }
                            }
                        }
                        return@execute 0
                    }

                    if (targets.size == 1) {
                        sendMessage {
                            translatable("command.success.admin.game.task.assign") {
                                args {
                                    string("task", task.id)
                                    string("player", targets.first().name)
                                }
                            }
                        }
                    } else {
                        sendMessage {
                            translatable("command.success.admin.game.task.assign.multiple") {
                                args {
                                    string("task", task.id)
                                    numeric("targets", success)
                                }
                            }
                        }
                    }
                    SINGLE_SUCCESS
                }
            }
        }
        literal("unassign") {
            literalExecute("all") {
                val targetResolver =
                    arg<AmongUsPlayerSelectorArgumentResolver>("players")
                val targets = targetResolver.resolve(source)

                if (targets.isEmpty()) {
                    sendMessage {
                        translatable("command.error.admin.game.task.no_targets")
                    }
                    return@literalExecute 0
                }

                var success = 0
                for (auPlayer in targets) {
                    val tasks = auPlayer.tasks.toList()
                    for (task in tasks) {
                        auPlayer.game.taskManager.unassignTask(auPlayer, task.task.task)
                        success++
                    }
                }

                if (success == 0) {
                    sendMessage {
                        translatable("command.error.admin.game.task.unassign.all.failed") {
                            args {
                                numeric("targets", targets.size)
                            }
                        }
                    }
                    return@literalExecute 0
                }

                sendMessage {
                    translatable("command.success.admin.game.task.unassign.all") {
                        args {
                            numeric("targets", success)
                        }
                    }
                }
                SINGLE_SUCCESS
            }
            argument("task", TaskIdArgumentType) {
                val taskRef = argRef()

                execute {
                    val targetResolver =
                        arg<AmongUsPlayerSelectorArgumentResolver>("players")
                    val targets = targetResolver.resolve(source)
                    val task = taskRef.get()

                    if (targets.isEmpty()) {
                        sendMessage {
                            translatable("command.error.admin.game.task.no_targets")
                        }
                        return@execute 0
                    }

                    var success = 0
                    for (auPlayer in targets) {
                        auPlayer.game.taskManager.unassignTask(auPlayer, task)
                        success++
                    }

                    if (success == 0) {
                        sendMessage {
                            translatable("command.error.admin.game.task.unassign.failed") {
                                args {
                                    string("task", task.id)
                                    numeric("targets", targets.size)
                                }
                            }
                        }
                        return@execute 0
                    }

                    sendMessage {
                        translatable("command.success.admin.game.task.unassign") {
                            args {
                                string("task", task.id)
                                numeric("target", success)
                            }
                        }
                    }
                    SINGLE_SUCCESS
                }
                suggests {
                    val targetResolver =
                        context.arg<AmongUsPlayerSelectorArgumentResolver>("players")
                    val targets = targetResolver.resolve(context.source)

                    val input = builder.remaining

                    targets
                        .asSequence()
                        .flatMap { it.tasks }
                        .map { it.task.task.id }
                        .filter { it.startsWith(input, ignoreCase = true) }
                        .toSet()
                        .forEach(::suggest)
                }
            }
        }
        literal("complete") {
            literalExecute("all") {
                val targetResolver =
                    arg<AmongUsPlayerSelectorArgumentResolver>("players")
                val targets = targetResolver.resolve(source)

                if (targets.isEmpty()) {
                    sendMessage {
                        translatable("command.error.admin.game.task.no_targets")
                    }
                    return@literalExecute 0
                }

                var success = 0
                for (auPlayer in targets) {
                    auPlayer.tasks.forEach {
                        if (it.completed) return@forEach
                        auPlayer.game.taskManager.completeTask(it.task, modifyStatistics = false)
                        success++
                    }
                }

                if (success == 0) {
                    sendMessage {
                        translatable("command.error.admin.game.task.complete.all.failed") {
                            args {
                                numeric("targets", targets.size)
                            }
                        }
                    }
                    return@literalExecute 0
                }

                sendMessage {
                    translatable("command.success.admin.game.task.complete.all")
                }
                SINGLE_SUCCESS
            }
            argument("task", TaskIdArgumentType) {
                val taskRef = argRef()
                execute {
                    val targetResolver =
                        arg<AmongUsPlayerSelectorArgumentResolver>("players")
                    val targets = targetResolver.resolve(source)
                    val task = taskRef.get()

                    var success = 0
                    for (auPlayer in targets) {
                        auPlayer.tasks.forEach {
                            if (it.task.task != task) return@forEach
                            auPlayer.game.taskManager.completeTask(it.task, modifyStatistics = false)
                        }
                        success++
                    }

                    if (success == 0) {
                        sendMessage {
                            translatable("command.error.admin.game.task.complete.failed") {
                                args {
                                    string("task", task.id)
                                    numeric("targets", targets.size)
                                }
                            }
                        }
                        return@execute 0
                    }

                    sendMessage {
                        translatable("command.success.admin.game.task.complete") {
                            args {
                                string("task", task.id)
                                numeric("targets", success)
                            }
                        }
                    }
                    SINGLE_SUCCESS
                }
                suggests {
                    val targetResolver =
                        context.arg<AmongUsPlayerSelectorArgumentResolver>("players")
                    val targets = targetResolver.resolve(context.source)

                    val input = builder.remaining

                    targets
                        .asSequence()
                        .flatMap { it.tasks }
                        .filter { !it.completed }
                        .map { it.task.task.id }
                        .filter { it.startsWith(input, ignoreCase = true) }
                        .toSet()
                        .forEach(::suggest)
                }
            }
        }
    }
}
