# shellcheck shell=bash

# Runs after gradleConfigurePhase, which sets GRADLE_USER_HOME.
paperweightUserdevSetup() {
  mkdir -p "$GRADLE_USER_HOME/caches"
  cp -r --no-preserve=mode @cache@ "$GRADLE_USER_HOME/caches/paperweight-userdev"
}

postConfigureHooks+=(paperweightUserdevSetup)
