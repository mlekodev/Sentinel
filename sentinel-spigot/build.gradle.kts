import java.io.DataOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

plugins {
    id("sentinel.java-conventions")
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

description = "Sentinel plugin for Bukkit, Spigot and Paper 1.8.8+."

// The server APIs are published for newer JVMs than Sentinel's Java 17 bytecode; they are compile-only, so let
// Gradle resolve them anyway. Compatibility with old servers is enforced by what the code calls, not by this.
java { disableAutoTargetJvm() }

val proguard by configurations.creating

dependencies {
    proguard(libs.proguard)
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
    implementation(libs.xz)
}

tasks {
    shadowJar {
        archiveBaseName = "Sentinel-Spigot"
        archiveClassifier = "full"
        val base = "io.github.mlekodev.sentinel.libs"
        relocate("org.spongepowered.configurate", "$base.configurate")
        relocate("org.yaml.snakeyaml", "$base.snakeyaml")
        relocate("org.bstats", "$base.bstats")
        relocate("io.leangen.geantyref", "$base.geantyref")
        relocate("net.kyori", "$base.kyori")
        relocate("org.tukaani.xz", "$base.xz")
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
    // PacketEvents' mapping files are nearly the same for every Minecraft version; packed together they take a
    // fraction of the space. PackedMappings reads them back.
    val packMappings by registering {
        val full = shadowJar.flatMap { it.archiveFile }
        val packed = layout.buildDirectory.dir("packed-mappings")
        inputs.file(full)
        outputs.dir(packed)
        doLast {
            ZipFile(full.get().asFile).use { zip ->
                // The big block files go last, so reading a small one never unpacks them.
                val entries = zip.entries().asSequence().filter { it.name.endsWith(".nbt") }
                    .sortedWith(compareBy({ "/block_state/" in it.name }, { it.name })).toList()
                check(entries.isNotEmpty()) { "No mapping files found" }
                val options = LZMA2Options(9).apply { dictSize = 8 shl 20 }
                val target = packed.get().file("mappings.xz").asFile
                DataOutputStream(XZOutputStream(target.outputStream().buffered(), options)).use { out ->
                    out.writeInt(entries.size)
                    for (entry in entries) {
                        val data = GZIPInputStream(zip.getInputStream(entry)).use { it.readBytes() }
                        out.writeUTF(entry.name)
                        out.writeInt(data.size)
                        out.write(data)
                    }
                }
            }
        }
    }
    // SpigotMC accepts at most 4 MB: drop the library classes Sentinel never reaches.
    val shrinkJar = register<JavaExec>("shrinkJar") {
        val full = shadowJar.flatMap { it.archiveFile }
        val rules = layout.projectDirectory.file("shrink.pro").asFile
        val small = layout.buildDirectory.file("libs/Sentinel-Spigot-${project.version}.jar")
        val libraries = files(configurations.compileClasspath).filter {
            it.name.startsWith("spigot-api") || it.name.startsWith("netty")
        }
        val jmods = javaLauncher.map { it.metadata.installationPath.dir("jmods").asFile }
        val packed = files(packMappings)
        inputs.files(full, rules, libraries, packed)
        outputs.file(small)
        classpath = files(proguard)
        mainClass = "proguard.ProGuard"
        argumentProviders.add(CommandLineArgumentProvider {
            val jdk = jmods.get().listFiles().orEmpty().filter { it.extension == "jmod" }
                .map { "${it.path}(!**.jar;!module-info.class)" }
            listOf("-injars", "${full.get().asFile.path}(!**.nbt,!META-INF/maven/**,!META-INF/versions/**)", "-injars", packed.singleFile.path, "-outjars", small.get().asFile.path) +
                (jdk + libraries.files.map { it.path }).flatMap { listOf("-libraryjars", it) } +
                "@${rules.path}"
        })
    }
    // Paper's plugin remapper rejects jars with duplicate entries; fail the build instead of shipping one.
    val checkJar by registering {
        dependsOn(shrinkJar)
        val jar = layout.buildDirectory.file("libs/Sentinel-Spigot-${project.version}.jar")
        inputs.file(jar)
        doLast {
            val size = jar.get().asFile.length()
            check(size <= 4_000_000) { "${jar.get().asFile.name} is $size bytes; SpigotMC accepts at most 4 MB" }
            ZipFile(jar.get().asFile).use { zip ->
                val duplicates = zip.entries().asSequence().map { it.name }.groupingBy { it }.eachCount()
                    .filterValues { it > 1 }.keys
                check(duplicates.isEmpty()) { "Duplicate entries in ${jar.get().asFile.name}: $duplicates" }
            }
        }
    }
    test {
        val packed = files(packMappings)
        inputs.files(packed)
        jvmArgumentProviders.add(CommandLineArgumentProvider {
            listOf("-Dsentinel.packed=${packed.singleFile.resolve("mappings.xz")}")
        })
    }
    assemble { dependsOn(shrinkJar) }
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
