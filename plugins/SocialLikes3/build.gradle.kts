plugins { alias(libs.plugins.paperweight.userdev) }

tasks.processResources { from("sldata-stats2-text.md") }

dependencies {
  paperweightDevelopmentBundle(libs.purpur.dev.bundle)
  compileOnly(libs.luckperms.api)
  compileOnly(project(":plugins:OyasaiEconomy"))
  // Paper provides Adventure at runtime. FAWE's compile-time Adventure 5.x must not override
  // Paper's 4.x API, otherwise builder return types are linked against incompatible descriptors.
  compileOnly(libs.fawe.bukkit) { exclude(group = "net.kyori") }
  implementation(libs.inventoryframework)
  compileOnly(libs.sqlite.jdbc)
  testImplementation(libs.sqlite.jdbc)

  testImplementation(libs.purpur.api)
  testImplementation(project(":plugins:OyasaiEconomy"))
}

tasks.test { dependsOn(":plugins:OyasaiEconomy:shadowJar") }
