dependencies {
  compileOnly(libs.purpur.api)
  compileOnly(libs.nuvotifier)
  compileOnly(libs.luckperms.api)
  compileOnly(project(":plugins:OyasaiEconomy"))
  compileOnly(project(":plugins:SocialLikes3"))
  implementation(libs.kotlin.stdlib)
  implementation(libs.gson)
  implementation(libs.discord.webhooks)
  implementation(libs.sqlite.jdbc)
  testImplementation(libs.purpur.api)
  testImplementation(libs.luckperms.api)
  testImplementation(project(":plugins:OyasaiEconomy"))
}
