plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)
    implementation(libs.anthropic.java)
    // Keep kotlin-reflect (used by the SDK through Jackson) on the same version as the Kotlin stdlib.
    implementation(libs.kotlin.reflect)
    testImplementation(libs.junit)
}

// Inputs for the shrunk-code check in CI (tools/r8-probe.sh): every runtime jar, plus the probe classes.
tasks.register<Sync>("probeInputs") {
    dependsOn(tasks.named("jar"), tasks.named("testClasses"))
    from(configurations.named("runtimeClasspath")) { into("libs") }
    from(tasks.named("jar")) { into("libs") }
    from(sourceSets["test"].output.classesDirs) {
        include("dev/autumn852/kit/core/probe/**")
        into("probe")
    }
    into(layout.buildDirectory.dir("probe"))
}
