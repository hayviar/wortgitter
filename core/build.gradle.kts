plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation(kotlin("test"))
}
tasks.test {
    useJUnitPlatform()
    inputs.dir(rootDir.resolve("content"))
    inputs.property("emulator", System.getenv("FIRESTORE_EMULATOR_HOST") ?: "")
    systemProperty("contentDir", rootDir.resolve("content").path)
}
