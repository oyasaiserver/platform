plugins { alias(libs.plugins.paperweight.userdev) }

dependencies {
  paperweightDevelopmentBundle(libs.purpur.dev.bundle)
  compileOnly(libs.fawe.bukkit) { exclude(group = "at.yawk.lz4", module = "lz4-java") }
  testImplementation(libs.fawe.bukkit) { exclude(group = "at.yawk.lz4", module = "lz4-java") }
}
