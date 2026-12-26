import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

apply(plugin = "com.diffplug.spotless")

tasks.register("fmt") { dependsOn("spotlessApply") }

configure<com.diffplug.gradle.spotless.SpotlessExtension> {
  // Enforced via treefmt
  isEnforceCheck = false
  kotlin {
    target("plugins/**/*.kt")
    ktfmt()
  }
  kotlinGradle {
    target("*.gradle.kts", "plugins/**/*.gradle.kts")
    ktfmt()
  }
}

tasks.register<JavaExec>("lock") {
  val gradle2nixHome = rootDir.resolve("packages/gradle-plugins/gen/gradle2nix")
  classpath = files(fileTree(gradle2nixHome.resolve("lib")) { include("*.jar") })
  mainClass = "org.nixos.gradle2nix.MainKt"
  jvmArgs("-Dorg.nixos.gradle2nix.share=${gradle2nixHome.resolve("share")}")
  args("--project", rootDir)
}

buildscript {
  dependencies {
    classpath(libs.kotlin.plugin)
    classpath(libs.shadow.plugin)
    classpath(libs.spotless.plugin)
  }

  repositories { mavenCentral() }
}

allprojects {
  repositories {
    maven(rootDir.resolve("packages/gradle-plugins/gen/ktfmt").toURI())
    mavenCentral()
    maven("https://nexus.frengor.com/repository/public/")
    maven("https://repo.purpurmc.org/snapshots") {
      content {
        excludeGroupByRegex("io.papermc.*")
        excludeGroupByRegex("org.geysermc.*")
      }
    }
    maven("https://repo.opencollab.dev/main/")
    maven("https://nexus.scarsz.me/content/groups/public/")
    maven("https://maven.enginehub.org/repo/")
    maven("https://repo.papermc.io/repository/maven-public/")
  }
}

// Keep bundled Kotlin isolated for plugins whose shaded JARs have been verified.
val kotlinRelocationTargets =
    mapOf(
        "CitiesSkyMine" to "icu.oyasai.citiesskymine.libs.kotlin",
        "DirectState" to "io.oyasai.directstate.libs.kotlin",
        "EntityPose" to "me.ankokunsan.entityPose.libs.kotlin",
        "OyasaiFrames" to "icu.oyasai.frames.libs.kotlin",
        "OyasaiGames" to "icu.oyasai.games.libs.kotlin",
        "OyasaiMusic" to "com.oyasai.music.libs.kotlin",
        "OyasaiParticles" to "io.oyasai.particles.libs.kotlin",
        "OyasaiVehicles" to "io.oyasai.vehicles.libs.kotlin",
        "OyasaiWorldGenerator" to "io.oyasai.worldgen.libs.kotlin",
        "SocialVotes" to "com.github.sahyuya.socialvotes.libs.kotlin",
    )

subprojects {
  if (!project.path.startsWith(":plugins:")) {
    return@subprojects
  }

  apply(plugin = "org.jetbrains.kotlin.jvm")
  apply(plugin = "com.gradleup.shadow")
  apply(plugin = "java-library")

  kotlinRelocationTargets[project.name]?.let { target ->
    tasks.named<ShadowJar>("shadowJar") { relocate("kotlin", target) }
  }

  dependencies {
    add("testImplementation", rootProject.libs.kotlin.test.junit5)
    add("testImplementation", rootProject.libs.junit.jupiter.engine)
    add("testRuntimeOnly", rootProject.libs.junit.platform.launcher)
  }

  tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
  }

  // The plain jar is disabled. Build the shaded jars of plugins used in tests.
  val testPluginJars =
      configurations.named("testImplementation").map { configuration ->
        configuration.dependencies
            .withType<ProjectDependency>()
            .filter { it.path.startsWith(":plugins:") }
            .map { "${it.path}:shadowJar" }
      }
  tasks.named<Test>("test") { dependsOn(testPluginJars) }

  afterEvaluate {
    tasks.named<Jar>("jar") { enabled = false }

    tasks.withType<ShadowJar>().configureEach {
      filesMatching("**/*.kotlin_module") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
      archiveBaseName = project.name
      archiveVersion = ""
      archiveClassifier = ""
      duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }

    tasks.withType<ProcessResources>().configureEach {
      val properties = mapOf("version" to project.version.toString())
      inputs.properties(properties)
      filteringCharset = Charsets.UTF_8.name()
      filesMatching("plugin.yml") { expand(properties) }
    }

    tasks.named("build") { dependsOn("shadowJar") }
  }
}
