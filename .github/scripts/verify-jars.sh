#!/usr/bin/env bash
# Fails when a release jar was built without the files KSP generates.
#
# KSP (AutoService and surf-rabbitmq's RPC descriptors) has been seen to report UP-TO-DATE
# without generating anything, leaving a green build with jars that do not start
# ("CoreInstance not available", "Unable to find a service descriptor"). The minimums below are
# well under the current counts and well over what a broken jar contains.
set -euo pipefail

fail=0

check() {
  local pattern="$1" min_services="$2" min_descriptors="$3"
  local jar
  jar="$(compgen -G "$pattern" | head -n 1 || true)"

  if [[ -z "$jar" ]]; then
    echo "::error::no jar matches $pattern"
    fail=1
    return
  fi

  local entries services descriptors
  entries="$(unzip -Z1 "$jar")"
  services="$(grep -c '^META-INF/services/dev\.slne\.surf\.core' <<<"$entries" || true)"
  descriptors="$(grep -c 'RpcServiceDescriptor\.class$' <<<"$entries" || true)"

  echo "$jar: $services surf-core service files, $descriptors RPC service descriptors"

  if ((services < min_services)); then
    echo "::error file=$jar::only $services surf-core service files (expected at least $min_services); KSP generated nothing?"
    fail=1
  fi
  if ((descriptors < min_descriptors)); then
    echo "::error file=$jar::only $descriptors RPC service descriptors (expected at least $min_descriptors); KSP generated nothing?"
    fail=1
  fi
}

check "runtime/paper/build/libs/surf-core-paper-*-all.jar" 25 15
check "runtime/minestom/build/libs/surf-core-minestom-*-all.jar" 25 15
check "runtime/velocity/build/libs/surf-core-velocity-*-all.jar" 20 15
check "runtime/microservice/build/libs/surf-core-microservice-*-all.jar" 1 15

exit "$fail"
