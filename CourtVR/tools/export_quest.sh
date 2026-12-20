#!/usr/bin/env bash
# Run from CourtVR. Retry only a Maven Central rate limit, never a project error.
set -euo pipefail
apk="${COURTVR_EXPORT:-$GITHUB_WORKSPACE/CourtVR.apk}"
log="$(mktemp)"
init=""
trap 'rm -f "$log" "${init:-}"' EXIT
template=()
if [[ -z "${COURTVR_EXPORT:-}" ]]; then template+=(--install-android-build-template); fi
if /tmp/godot --headless "${template[@]}" --export-release "Meta Quest" "$apk" 2>&1 | tee "$log"; then
    exit 0
else
    status=$?
fi
if ! grep -Eq 'repo\.maven\.apache\.org/.*Received status code 429' "$log"; then
    exit "$status"
fi
echo "::warning::Maven Central rate limit. Retrying export with Google's Central mirror."
dir="${GRADLE_USER_HOME:-$HOME/.gradle}/init.d"
mkdir -p "$dir"
init="$(mktemp "$dir/courtvr-XXXXXX.gradle")"
cat > "$init" <<'GRADLE'
def redirectCentral = { repositories ->
    repositories.withType(org.gradle.api.artifacts.repositories.MavenArtifactRepository).all { repo ->
        if (repo.url?.host == 'repo.maven.apache.org' && repo.url.path.replaceAll('/+$', '') == '/maven2') {
            repo.setUrl('https://maven-central.storage-download.googleapis.com/maven2/')
        }
    }
}
beforeSettings { settings ->
    redirectCentral(settings.pluginManagement.repositories)
    redirectCentral(settings.dependencyResolutionManagement.repositories)
}
beforeProject { project ->
    redirectCentral(project.buildscript.repositories)
    redirectCentral(project.repositories)
}
GRADLE
sleep 15
/tmp/godot --headless --export-release "Meta Quest" "$apk"
