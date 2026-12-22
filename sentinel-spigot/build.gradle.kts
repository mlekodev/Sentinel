import java.util.zip.ZipFile

plugins {
    id("sentinel.java-conventions")
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

description = "Sentinel plugin for Bukkit, Spigot and Paper 1.8.8+."

// The server APIs are published for newer JVMs than Sentinel's Java 17 bytecode; they are compile-only, so let
// Gradle resolve them anyway. Compatibility with old servers is enforced by what the code calls, not by this.
java { disableAutoTargetJvm() }

dependencies {
    implementation(project(":sentinel-common"))
    compileOnly(libs.spigot.api)
    // Spigot has neither SLF4J nor Adventure, and 1.8 ships a Gson too old for the shared code: bundle and
    // relocate all three, so every server runs the same copies.
    implementation(libs.slf4j.api)
    // Libraries that call LoggerFactory themselves need a provider; this one writes to the server's JUL logging.
    runtimeOnly(libs.slf4j.jdk14)
    implementation(libs.adventure.api)
    implementation(libs.adventure.minimessage)
    implementation(libs.adventure.platform.bukkit)
    implementation(libs.gson)
    // Provided by the server. Spigot 1.8.8 ships Netty 4.0, so only classes present in both 4.0 and 4.1 are used.
    compileOnly(libs.netty.transport)
    // Bundled and relocated, so server owners do not install PacketEvents themselves.
    implementation(libs.packetevents.spigot)
    implementation(libs.bstats.bukkit)
}

tasks {
    shadowJar {
        archiveBaseName = "Sentinel-Spigot"
        archiveClassifier = ""
        val base = "io.github.mlekodev.sentinel.libs"
        relocate("org.spongepowered.configurate", "$base.configurate")
        relocate("org.yaml.snakeyaml", "$base.snakeyaml")
        relocate("org.bstats", "$base.bstats")
        relocate("io.leangen.geantyref", "$base.geantyref")
        relocate("net.kyori", "$base.kyori")
        relocate("org.slf4j", "$base.slf4j")
        relocate("com.google.gson", "$base.gson")
        relocate("com.github.retrooper.packetevents", "$base.packetevents.api")
        relocate("io.github.retrooper.packetevents", "$base.packetevents.impl")
        dependencies {
            exclude(dependency("io.netty:.*:.*")) // Provided by the server.
            exclude(dependency("org.jspecify:.*:.*"))
        }
        // INCLUDE lets the service-file transformer see every duplicate before merging.
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        // PacketEvents ships its own plugin.yml; keep only Sentinel's, which is copied first. Without this the
        // server may read PacketEvents' descriptor and fail to load the jar.
        transform(com.github.jengelman.gradle.plugins.shadow.transformers.PreserveFirstFoundResourceTransformer::class.java) {
            resources.add("plugin.yml")
            // Two bundled libraries ship this file; Paper 1.20.5+ refuses jars with duplicate entries.
            resources.add("META-INF/LICENSE.txt")
        }
        mergeServiceFiles()
    }
    // Paper's plugin remapper rejects jars with duplicate entries; fail the build instead of shipping one.
    val checkJar by registering {
        dependsOn(shadowJar)
        val jar = shadowJar.flatMap { it.archiveFile }
        inputs.file(jar)
        doLast {
            ZipFile(jar.get().asFile).use { zip ->
                val duplicates = zip.entries().asSequence().map { it.name }.groupingBy { it }.eachCount()
                    .filterValues { it > 1 }.keys
                check(duplicates.isEmpty()) { "Duplicate entries in ${jar.get().asFile.name}: $duplicates" }
            }
        }
    }
    assemble { dependsOn(shadowJar) }
    check { dependsOn(checkJar) }
    jar { archiveClassifier = "plain" }
    runServer {
        minecraftVersion("1.20.6")
        downloadPlugins {
            // Lets newer clients (for example 1.21.4) join the 1.20.6 test server.
            hangar("ViaVersion", libs.versions.viaversion.get())
        }
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
}
