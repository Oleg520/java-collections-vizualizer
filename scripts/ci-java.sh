#!/usr/bin/env bash
# Use the guest's provisioned JDK on persistent runners. Hosted jobs use setup-java.
set -euo pipefail

case "${JCV_RUNNER_ENVIRONMENT:-}" in
  self-hosted)
    # Ubuntu alternatives expose the system JDK independently of a stale JAVA_HOME.
    javac_path=$(readlink -e /usr/bin/javac) || {
      echo "::error::System javac not found; install openjdk-21-jdk-headless in the runner VM."
      exit 1
    }
    jdk=$(dirname "$(dirname "$javac_path")")
    ;;
  github-hosted)
    jdk=${JAVA_HOME:?setup-java did not export JAVA_HOME}
    ;;
  *)
    echo "::error::Unknown runner environment"
    exit 1
    ;;
esac

if [[ ! -x "$jdk/bin/java" || ! -x "$jdk/bin/javac" ]]; then
  echo "::error::Incomplete JDK at $jdk"
  exit 1
fi

compiler=$("$jdk/bin/javac" -version 2>&1)
settings=$("$jdk/bin/java" -XshowSettings:properties -version 2>&1)
major=$(awk -F ' = ' '/^[[:space:]]*java\.specification\.version = / {print $2}' <<< "$settings")
if [[ "$major" != 21 || ! "$compiler" =~ ^javac[[:space:]]21([.]|$) ]]; then
  echo "::error::JDK 21 required; got Java specification $major, $compiler ($jdk)"
  exit 1
fi

printf 'JAVA_HOME=%s\nJAVA_HOME_21_X64=%s\n' "$jdk" "$jdk" >> "$GITHUB_ENV"
printf '%s\n' "$jdk/bin" >> "$GITHUB_PATH"
printf 'Selected JDK: %s (%s)\n' "$jdk" "$JCV_RUNNER_ENVIRONMENT"
"$jdk/bin/java" -version
printf '%s\n' "$compiler"
