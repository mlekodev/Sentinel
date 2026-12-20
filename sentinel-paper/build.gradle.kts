plugins {
    id("sentinel.java-conventions")
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

description = "Sentinel plugin for Paper 1.20.6+."

dependencies {
    implementation(project(":sentinel-common"))
    compileOnly(libs.paper.api)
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
