package com.fantamomo.mc.amongus.data

import com.fantamomo.mc.amongus.util.config.*
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.After
import org.junit.BeforeClass
import org.yaml.snakeyaml.Yaml
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Keeps [AmongUsConfig] and the bundled `config.yml` in sync:
 *
 * - every value declared in [AmongUsConfig] exists in `config.yml`,
 * - every key in `config.yml` is declared in [AmongUsConfig],
 * - every value in `config.yml` is valid and equal to the default in the code,
 * - every value has a default, so a missing key never breaks the plugin,
 * - every default passes the value's own validation.
 */
class AmongUsConfigTest {

    @After
    fun resetConfig() = useConfig(EmptyConfigurationSection)

    @Test
    fun `every config value exists in config yml`() {
        val missing = allValues.map { it.path }.filterNot { it in yamlPaths }
        assertTrue(missing.isEmpty(), "Declared in AmongUsConfig but missing in config.yml:\n${missing.bulleted()}")
    }

    @Test
    fun `every key in config yml is a config value`() {
        val declaredValues = allValues.map { it.path }.toSet()
        val declaredSections = allSections.map { it.path }.toSet()
        val unknown = mutableListOf<String>()

        fun walk(prefix: String, map: Map<*, *>) {
            for ((key, value) in map) {
                val path = if (prefix.isEmpty()) key.toString() else "$prefix.$key"
                when {
                    path in declaredValues -> Unit
                    path in declaredSections && value is Map<*, *> -> walk(path, value)
                    // An empty section like `provider:` without children
                    path in declaredSections && value == null -> Unit
                    else -> unknown += path
                }
            }
        }
        walk("", rawYaml)

        assertTrue(unknown.isEmpty(), "Present in config.yml but not declared in AmongUsConfig:\n${unknown.bulleted()}")
    }

    @Test
    fun `values in config yml are valid and equal to the defaults`() {
        useConfig(bukkitYaml)
        val problems = mutableListOf<String>()

        for (value in allValues) {
            val raw = value.section.handle.get(value.key)
            if (raw == null) {
                // Empty in config.yml (e.g. `disabled:` with only comments), the default is used.
                if (!value.hasDefault && !value.isNullable) {
                    problems += "${value.path}: empty in config.yml, but has no default (would throw on read)"
                }
                continue
            }
            val decoded = try {
                @Suppress("UNCHECKED_CAST")
                (value.type as ConfigType<Any>).decode(raw)
            } catch (e: Exception) {
                problems += "${value.path}: config.yml value '$raw' is invalid: ${e.message}"
                continue
            }
            if (value.hasDefault && decoded != value.defaultValue) {
                problems += "${value.path}: config.yml has '$decoded', code default is '${value.defaultValue}'"
            }
        }

        assertTrue(problems.isEmpty(), "config.yml does not match AmongUsConfig:\n${problems.bulleted()}")
    }

    @Test
    fun `every config value has a default`() {
        val withoutDefault = allValues.filter { !it.hasDefault && !it.isNullable }.map { it.path }
        assertTrue(withoutDefault.isEmpty(), "Config values without default:\n${withoutDefault.bulleted()}")
    }

    @Test
    fun `empty config loads without errors`() {
        useConfig(EmptyConfigurationSection)
        val errors: List<ConfigException> = AmongUsConfig.preload()
        assertTrue(errors.isEmpty(), "Loading an empty config failed:\n${errors.map { it.message }.bulleted()}")
        for (value in allValues.filter { it.hasDefault }) {
            assertEquals(value.defaultValue, value.value, "${value.path} does not fall back to its default")
        }
    }

    @Test
    fun `defaults pass their own validation`() {
        val problems = mutableListOf<String>()
        for (value in allValues) {
            val default = value.defaultValue ?: continue
            @Suppress("UNCHECKED_CAST")
            val type = value.type as ConfigType<Any>
            val encoded = try {
                type.encode(default)
            } catch (_: UnsupportedOperationException) {
                continue // Mapped without reverse, cannot round trip. Covered by the config.yml test.
            }
            try {
                val decoded = type.decode(encoded)
                if (decoded != default) problems += "${value.path}: default '$default' round trips to '$decoded'"
            } catch (e: Exception) {
                problems += "${value.path}: default '$default' is invalid: ${e.message}"
            }
        }
        assertTrue(problems.isEmpty(), "Invalid defaults:\n${problems.bulleted()}")
    }

    companion object {
        private lateinit var rawYaml: Map<*, *>
        private lateinit var yamlPaths: Set<String>
        private lateinit var bukkitYaml: YamlConfiguration
        private lateinit var allSections: List<ConfigSection>
        private lateinit var allValues: List<ConfigValue<*>>

        @JvmStatic
        @BeforeClass
        fun setup() {
            useConfig(EmptyConfigurationSection)

            val text = AmongUsConfigTest::class.java.classLoader.getResource("config.yml")
                ?.readText()
                ?: fail("config.yml not found on the classpath")
            rawYaml = Yaml().load<Map<*, *>>(text) ?: emptyMap<Any, Any>()
            yamlPaths = buildSet { collectPaths("", rawYaml) }
            bukkitYaml = YamlConfiguration().apply { loadFromString(text) }

            // Nested objects register themselves lazily: load them all, also ones AmongUsConfig.init() does not touch.
            initNestedObjects(AmongUsConfig::class.java)
            allSections = collectSections(AmongUsConfig)
            allValues = allSections.flatMap { it.values }
            assertTrue(allValues.isNotEmpty(), "No config values found")
        }

        private fun useConfig(section: ConfigurationSection) {
            val field = AmongUsConfig::class.java.getDeclaredField("internalTestingConfigOverride")
            field.isAccessible = true
            field.set(AmongUsConfig, section)
            AmongUsConfig.reload()
        }

        private fun initNestedObjects(clazz: Class<*>) {
            for (nested in clazz.declaredClasses) {
                if (!ConfigSection::class.java.isAssignableFrom(nested)) continue
                runCatching { nested.getField("INSTANCE").get(null) }
                    .onFailure { throw AssertionError("Could not load config section ${nested.name}", it) }
                initNestedObjects(nested)
            }
        }

        private fun collectSections(section: ConfigSection): List<ConfigSection> =
            listOf(section) + section.children.flatMap(::collectSections)

        private fun MutableSet<String>.collectPaths(prefix: String, map: Map<*, *>) {
            for ((key, value) in map) {
                val path = if (prefix.isEmpty()) key.toString() else "$prefix.$key"
                add(path)
                if (value is Map<*, *>) collectPaths(path, value)
            }
        }

        private fun List<String?>.bulleted() = joinToString("\n") { "  - $it" }
    }
}
