/*
 * Shared conventions for every Sentinel module: Java 21 toolchain,
 * strict compilation, formatting and the JUnit platform.
 */
plugins {
    `java-library`
    id("com.diffplug.spotless")
}

val libs = versionCatalogs.named("libs")

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = Charsets.UTF_8.name()
    // Java 17 is the floor: one jar runs on every server from 1.8 to the newest. Velocity raises it to 21.
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial", "-parameters"))
}

// Tests never ship and run on the build JDK, so they may use newer APIs.
tasks.named<JavaCompile>("compileTestJava") { options.release = 21 }

tasks.withType<Javadoc>().configureEach {
    options.encoding = Charsets.UTF_8.name()
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

dependencies {
    testImplementation(platform(libs.findLibrary("junit-bom").get()))
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testImplementation(libs.findLibrary("assertj").get())
    testRuntimeOnly(libs.findLibrary("junit-launcher").get())
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

spotless {
    java {
        palantirJavaFormat(libs.findVersion("palantir").get().requiredVersion)
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
        licenseHeader(
            """
            /*
             * Sentinel — modern antibot for Paper.
             * Copyright (C) ${'$'}YEAR mlekodev
             *
             * This program is free software: you can redistribute it and/or modify
             * it under the terms of the GNU General Public License as published by
             * the Free Software Foundation, either version 3 of the License, or
             * (at your option) any later version.
             *
             * This program is distributed in the hope that it will be useful,
             * but WITHOUT ANY WARRANTY; without even the implied warranty of
             * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
             * GNU General Public License for more details.
             *
             * You should have received a copy of the GNU General Public License
             * along with this program. If not, see <https://www.gnu.org/licenses/>.
             */
            """.trimIndent()
        )
    }
}
