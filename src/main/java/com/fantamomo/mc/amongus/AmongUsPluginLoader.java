
package com.fantamomo.mc.amongus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.util.HashMap;
import java.util.Locale;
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
@SuppressWarnings(
        {"UnstableApiUsage",
                "unused"} // this class is directly initialized by the Paper PluginManager
)
public class AmongUsPluginLoader implements PluginLoader {

    private static final String DEPENDENCIES_FILE = "dependencies.json";
    private static final String MANIFEST_FILE = "META-INF/MANIFEST.MF";
    private static final String JAR_TYPE_ATTRIBUTE = "Jar-Type";

    @Override
    public void classloader(@NonNull PluginClasspathBuilder classpathBuilder) {
        ComponentLogger logger = classpathBuilder.getContext().getLogger();
        String jarType = getJarType(logger);

        switch (jarType) {
            case "standalone" -> {
                return;
            }
            case "thin" -> {
                logger.warn("Detected thin jar. The plugin will not work.");
                logger.warn("Please use the lite or standalone jar.");
                return;
            }
            case "lite" -> logger.info("Detected lite jar, resolving dependencies");
            case "unknown" -> logger.warn("Could not determine jar type, resolving dependencies anyway");
            default -> logger.warn("Unknown jar type '{}', resolving dependencies anyway", jarType);
        }

        try {
            loadDependencies(classpathBuilder, logger);
        } catch (MalformedURLException e) {
            logger.error("Failed to resolve dependencies", e);
        }
    }

    private void loadDependencies(PluginClasspathBuilder classpathBuilder, ComponentLogger logger)
            throws MalformedURLException {

        JsonObject config = readDependencies(logger);
        if (config == null) {
            return;
        }

        JsonArray repositoriesConfig = config.getAsJsonArray("repositories");
        JsonArray dependenciesConfig = config.getAsJsonArray("dependencies");

        if (repositoriesConfig == null || dependenciesConfig == null) {
            logger.error("dependencies.json must contain 'repositories' and 'dependencies' arrays");
            return;
        }

        Map<String, MavenLibraryResolver> repositories = new HashMap<>();

        for (JsonElement element : repositoriesConfig) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                logger.warn("Skipping invalid repository entry: {}", element);
                continue;
            }

            String repositoryUrl = element.getAsString();
            URL url = URI.create(repositoryUrl).toURL();

            MavenLibraryResolver resolver = new MavenLibraryResolver();
            resolver.addRepository(new RemoteRepository.Builder(
                    url.getHost(),
                    "default",
                    // using the central maven repository to download the dependencies,
                    // would be a CDN which is against Terms of Service,
                    // so we replace it with a mirror
                    "repo.maven.apache.org".equals(url.getHost())
                            ? MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR
                            : repositoryUrl
            ).build());

            repositories.put(repositoryUrl, resolver);
        }

        for (JsonElement element : dependenciesConfig) {
            if (!element.isJsonObject()) {
                logger.warn("Skipping invalid dependency entry: {}", element);
                continue;
            }

            JsonObject dependency = element.getAsJsonObject();

            if (!dependency.has("group")
                    || !dependency.has("artifact")
                    || !dependency.has("version")
                    || !dependency.has("repository")) {
                logger.warn("Skipping incomplete dependency entry: {}", dependency);
                continue;
            }

            String groupId = dependency.get("group").getAsString();
            String artifactId = dependency.get("artifact").getAsString();
            String version = dependency.get("version").getAsString();

            JsonObject repository = dependency.getAsJsonObject("repository");
            if (repository == null || !repository.has("url")) {
                logger.warn("Skipping dependency with invalid repository: {}", dependency);
                continue;
            }

            String repositoryUrl = repository.get("url").getAsString();
            MavenLibraryResolver resolver = repositories.get(repositoryUrl);

            if (resolver == null) {
                logger.warn("No resolver found for repository '{}'", repositoryUrl);
                continue;
            }

            resolver.addDependency(new Dependency(
                    new DefaultArtifact(groupId + ":" + artifactId + ":" + version),
                    null
            ));
        }

        repositories.values().forEach(classpathBuilder::addLibrary);
    }

    private JsonObject readDependencies(ComponentLogger logger) {
        try {
            URL resource = getClass().getClassLoader().getResource(DEPENDENCIES_FILE);

            if (resource == null) {
                logger.error("Could not find {}", DEPENDENCIES_FILE);
                return null;
            }

            URLConnection connection = resource.openConnection();
            connection.setUseCaches(false);

            try (InputStream input = connection.getInputStream()) {
                JsonElement element = JsonParser.parseReader(new java.io.InputStreamReader(input));

                if (!element.isJsonObject()) {
                    logger.error("{} must contain a JSON object", DEPENDENCIES_FILE);
                    return null;
                }

                return element.getAsJsonObject();
            }
        } catch (IOException | RuntimeException e) {
            logger.error("Failed to load {}", DEPENDENCIES_FILE, e);
            return null;
        }
    }

    private String getJarType(ComponentLogger logger) {
        try {
            URL resource = getClass().getClassLoader().getResource(MANIFEST_FILE);

            if (resource == null) {
                logger.warn("Could not find {}", MANIFEST_FILE);
                return "unknown";
            }

            URLConnection connection = resource.openConnection();
            connection.setUseCaches(false);

            try (InputStream input = connection.getInputStream()) {
                Manifest manifest = new Manifest(input);
                String jarType = manifest.getMainAttributes().getValue(JAR_TYPE_ATTRIBUTE);

                return jarType == null
                        ? "unknown"
                        : jarType.toLowerCase(Locale.ROOT);
            }
        } catch (IOException e) {
            logger.error("Failed to read manifest", e);
            return "unknown";
        }
    }
}