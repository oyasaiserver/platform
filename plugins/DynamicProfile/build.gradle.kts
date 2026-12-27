dependencies {
  compileOnly(libs.purpur.api)
  compileOnly(project(":plugins:OyasaiVotifier"))
  compileOnly(libs.luckperms.api)
  compileOnly(project(":plugins:OyasaiEconomy"))
  compileOnly(project(":plugins:SocialLikes3"))
  compileOnly(libs.sqlite.jdbc)
  testImplementation(libs.sqlite.jdbc)
  testImplementation(libs.purpur.api)
  testImplementation(libs.luckperms.api)
  testImplementation(project(":plugins:OyasaiEconomy"))
}

tasks.test { dependsOn(":plugins:OyasaiEconomy:shadowJar") }
