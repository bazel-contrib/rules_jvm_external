# --- begin runfiles.bash initialization v2 ---
# Copy-pasted from the Bazel Bash runfiles library v2.
set -uo pipefail; f=bazel_tools/tools/bash/runfiles/runfiles.bash
source "${RUNFILES_DIR:-/dev/null}/$f" 2>/dev/null || \
  source "$(grep -sm1 "^$f " "${RUNFILES_MANIFEST_FILE:-/dev/null}" | cut -f2- -d' ')" 2>/dev/null || \
  source "$0.runfiles/$f" 2>/dev/null || \
  source "$(grep -sm1 "^$f " "$0.runfiles_manifest" | cut -f2- -d' ')" 2>/dev/null || \
  source "$(grep -sm1 "^$f " "$0.exe.runfiles_manifest" | cut -f2- -d' ')" 2>/dev/null || \
  { echo>&2 "ERROR: cannot find $f"; exit 1; }; f=; set -e
# --- end runfiles.bash initialization v2 ---

set -euo pipefail

classes_file=$(rlocation rules_jvm_external/tests/integration/java_export/published-proto-dep-classes.txt)

if ! grep -q "java_export/usesbase/" "$classes_file"; then
  echo "Expected the jar to contain the classes generated from uses_base.proto"
  exit 1
fi

if grep -q "java_export/base/" "$classes_file"; then
  echo "Unexpectedly found classes from base_proto, which has its own maven coordinates"
  exit 1
fi
