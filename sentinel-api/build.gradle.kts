plugins {
    id("sentinel.java-conventions")
}

description = "Public API for Sentinel: events, check and captcha SPIs."

dependencies {
    api(libs.jspecify)
}
