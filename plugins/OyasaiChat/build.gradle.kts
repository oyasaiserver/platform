dependencies {
  compileOnly(libs.sqlite.jdbc)
  testImplementation(libs.sqlite.jdbc)

  compileOnly(libs.purpur.api)
  compileOnly(libs.discordsrv)
  compileOnly(libs.velocity.api) { exclude(group = "net.kyori") }
  compileOnly(libs.luckperms.api)
}

// Tests exercise conversion and migration fixtures without contacting Google or starting Paper.
dependencies {
  testImplementation(libs.purpur.api)
  testImplementation(libs.luckperms.api)
}
