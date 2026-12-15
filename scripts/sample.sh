#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -f work/db/env.sh ]]; then
  source work/db/env.sh
fi
if [[ -z "${JAVA_HOME:-}" && "$(uname -s)" == Darwin ]]; then
  if resolved="$(/usr/libexec/java_home -v 17 2>/dev/null)"; then
    export JAVA_HOME="$resolved"
  elif [[ -d /opt/homebrew/opt/openjdk@17 ]]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17"
  elif [[ -d /usr/local/opt/openjdk@17 ]]; then
    export JAVA_HOME="/usr/local/opt/openjdk@17"
  elif resolved="$(/usr/libexec/java_home -v 21 2>/dev/null)"; then
    export JAVA_HOME="$resolved"
  elif [[ -d /opt/homebrew/opt/openjdk@21 ]]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
  elif [[ -d /usr/local/opt/openjdk@21 ]]; then
    export JAVA_HOME="/usr/local/opt/openjdk@21"
  fi
fi
case "${1:-mysql}" in
  mysql)
    export STRICT_JDBC_URL="${STRICT_JDBC_URL:-jdbc:mysql://127.0.0.1:13306/keel_test?useSSL=false&allowPublicKeyRetrieval=true}"
    export STRICT_JDBC_PASSWORD="${STRICT_JDBC_PASSWORD:-${KEEL_MYSQL_PASSWORD:-}}"
    ;;
  postgres)
    export STRICT_JDBC_URL="${STRICT_JDBC_URL:-jdbc:postgresql://127.0.0.1:15432/keel_test}"
    export STRICT_JDBC_PASSWORD="${STRICT_JDBC_PASSWORD:-${KEEL_POSTGRES_PASSWORD:-}}"
    ;;
  *)
    printf 'Usage: bash scripts/sample.sh mysql|postgres\n' >&2
    exit 2
    ;;
esac
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar mybatis-strict-sample/target/mybatis-strict-sample-0.1.0.jar
