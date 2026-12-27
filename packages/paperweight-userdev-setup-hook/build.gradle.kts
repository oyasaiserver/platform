plugins {
  java
  alias(libs.plugins.paperweight.userdev)
}

repositories {
  mavenCentral()
  maven("https://repo.purpurmc.org/snapshots")
  maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies { paperweightDevelopmentBundle(libs.purpur.dev.bundle) }
