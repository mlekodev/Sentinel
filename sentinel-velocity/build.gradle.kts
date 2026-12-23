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
    // Bundled and relocated, so proxy owners install only Sentinel. New Minecraft versions need a newer
    // PacketEvents version here; Adventure, Gson, Netty and SLF4J come from the proxy.
    implementation(libs.packetevents.velocity)
    testImplementation(libs.adventure.api) // The proxy provides it at runtime; PacketEvents classes need it to load.
}

tasks {
    // Velocity 3.5 itself needs Java 21.
    withType<JavaCompile>().configureEach { options.release = 21 }
    shadowJar {
        archiveBaseName = "Sentinel-Velocity"
        archiveClassifier = ""
        val base = "io.github.mlekodev.sentinel.libs"
        relocate("org.spongepowered.configurate", "$base.configurate")
        relocate("org.yaml.snakeyaml", "$base.snakeyaml")
        relocate("io.leangen.geantyref", "$base.geantyref")
        relocate("net.kyori.option", "$base.option")
        relocate("com.github.retrooper.packetevents", "$base.packetevents.api")
        relocate("io.github.retrooper.packetevents", "$base.packetevents.impl")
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
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("velocity-plugin.json") { expand(props) }
    }
}
