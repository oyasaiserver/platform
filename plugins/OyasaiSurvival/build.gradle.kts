version = "1.0.0"

dependencies {
  compileOnly(libs.purpur.api)

  testImplementation(libs.purpur.api)
  testImplementation(libs.mockito.core)
  testImplementation(libs.junit.jupiter.params)
}

tasks.test { jvmArgs("-XX:+EnableDynamicAgentLoading") }

// Java-only plugin: keep the Kotlin Gradle plugin's default stdlib out of the shaded jar.
tasks.shadowJar {
  dependencies {
    exclude(dependency("org.jetbrains.kotlin:.*"))
    exclude(dependency("org.jetbrains:annotations"))
  }
}
