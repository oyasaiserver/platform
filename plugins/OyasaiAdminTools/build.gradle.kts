dependencies {
  compileOnly(libs.purpur.api)
  compileOnly(libs.fawe.bukkit)
  compileOnly(libs.luckperms.api)
  compileOnly(project(":plugins:OyasaiEconomy"))
  implementation(libs.inventoryframework)
  compileOnly(libs.sqlite.jdbc)
  testImplementation(libs.sqlite.jdbc)
  testImplementation(libs.purpur.api)
  testImplementation(project(":plugins:OyasaiEconomy"))
  testImplementation(libs.fawe.bukkit)
}

// Kotlin stdlib/reflection retain their names: relocating them breaks built-in type lookup.
tasks.shadowJar {
  listOf("org.jetbrains.annotations", "org.intellij.lang.annotations").forEach {
    relocate(it, "io.oyasai.oyasaiAdminTools.libs.$it")
  }
  filesMatching("META-INF/services/**") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
  filesMatching("META-INF/*.kotlin_module") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
  mergeServiceFiles()
  exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
}

tasks.test { dependsOn(tasks.shadowJar) }

tasks.test { dependsOn(":plugins:OyasaiEconomy:shadowJar") }
