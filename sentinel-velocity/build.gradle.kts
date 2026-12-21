plugins {
    id("sentinel.java-conventions")
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.velocity)
}

description = "Sentinel plugin for Velocity 3.5+."

dependencies {
    implementation(project(":sentinel-common"))
    compileOnly(libs.velocity.api)
    compileOnly(libs.netty.transport) // Provided by the proxy.
    // Installed by the operator as its own plugin, like on Paper: it follows Velocity and Minecraft updates
    // on its own schedule, so new client versions only need a newer PacketEvents jar.
    compileOnly(libs.packetevents.api)
}

tasks {
    shadowJar {
        archiveBaseName = "Sentinel-Velocity"
        archiveClassifier = ""
        val base = "io.github.mlekodev.sentinel.libs"
        relocate("org.spongepowered.configurate", "$base.configurate")
        relocate("org.yaml.snakeyaml", "$base.snakeyaml")
        relocate("io.leangen.geantyref", "$base.geantyref")
        relocate("net.kyori.option", "$base.option")
        dependencies {
            // Provided by Velocity.
            exclude(dependency("io.netty:.*:.*"))
            exclude(dependency("org.slf4j:.*:.*"))
            exclude(dependency("org.jspecify:.*:.*"))
            exclude(dependency("net.kyori:adventure-.*:.*"))
            exclude(dependency("net.kyori:examination-.*:.*"))
            exclude(dependency("com.google.code.gson:.*:.*"))
        }
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        mergeServiceFiles()
    }
    assemble { dependsOn(shadowJar) }
    jar { archiveClassifier = "plain" }
    runVelocity {
        velocityVersion(libs.versions.velocity.get())
        downloadPlugins {
            modrinth("packetevents", libs.versions.packetevents.get() + "+velocity")
        }
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("velocity-plugin.json") { expand(props) }
    }
}
