plugins {
    id("sentinel.java-conventions")
}

description = "Platform-independent Sentinel core: scoring, network intelligence, captcha, detection."

dependencies {
    api(project(":sentinel-api"))
    // Exposed: SentinelConfig carries Configurate annotations consumers compile against.
    api(libs.configurate.yaml)
    // Provided by both Paper and Velocity at runtime, never shaded.
    compileOnlyApi(libs.adventure.api)
    compileOnlyApi(libs.adventure.minimessage)
    compileOnlyApi(libs.slf4j.api)
    compileOnlyApi(libs.gson)
    compileOnlyApi(libs.netty.transport)
    // Limbo checks speak PacketEvents; each platform jar bundles and relocates it together with this module.
    compileOnlyApi(libs.packetevents.api)
    testImplementation(libs.adventure.minimessage)
    testImplementation(libs.slf4j.api)
    testImplementation(libs.netty.transport)
}
