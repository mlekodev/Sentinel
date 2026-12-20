plugins {
    id("sentinel.java-conventions")
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

description = "Sentinel plugin for Paper 1.20.6+."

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
    implementation(libs.packetevents.spigot)
    implementation(libs.hikaricp)
    implementation(libs.bstats.bukkit)
    // SQLite ships with Paper; MySQL/MariaDB drivers are loaded by the operator.
    compileOnly(libs.sqlite.jdbc)
}

tasks {
    shadowJar {
        archiveBaseName = "Sentinel"
        archiveClassifier = ""
        val base = "io.github.mlekodev.sentinel.libs"
        relocate("com.github.retrooper.packetevents", "$base.packetevents.api")
        relocate("io.github.retrooper.packetevents", "$base.packetevents.impl")
        relocate("org.spongepowered.configurate", "$base.configurate")
        relocate("org.yaml.snakeyaml", "$base.snakeyaml")
        relocate("com.zaxxer.hikari", "$base.hikari")
        relocate("org.bstats", "$base.bstats")
        relocate("io.leangen.geantyref", "$base.geantyref")
        relocate("net.kyori.option", "$base.option")
        // packetevents-spigot ships its own standalone-plugin descriptor; Sentinel embeds the library.
        exclude("plugin.yml")
        // Provided by Paper; bundling a second copy breaks class loading across plugin boundaries.
        dependencies {
            exclude(dependency("net.kyori:adventure-.*:.*"))
            exclude(dependency("net.kyori:examination-.*:.*"))
            exclude(dependency("org.slf4j:.*:.*"))
            exclude(dependency("org.jspecify:.*:.*"))
        }
        // INCLUDE lets the service-file transformer see every duplicate before merging.
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        mergeServiceFiles()
    }
    assemble { dependsOn(shadowJar) }
    jar { archiveClassifier = "plain" }
    runServer { minecraftVersion("1.20.6") }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("paper-plugin.yml") { expand(props) }
    }
}
