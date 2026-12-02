import io.papermc.paperweight.userdev.ReobfArtifactConfiguration

plugins {
    kotlin("jvm") version "2.5.0-Beta2"
    kotlin("plugin.serialization") version "2.5.0-Beta2"
    id("com.gradleup.shadow") version "9.6.1"
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

group = "com.fantamomo.mc"
version = "2.7-SNAPSHOT"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc-repo"
    }
    maven("https://repo.inventivetalent.org/repository/public/") {
        name = "inventive-repo"
    }
    maven("https://maven.maxhenkel.de/repository/public") {
        name = "maxhenkel-repo"
    }
    maven("https://api.modrinth.com/maven/") {
        name = "modrinth-repo"
    }
    github(repo = "brigadier-interception")
    github(repo = "kotlin-adventure")
    github(repo = "brigadier-kt")
}

fun RepositoryHandler.github(user: String = "Fantamomo", repo: String): MavenArtifactRepository = maven {
    url = uri("https://maven.pkg.github.com/$user/$repo")
    name = "GitHub $user/$repo"
    credentials {
        username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_USERNAME")
        password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
    }
}

// Dependencies that should be loaded dynamically by AmongUsPluginLoader
val dynamicallyLoaded = configurations.create("dynamicallyLoaded") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = true
}

dependencies {
    paperweight.paperDevBundle("26.3.build.+")

    implementation(kotlin("stdlib"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

    implementation("com.fantamomo.mc:kotlin-adventure:1.4-SNAPSHOT")
    implementation("com.fantamomo.mc:brigadier-kt:1.5-SNAPSHOT")
    implementation("com.fantamomo.mc:brigadier-interception:1.1-SNAPSHOT")

    implementation("org.mineskin:java-client:3.2.7")
    implementation("ai.koog:koog-agents-jvm:1.3.0")
    implementation("ai.koog:prompt-executor-openrouter-client:1.3.0")

    // this is the public api from https://maven.maxhenkel.de/repository/public
    compileOnly("de.maxhenkel.voicechat:voicechat-api:2.6.27")
    // this is the internal api from https://api.modrinth.com/maven/
    // we need this to access the interal classes and apis from the plugin
    compileOnly("maven.modrinth:simple-voice-chat:bukkit-2.6.27")

    testImplementation(kotlin("test"))

    kotlinCompilerPluginClasspath(project(":advancement-compiler-plugin"))
}

// Select dependencies that should be loaded dynamically.
configurations.named("implementation") {
    dependencies.forEach { dependency ->
        if (
            dependency.group == "org.jetbrains.kotlin" ||
            dependency.group == "org.jetbrains.kotlinx" ||
            dependency.group == "org.mineskin" ||
            dependency.group == "ai.koog"
        ) {
            dynamicallyLoaded.dependencies.add(dependency)
        }
    }
}

val targetJavaVersion = 25
kotlin {
    jvmToolchain(targetJavaVersion)
    compilerOptions {
        freeCompilerArgs = listOf("-opt-in=kotlin.uuid.ExperimentalUuidApi")
    }
}

paperweight.reobfArtifactConfiguration = ReobfArtifactConfiguration.MOJANG_PRODUCTION

val excludedFromShadow = listOf(
    "com.google.guava",
    "io.papermc.paper",
    "org.bukkit",
    "net.kyori",
    "com.mojang",
)

abstract class GitHashSource : ValueSource<String, ValueSourceParameters.None> {
    override fun obtain(): String =
        ProcessBuilder("git", "rev-parse", "HEAD")
            .start()
            .inputStream
            .bufferedReader()
            .readLine()
            ?.trim()
            ?: "unknown"
}

abstract class GitUnattachedSource : ValueSource<Boolean, ValueSourceParameters.None> {
    override fun obtain(): Boolean {
        val process = ProcessBuilder("git", "status", "--porcelain", "--untracked-files=no")
            .start()

        val output = process.inputStream
            .bufferedReader()
            .readLines()
            .filterNot {
                it.startsWith("?? ") || // skip untracked files
                        it == " M gradlew" || // ignore chmod changes on gradlew caused by GitHub Actions
                        it.isBlank() // ignore empty lines
            }

        return output.isNotEmpty()
    }
}

val gitHash: Provider<String> = providers.of(GitHashSource::class) {}
val gitUnattached: Provider<Boolean> = providers.of(GitUnattachedSource::class) {}

abstract class GenerateDependenciesJson : DefaultTask() {

    @get:Input
    abstract val coordinates: ListProperty<String>

    @get:Input
    abstract val repositories: ListProperty<String>

    @get:Input
    abstract val repositoryMapping: MapProperty<String, String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    private fun escapeJson(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")

    @TaskAction
    fun generate() {
        val dependencies = coordinates.get()
        val repositoryUrls = repositories.get()
        val mapping = repositoryMapping.get()

        val resolvedDependencies = dependencies.map { coordinate ->
            val parts = coordinate.split(":", limit = 3)

            if (parts.size != 3) {
                throw GradleException(
                    "Invalid dependency coordinate: $coordinate"
                )
            }

            val group = parts[0]
            val artifact = parts[1]
            val version = parts[2]

            // the most specific matching group prefix wins
            val repositoryUrl = mapping.entries
                .filter { (prefix, _) ->
                    prefix == "*" ||
                            group == prefix ||
                            group.startsWith("$prefix.")
                }
                .maxByOrNull { (prefix, _) -> prefix.length }
                ?.value
                ?: throw GradleException("No repository mapping found for $coordinate." +
                        " Add a mapping to dynamicRepositoryMapping.")

            Triple(group, artifact, version) to repositoryUrl
        }.sortedBy { (dependency, _) ->
            "${dependency.first}:${dependency.second}:${dependency.third}"
        }

        val json = buildString {
            appendLine("{")

            appendLine("""  "repositories": [""")
            repositoryUrls.forEachIndexed { index, repository ->
                appendLine(
                    "    \"${escapeJson(repository)}\"" +
                            if (index < repositoryUrls.lastIndex) "," else ""
                )
            }
            appendLine("  ],")

            appendLine("""  "dependencies": [""")
            resolvedDependencies.forEachIndexed { index, entry ->
                val (dependency, repositoryUrl) = entry
                val (group, artifact, version) = dependency

                appendLine("    {")
                appendLine("""      "group": "${escapeJson(group)}",""")
                appendLine("""      "artifact": "${escapeJson(artifact)}",""")
                appendLine("""      "version": "${escapeJson(version)}",""")
                appendLine("""      "repository": {""")
                appendLine(
                    "        \"url\": \"${escapeJson(repositoryUrl)}\""
                )
                appendLine("      }")
                append("    }")

                if (index < resolvedDependencies.lastIndex) {
                    append(",")
                }
                appendLine()
            }
            appendLine("  ]")
            appendLine("}")
        }

        outputFile.get().asFile.apply {
            parentFile.mkdirs()
            writeText(json, Charsets.UTF_8)
        }
    }
}

// resolve only dynamically loaded dependencies, including transitives
val dynamicDependencyCoordinates =
    dynamicallyLoaded.incoming.artifacts.resolvedArtifacts.map { artifacts ->
        artifacts.mapNotNull { artifact ->
            val component = artifact.id.componentIdentifier

            (component as? ModuleComponentIdentifier)?.let {
                "${it.group}:${it.module}:${it.version}"
            }
        }.distinct().sorted()
    }

// collect public Maven repositories, excluding private GitHub Packages
val publicRepositoryUrls = repositories
    .filterIsInstance<MavenArtifactRepository>()
    .mapNotNull { repository ->
        repository.url.toString()
            .takeUnless { it.contains("maven.pkg.github.com") }
    }

// repository mapping for dynamically loaded dependencies.
// More specific group prefixes override the "*" fallback.
val dynamicRepositoryMapping = mapOf(
    "org.mineskin" to
            "https://repo.inventivetalent.org/repository/public/",

    "*" to
            "https://repo.maven.apache.org/maven2/"
)

val generateDependenciesJson =
    tasks.register<GenerateDependenciesJson>("generateDependenciesJson") {
        description = "Generates a dependencies.json file for the plugin which is read by the plugin loader to load all dependencies."
        coordinates.set(dynamicDependencyCoordinates)
        repositories.set(publicRepositoryUrls)
        repositoryMapping.set(dynamicRepositoryMapping)

        outputFile.set(
            layout.buildDirectory.file(
                "generated/dependencies/dependencies.json"
            )
        )
    }

sourceSets {
    main {
        resources {
            srcDir(layout.buildDirectory.dir("generated/dependencies"))
        }
    }
}

tasks.processResources {
    dependsOn(generateDependenciesJson)
}

tasks.jar {
    archiveClassifier.set("thin")

    manifest {
        attributes(
            "Jar-Type" to "thin"
        )
    }
}

tasks.shadowJar {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
}

val liteJar = tasks.register<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("liteJar") {
    description = "Create the lite jar, with only the bare minimum dependencies"
    archiveClassifier.set("lite")

    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()

    from(sourceSets.main.get().output)
    configurations = listOf(project.configurations.runtimeClasspath.get())

    // dependencies loaded dynamically by AmongUsPluginLoader
    exclude("org/jetbrains/kotlin/**")
    exclude("org/jetbrains/kotlinx/**")
    exclude("org/mineskin/**")
    exclude("ai/koog/**")
    exclude("de/maxhenkel/**")

    // internal project dependencies are bundled directly
    dependencies {
        include(dependency("com.fantamomo.mc:.*"))
    }

    excludedFromShadow.forEach { group ->
        dependencies { exclude(dependency("$group:.*")) }
    }

    manifest {
        attributes(
            "Jar-Type" to "lite"
        )
    }
}

val standaloneJar = tasks.register<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("standaloneJar") {
    description = "Create the standalone jar, with all dependencies"
    archiveClassifier.set("standalone")

    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    exclude("de/maxhenkel/**")

    from(sourceSets.main.get().output)
    configurations = listOf(project.configurations.runtimeClasspath.get())

    manifest {
        attributes(
            "Jar-Type" to "standalone"
        )
    }
}

liteJar {
    dependsOn(tasks.classes)
}

standaloneJar {
    dependsOn(tasks.classes)
}

tasks {
    build {
        dependsOn(jar)
        dependsOn(liteJar)
        dependsOn(standaloneJar)
    }

    processResources {
        val gitHash = providers.of(GitHashSource::class) {}
        val gitUnattached = providers.of(GitUnattachedSource::class) {}
        val pluginVersion = version.toString()

        inputs.property("version", pluginVersion)
        inputs.property("githash", gitHash)
        inputs.property("unattached", gitUnattached)

        filteringCharset = "UTF-8"
        filesMatching("paper-plugin.yml") {
            expand(
                mapOf(
                    "version" to pluginVersion,
                    "githash" to gitHash.get(),
                    "unattached" to gitUnattached.get()
                )
            )
        }
    }
}
