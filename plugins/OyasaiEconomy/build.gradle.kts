repositories { maven("https://jitpack.io") }

dependencies {
  compileOnly(libs.purpur.api)
  implementation(libs.kotlin.stdlib)
  implementation(libs.sqlite.jdbc)
  compileOnly(libs.tab.api)
  testImplementation(libs.purpur.api)
  testImplementation("org.junit.jupiter:junit-jupiter-params:5.11.4")
}
