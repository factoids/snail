set shell := ["bash", "-euo", "pipefail", "-c"]

default:
    @just --list

build:
    ./mvnw

# Builds the example app against the snail modules installed in ~/.m2.
example:
    ./mvnw install
    ./mvnw -f examples/letters-app

# Prints a dev JWT for the example app, with ROLES (default letters:write), e.g. curl -H "Authorization: Bearer $(just token)".
token *roles:
    @java examples/letters-app/dev/Token.java examples/letters-app/dev/jwt-private.pem {{ roles }}

# Uploads VERSION (e.g. 1.2) to Maven Central and tags it vVERSION. It is public only after pressing Publish on central.sonatype.com!
# Required environment variables: MAVEN_GPG_KEY and MAVEN_GPG_PASSPHRASE (signing),
# MAVEN_CENTRAL_USERNAME and MAVEN_CENTRAL_PASSWORD (Central Portal token, read by .mvn/release-settings.xml).
release version:
    : "${MAVEN_GPG_KEY:?}" "${MAVEN_GPG_PASSPHRASE:?}" "${MAVEN_CENTRAL_USERNAME:?}" "${MAVEN_CENTRAL_PASSWORD:?}"
    test -z "$(git status --porcelain)"
    ./mvnw -B -ntp -Prelease -Drevision={{ version }} -Dproject.build.outputTimestamp="$(git log -1 --format=%cI)" -DaltDeploymentRepository=sonatype-cp::njord: clean deploy
    ./mvnw -B -ntp -Prelease -N -s .mvn/release-settings.xml njord:publish -Dnjord.drop
    git tag -a v{{ version }} -m "Release {{ version }}"
