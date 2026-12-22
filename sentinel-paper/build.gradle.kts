plugins {
    id("sentinel.java-conventions")
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

description = "Sentinel plugin for Paper 1.20.6+."

// The server APIs are published for newer JVMs than Sentinel's Java 17 bytecode; they are compile-only, so let
// Gradle resolve them anyway. Compatibility with old servers is enforced by what the code calls, not by this.
java { disableAutoTargetJvm() }

// Signatures of Paper server classes that are not part of paper-api. Compile-only, never shipped.
val stubs: SourceSet by sourceSets.creating

dependencies {
    "stubsCompileOnly"(libs.paper.api)
    "stubsCompileOnly"(libs.netty.transport)
}

dependencies {
    implementation(project(":sentinel-common"))
    compileOnly(libs.paper.api)
    compileOnly(libs.netty.transport) // Provided by the server (Paper 1.20.6 ships 4.1.97).
    compileOnly(stubs.output)
    // Installed by the operator as its own plugin: Paper 1.20.6-1.21.3 ships an Adventure version
    // too old for an embedded PacketEvents, while the standalone jar brings what it needs.
    // Bundled and relocated, so server owners do not install PacketEvents themselves.
    implementation(libs.packetevents.spigot)
    implementation(libs.bstats.bukkit)
    // SQLite ships with Paper; MySQL/MariaDB drivers are loaded by the operator.
    compileOnly(libs.sqlite.jdbc)
}

tasks {
    shadowJar {
        archiveBaseName = "Sentinel-Paper"
        archiveClassifier = ""
        val base = "io.github.mlekodev.sentinel.libs"
        relocate("org.spongepowered.configurate", "$base.configurate")
        relocate("org.yaml.snakeyaml", "$base.snakeyaml")
        relocate("org.bstats", "$base.bstats")
        relocate("io.leangen.geantyref", "$base.geantyref")
        relocate("net.kyori.option", "$base.option")
        relocate("com.github.retrooper.packetevents", "$base.packetevents.api")
        relocate("io.github.retrooper.packetevents", "$base.packetevents.impl")
        // Adventure stays unrelocated, like in the official PacketEvents jar: Paper loads its own copy first, and
        // only classes newer than the server's (needed by PacketEvents) come from this jar.
        dependencies {
            exclude(dependency("io.netty:.*:.*")) // Provided by the server.
            exclude(dependency("org.slf4j:.*:.*"))
            exclude(dependency("org.jspecify:.*:.*"))
        }
        // INCLUDE lets the service-file transformer see every duplicate before merging.
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        mergeServiceFiles()
    }
    assemble { dependsOn(shadowJar) }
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
        filesMatching("paper-plugin.yml") { expand(props) }
    }
}
