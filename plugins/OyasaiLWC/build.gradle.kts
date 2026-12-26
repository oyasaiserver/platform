dependencies {
  compileOnly(libs.purpur.api)
  implementation(libs.kotlin.stdlib)

  testImplementation(libs.purpur.api)
  testImplementation(libs.mockito.core)
  testRuntimeOnly(libs.sqlite.jdbc)
}
