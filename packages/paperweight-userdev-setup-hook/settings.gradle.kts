rootProject.name = "paperweight-userdev-setup-hook"

dependencyResolutionManagement {
  versionCatalogs { create("libs") { from(files("../../gradle/libs.versions.toml")) } }
}
