package com.fantamomo.mc.amongus.util.config

/** Base class of the exceptions thrown when reading a [ConfigValue]. */
sealed class ConfigException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/** A value without default that is not nullable is missing in the config. */
class MissingConfigValueException(val path: String, expected: String) :
    ConfigException("Missing required config value '$path' (expected $expected)")

/** A value without default that is not nullable is invalid in the config. */
class InvalidConfigValueException(val path: String, reason: String, cause: Throwable? = null) :
    ConfigException("Invalid config value '$path': $reason", cause)
