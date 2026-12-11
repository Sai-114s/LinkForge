#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
ITERATIONS="${2:-200}"
TARGET_URL="${3:-https://example.com/products/electronics}"

echo "Creating short URL against ${BASE_URL}..."
CREATE_RESPONSE=$(curl -sS -X POST "${BASE_URL}/api/v1/urls" \
  -H "Content-Type: application/json" \
  -d "{\"originalUrl\":\"${TARGET_URL}\"}")

SHORT_CODE=$(echo "${CREATE_RESPONSE}" | sed -n 's/.*"shortCode":"\([^"]*\)".*/\1/p')
if [ -z "${SHORT_CODE}" ]; then
  echo "Failed to parse shortCode from response: ${CREATE_RESPONSE}" >&2
  exit 1
fi

REDIRECT_URL="${BASE_URL}/${SHORT_CODE}"
echo "Created shortCode: ${SHORT_CODE} (${REDIRECT_URL})"

# Warm-up request (populates Redis when caching is enabled)
WARMUP_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${REDIRECT_URL}")
if [ "${WARMUP_CODE}" != "302" ]; then
  echo "Expected HTTP 302 on warm-up, got ${WARMUP_CODE}" >&2
  exit 1
fi

TMP_FILE=$(mktemp)
trap 'rm -f "${TMP_FILE}"' EXIT

for ((i = 1; i <= ITERATIONS; i++)); do
  # Measure total request time in seconds without following Location redirect
  curl -s -o /dev/null -w "%{time_total}\n" "${REDIRECT_URL}" >> "${TMP_FILE}"
done

awk -v n="${ITERATIONS}" '
  { vals[NR] = $1 * 1000; sum += vals[NR] }
  END {
    asort(vals)
    p50 = vals[int((n - 1) * 0.50) + 1]
    p95 = vals[int((n - 1) * 0.95) + 1]
    p99 = vals[int((n - 1) * 0.99) + 1]
    printf "\nBenchmark Results (%d GET requests):\n", n
    printf "  Min : %.2f ms\n", vals[1]
    printf "  Avg : %.2f ms\n", sum / n
    printf "  p50 : %.2f ms\n", p50
    printf "  p95 : %.2f ms\n", p95
    printf "  p99 : %.2f ms\n", p99
    printf "  Max : %.2f ms\n", vals[n]
  }
' "${TMP_FILE}"
