dependencies {
  compileOnly(libs.purpur.api)
  compileOnly(libs.luckperms.api)
  compileOnly(project(":plugins:OyasaiEconomy"))
  compileOnly(project(":plugins:DynamicProfile"))
  testImplementation(libs.purpur.api)
  testImplementation(libs.mockito.core)
  testImplementation(project(":plugins:OyasaiEconomy"))
}
