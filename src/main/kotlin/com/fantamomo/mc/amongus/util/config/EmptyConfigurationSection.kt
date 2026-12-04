package com.fantamomo.mc.amongus.util.config

import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.OfflinePlayer
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.serialization.ConfigurationSerializable
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

object EmptyConfigurationSection : ConfigurationSection {
    override fun getKeys(deep: Boolean) = emptySet<String>()

    override fun getValues(deep: Boolean) = emptyMap<String, Any>()

    override fun contains(path: String) = false

    override fun contains(path: String, ignoreDefault: Boolean) = false

    override fun isSet(path: String) = false

    override fun getCurrentPath() = null

    override fun getName() = "EmptyConfigurationSection"

    override fun getRoot() = null

    override fun getParent() = null

    override fun get(path: String) = null

    override fun get(path: String, def: Any?) = def

    override fun set(path: String, value: Any?) {}

    override fun createSection(path: String) = EmptyConfigurationSection

    override fun createSection(
        path: String,
        map: Map<*, *>
    ) = EmptyConfigurationSection

    override fun getString(path: String) = null

    override fun getString(path: String, def: String?) = def

    override fun isString(path: String) = false

    override fun getInt(path: String) = 0

    override fun getInt(path: String, def: Int) = def

    override fun isInt(path: String) = false

    override fun getBoolean(path: String) = false

    override fun getBoolean(path: String, def: Boolean) = def

    override fun isBoolean(path: String) = false

    override fun getDouble(path: String) = 0.0

    override fun getDouble(path: String, def: Double) = def

    override fun isDouble(path: String) = false

    override fun getLong(path: String) = 0L

    override fun getLong(path: String, def: Long) = def

    override fun isLong(path: String) = false

    override fun getList(path: String): List<*>? = null

    override fun getList(path: String, def: List<*>?) = def

    override fun isList(path: String) = false

    override fun getStringList(path: String) = emptyList<String>()

    override fun getIntegerList(path: String) = emptyList<Int>()

    override fun getBooleanList(path: String) = emptyList<Boolean>()

    override fun getDoubleList(path: String) = emptyList<Double>()

    override fun getFloatList(path: String) = emptyList<Float>()

    override fun getLongList(path: String) = emptyList<Long>()

    override fun getByteList(path: String) = emptyList<Byte>()

    override fun getCharacterList(path: String) = emptyList<Char>()

    override fun getShortList(path: String) = emptyList<Short>()

    override fun getMapList(path: String) = emptyList<Map<*, *>>()

    override fun <T : Any?> getObject(path: String, clazz: Class<T?>) = null

    override fun <T : Any?> getObject(path: String, clazz: Class<T?>, def: T?) = def

    override fun <T : ConfigurationSerializable?> getSerializable(
        path: String,
        clazz: Class<T?>
    ): T? = null

    override fun <T : ConfigurationSerializable?> getSerializable(
        path: String,
        clazz: Class<T?>,
        def: T?
    ): T? = def

    override fun getVector(path: String) = null

    override fun getVector(path: String, def: Vector?) = def

    override fun isVector(path: String) = false

    override fun getOfflinePlayer(path: String) = null

    override fun getOfflinePlayer(path: String, def: OfflinePlayer?) = def

    override fun isOfflinePlayer(path: String) = false

    override fun getItemStack(path: String) = null

    override fun getItemStack(
        path: String,
        def: ItemStack?
    ): ItemStack? = def

    override fun isItemStack(path: String) = false

    override fun getColor(path: String) = null

    override fun getColor(path: String, def: Color?) = def

    override fun isColor(path: String) = false

    override fun getLocation(path: String) = null

    override fun getLocation(path: String, def: Location?) = def

    override fun isLocation(path: String) = false

    override fun getConfigurationSection(path: String) = null

    override fun isConfigurationSection(path: String) = false

    override fun getDefaultSection() = null

    override fun addDefault(path: String, value: Any?) {}

    override fun getComments(path: String) = emptyList<String?>()

    override fun getInlineComments(path: String) = emptyList<String?>()

    override fun setComments(path: String, comments: List<String?>?) {}

    override fun setInlineComments(path: String, comments: List<String?>?) {}
}