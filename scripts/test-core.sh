#!/usr/bin/env bash
# Build and test the vendored js8core tree.
#
# Usage: scripts/test-core.sh [build-dir]
#        (default: core/build)
#
# Runs the native CTest suite (including the Android compatibility tests) and
# the exhaustive JSC codeword parity check against the pre-cleanroom reference.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CORE="$ROOT/core"
BUILD="${1:-$CORE/build}"

if [ ! -f "$CORE/CMakeLists.txt" ]; then
  echo "error: $CORE does not look like a js8core source tree" >&2
  echo "       run scripts/sync-core.sh first" >&2
  exit 1
fi

echo "==> configuring $BUILD"
cmake -S "$CORE" -B "$BUILD" \
  -DCMAKE_BUILD_TYPE=Release \
  -DBUILD_TESTING=ON

echo "==> building core and tests"
cmake --build "$BUILD" --parallel 2 --target \
  js8core \
  js8core-version-test \
  js8core-crc-test \
  js8core-varicode-test \
  js8core-policy-test \
  verify_jsc_roundtrip \
  js8core-vox-test \
  js8core-fractional-rx-test \
  js8core-clock-math-test \
  js8core-decoder-roundtrip-test \
  js8core-tracking-waveform-test \
  js8core-symbol-tracking-test \
  js8core-tracked-extraction-test \
  js8core-tracked-reference-test \
  js8core-tracking-baseline \
  js8core-engine-tracking-test \
  js8core-decode-control-test \
  js8core-demodulation-window-test \
  js8core-candidate-acquisition-test \
  js8core-sic-filter-test \
  js8core-alternate-sic-test \
  js8core-full-rate-timing-test \
  js8core-sample-accurate-sic-test \
  js8core-soft-likelihood-test \
  js8core-iterative-demapping-test \
  js8core-ldpc-damping-test \
  js8core-coherent-costas-test \
  js8core-coherent-likelihood-test \
  js8core-near-miss-test \
  js8core-primary-decode-test \
  js8core-wav-decode-test \
  js8core-engine-smoke-test \
  js8core-rig-test \
  js8core-callback-reentrancy-test \
  js8core-tx-threaded-lifecycle-test \
  js8core-session-lifecycle-test \
  js8core-rig-generation-test \
  js8core-host-callback-hardening-test \
  js8core-compat-header-test \
  js8core-android-compat-test

echo "==> running CTest"
ctest --test-dir "$BUILD" --output-on-failure --timeout 300

echo "==> running JSC codeword parity check"
CXX="${CXX:-c++}"
PARITY="$BUILD/jsc-codeword-parity"
"$CXX" -std=c++20 -O2 -pthread \
  -I "$CORE/include" \
  -I "$CORE/src/protocol" \
  "$ROOT/tools/jsc_codeword_parity_test.cpp" \
  "$BUILD/libjs8core.a" \
  -o "$PARITY"
"$PARITY"

echo "==> core tests passed"
