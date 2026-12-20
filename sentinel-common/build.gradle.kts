plugins {
    id("sentinel.java-conventions")
}

description = "Platform-independent Sentinel core: scoring, network intelligence, captcha, detection."

dependencies {
    api(project(":sentinel-api"))
    // Exposed: SentinelConfig carries Configurate annotations consumers compile against.
    api(libs.configurate.yaml)
}
