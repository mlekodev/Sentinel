plugins {
    id("sentinel.java-conventions")
}

description = "Public API for Sentinel: events, check and captcha SPIs."

dependencies {
    compileOnlyApi(libs.paper.api)
    api(libs.jspecify)
}
