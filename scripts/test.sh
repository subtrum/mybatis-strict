#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -f work/db/env.sh ]]; then
  source work/db/env.sh
fi
if [[ -z "${JAVA_HOME:-}" ]] && [[ "$(uname -s)" == Darwin ]]; then
  if resolved="$(/usr/libexec/java_home -v 21 2>/dev/null)"; then
    export JAVA_HOME="$resolved"
  elif [[ -d /opt/homebrew/opt/openjdk@21 ]]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
  elif [[ -d /usr/local/opt/openjdk@21 ]]; then
    export JAVA_HOME="/usr/local/opt/openjdk@21"
  fi
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
exec mvn -B -ntp "$@" verify
