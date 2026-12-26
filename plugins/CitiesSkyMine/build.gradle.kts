dependencies {
  compileOnly(libs.purpur.api)
  testImplementation(libs.purpur.api)
  testImplementation(libs.mockito.core)
  compileOnly(libs.fawe.bukkit)
  compileOnly(libs.tab.api)
  implementation(libs.kotlin.stdlib)
}
