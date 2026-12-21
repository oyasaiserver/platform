dependencies {
  compileOnly(libs.purpur.api)
  compileOnly(libs.sqlite.jdbc)
  testImplementation(libs.sqlite.jdbc)
  compileOnly(libs.tab.api)
  testImplementation(libs.purpur.api)
  testImplementation(libs.junit.jupiter.params)
}
