package com.fantamomo.mc.amongus;

import com.google.gson.*;
import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.Manifest;

/**
 * PluginLoader implementation used by the Among Us plugin to dynamically resolve and load
 * external dependencies at runtime.
 * <p>
 * This class is required to be written in Java because the Kotlin runtime is not yet available
 * on the classpath when the loader itself is initialized.
 * <p>
 * Instead of shading all dependencies into a single fat jar, this loader uses Paper's
 * {@link MavenLibraryResolver} to fetch and attach only the required libraries during plugin
 * startup. This helps keep the final plugin jar lightweight and modular.
 * <p>
 * Dependencies are resolved from Maven Central and additional configured repositories,
 * and then added to the plugin classpath via the {@link PluginClasspathBuilder}.
 *
 * @author Fantamomo
 * @version 2.0
 */
@SuppressWarnings("UnstableApiUsage")
public class AmongUsPluginLoader implements PluginLoader {

    @Override
    public void classloader(@NonNull PluginClasspathBuilder classpathBuilder) {
        ComponentLogger logger = classpathBuilder.getContext().getLogger();
        String jarType = getJarType(logger);
        switch (jarType) {
            case "standalone":
                return;
            case "thin":
                logger.warn("Detected thin jar, the plugin will not work");
                logger.warn("Please switch to the lite or standalone jar types");
                logger.warn("The plugin will throw an exception");
                return;
            case "unknown":
                logger.warn("Could not determine jar type, proceeding with dependency resolution");
                break;
            case "lite":
                logger.info("Detected lite jar, proceeding with dependency resolution");
                break;
            default:
                logger.warn("Unknown jar type: {}, proceeding with dependency resolution", jarType);
                break;
        }

        try {
            addDependencies(classpathBuilder, logger);
        } catch (MalformedURLException e) {
            logger.error("Failed to resolve dependencies", e);
        }

//        MavenLibraryResolver centralResolver = new MavenLibraryResolver();
//
//        centralResolver.addRepository(
//                new RemoteRepository.Builder(
//                        "central",
//                        "default",
//                        MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR
//                ).build()
//        );
//
//        centralResolver.addDependency(new Dependency(new DefaultArtifact("org.jetbrains.kotlin:kotlin-stdlib:2.5.0-Beta2"), null));
//        centralResolver.addDependency(new Dependency(new DefaultArtifact("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0"), null));
//        centralResolver.addDependency(new Dependency(new DefaultArtifact("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0"), null));
//        centralResolver.addDependency(new Dependency(new DefaultArtifact("ai.koog:koog-agents-jvm:1.3.0"), null));
//        centralResolver.addDependency(new Dependency(new DefaultArtifact("ai.koog:prompt-executor-openrouter-client-jvm:1.3.0"), null));
//
//        MavenLibraryResolver inventiveResolver = new MavenLibraryResolver();
//
//        inventiveResolver.addRepository(
//                new RemoteRepository.Builder(
//                        "inventive-repo",
//                        "default",
//                        "https://repo.inventivetalent.org/repository/public/"
//                ).build()
//        );
//
//        inventiveResolver.addDependency(
//                new Dependency(
//                        new DefaultArtifact("org.mineskin:java-client:3.2.7"),
//                        null
//                )
//        );
//
//        classpathBuilder.addLibrary(centralResolver);
//        classpathBuilder.addLibrary(inventiveResolver);
    }

    private void addDependencies(PluginClasspathBuilder classpathBuilder, ComponentLogger logger) throws MalformedURLException {
        JsonElement jsonElement = loadDependencies(logger);
        if (jsonElement == null) return;
        if (!jsonElement.isJsonObject()) {
            logger.error("dependencies.json is not a valid JSON object");
            return;
        }
        JsonObject jsonObject = jsonElement.getAsJsonObject();

        Map<String, MavenLibraryResolver> repositories = new HashMap<>();
        {
            JsonArray repositoriesArray = jsonObject.getAsJsonArray("repositories");
            for (JsonElement repositoryElement : repositoriesArray) {
                JsonPrimitive repositoryUrl = repositoryElement.getAsJsonPrimitive();
                if (repositoryUrl.isString()) {
                    String asString = repositoryUrl.getAsString();
                    MavenLibraryResolver value = new MavenLibraryResolver();
                    repositories.put(asString, value);
                    URL url = new URL(asString);
                    value.addRepository(new RemoteRepository.Builder(
                            url.getHost(),
                            "default",
                            url.getHost().equals("repo.maven.apache.org") ? MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR : asString
                    ).build());
                }
            }
        }
        JsonArray dependenciesArray = jsonObject.getAsJsonArray("dependencies");
        for (JsonElement dependencyElement : dependenciesArray) {
            JsonObject dependencyObject = dependencyElement.getAsJsonObject();
            String groupId = dependencyObject.get("group").getAsString();
            String artifactId = dependencyObject.get("artifact").getAsString();
            String version = dependencyObject.get("version").getAsString();
            JsonObject repositoryObject = dependencyObject.getAsJsonObject("repository");
            String repositoryUrl = repositoryObject.get("url").getAsString();
            MavenLibraryResolver resolver = repositories.get(repositoryUrl);
            if (resolver != null) {
                resolver.addDependency(new Dependency(
                        new DefaultArtifact(groupId + ":" + artifactId + ":" + version),
                        null
                ));
            }
        }

        for (MavenLibraryResolver resolver : repositories.values()) {
            classpathBuilder.addLibrary(resolver);
        }
    }

    private JsonElement loadDependencies(ComponentLogger logger) {
        JsonElement jsonElement = null;
        try {
            URL url = this.getClass().getClassLoader().getResource("dependencies.json");
            if (url != null) {
                URLConnection connection = url.openConnection();
                connection.setUseCaches(false);
                try (InputStream inputStream = connection.getInputStream()) {
                    jsonElement = JsonParser.parseReader(new InputStreamReader(inputStream));
                } catch (IOException e) {
                    logger.error("Failed to parse dependencies.json", e);
                }
            } else {
                logger.error("Failed to find dependencies.json");
            }
        } catch (IOException e) {
            logger.error("Failed to load dependencies", e);
        }
        return jsonElement;
    }

    private String getJarType(ComponentLogger logger) {
        Manifest manifest = null;
        try {
            URL url = this.getClass().getClassLoader().getResource("META-INF/MANIFEST.MF");
            if (url != null) {
                URLConnection connection = url.openConnection();
                connection.setUseCaches(false);
                try (InputStream inputStream = connection.getInputStream()) {
                    manifest = new Manifest(inputStream);
                }
            } else {
                logger.error("Failed to find META-INF/MANIFEST.MF");
            }
        } catch (IOException e) {
            logger.error("Failed to load manifest", e);
        }
        if (manifest == null) {
            return "unknown";
        }
        String value = manifest.getMainAttributes().getValue("Jar-Type");
        return value == null ? "unknown" : value.toLowerCase();
    }
}