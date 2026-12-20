plugins {
    id("sentinel.java-conventions")
}

description = "Platform-independent Sentinel core: scoring, network intelligence, captcha, detection."

dependencies {
    api(project(":sentinel-api"))
    implementation(libs.configurate.yaml)
}
