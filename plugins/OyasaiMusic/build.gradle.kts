plugins { alias(libs.plugins.paperweight.userdev) }

dependencies {
  compileOnly(project(":plugins:OyasaiEconomy"))
  testImplementation(project(":plugins:OyasaiEconomy"))
  testImplementation(libs.mockito.core)
  paperweightDevelopmentBundle(libs.purpur.dev.bundle)

  implementation(libs.kotlin.stdlib)
  implementation(libs.sqlite.jdbc)

  compileOnly(libs.fawe.bukkit)
  compileOnly(libs.velocity.api) { exclude(group = "net.kyori") }
  compileOnly(libs.geyser.api)
}

tasks {
  shadowJar {
    minimize { exclude(dependency(libs.sqlite.jdbc.get())) }
    relocate("org.sqlite", "com.oyasai.music.libs.sqlite")
  }

  processResources {
    val properties = mapOf("version" to project.version.toString())
    filesNotMatching(listOf("**/*.bin", "**/sound-catalog*.json")) { expand(properties) }
  }
}

tasks.test { dependsOn(":plugins:OyasaiEconomy:shadowJar") }
