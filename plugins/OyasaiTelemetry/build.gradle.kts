version = "0.1.0"

dependencies {
  implementation(libs.kotlin.stdlib)
  implementation(libs.gson)
  implementation(libs.hikaricp)
  implementation(libs.mariadb.java.client)

  compileOnly(libs.purpur.api)
  compileOnly(libs.discordsrv)
  compileOnly(libs.floodgate.api)
  compileOnly(libs.velocity.api) { exclude(group = "net.kyori") }
}

dependencies {
  testImplementation(libs.purpur.api)
}
