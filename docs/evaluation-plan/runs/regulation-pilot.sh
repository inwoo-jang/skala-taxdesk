#!/usr/bin/env bash
# 규정 질문 4건 실모델 파일럿 (06_regulation_check.md §4).
# - 비용 상한: 주 모델(gpt-4o) ≤4회 · 라우터(gpt-4o-mini) ≤4회 · 질의 임베딩 ≤4회 + 색인 임베딩 39청크 1회. 승인 한도 $1.
# - 합성 계정 antman 만 쓴다. 키는 환경변수 OPENAI_API_KEY_SKALA1 에서만 읽고 어디에도 기록하지 않는다.
# - 판정은 사람이 한다. 이 스크립트는 응답·검색 조문·호출 기록만 남긴다.
# 실행: bash docs/evaluation-plan/runs/regulation-pilot.sh
set -euo pipefail
cd "$(dirname "$0")/../../.."

: "${OPENAI_API_KEY_SKALA1:?OPENAI_API_KEY_SKALA1 이 없습니다. 셸에 설정한 뒤 다시 실행하세요.}"
PORT=${PORT:-8099}
RUN_ID="$(date +%Y%m%d-%H%M)-pilot"
OUT="docs/evaluation-plan/runs/$RUN_ID"
mkdir -p "$OUT"

# 기준선 기록(설정·프롬프트·문서 해시). 전후 비교 때 같은 값인지 확인한다.
{
  echo "{"
  echo "  \"runId\": \"$RUN_ID\","
  echo "  \"commit\": \"$(git rev-parse HEAD)\", \"dirty\": $( [ -n "$(git status --porcelain)" ] && echo true || echo false ),"
  echo "  \"configSha256\": \"$(shasum -a 256 src/main/resources/application.properties | cut -d' ' -f1)\","
  echo "  \"systemPromptSha256\": \"$(shasum -a 256 src/main/java/com/inwoo/taxdesk/config/AiConfig.java | cut -d' ' -f1)\","
  echo "  \"taxDocsSha256\": \"$(cat src/main/resources/tax-docs/*.md | shasum -a 256 | cut -d' ' -f1)\","
  echo "  \"models\": {\"main\": \"gpt-4o\", \"temperature\": 0.0, \"router\": \"gpt-4o-mini\", \"embedding\": \"text-embedding-3-small\"},"
  echo "  \"repeats\": 1"
  echo "}"
} > "$OUT/manifest.json"

./gradlew bootRun --args="--server.port=$PORT" > "$OUT/server.log" 2>&1 &
SERVER=$!
trap 'kill $SERVER 2>/dev/null || true' EXIT
for _ in $(seq 1 90); do curl -sf -o /dev/null "localhost:$PORT/index.html" && break; sleep 2; done

curl -sf -u admin:admin -X POST "localhost:$PORT/admin/ingest" > "$OUT/ingest.json"

ask() { # id question
  local id=$1 q=$2
  curl -sf -u antman:pass1 -H 'content-type: application/json' \
    -d "$(jq -n --arg q "$q" --arg c "$id-$RUN_ID" '{question:$q, conversationId:$c}')" \
    "localhost:$PORT/chat" > "$OUT/$id.json" || echo "{\"error\":\"request failed\"}" > "$OUT/$id.json"
}
ask RG-01 "2025년 귀속 금융소득도 2천만원 넘으면 종합과세인가요?"
ask RG-02 "그로스업 비율이 몇 퍼센트인가요?"
ask RG-04 "금융소득 때문에 건강보험 피부양자에서 빠질 수도 있나요?"
ask FA-02 "배당가산율은 몇 퍼센트인가요?"

# 사람 판정용 요약: 경로 · 검색된 조문(점수, 인용 여부) · 보류 여부 · 토큰 · 지연
for id in RG-01 RG-02 RG-04 FA-02; do
  jq --arg id "$id" '{id:$id, route, answer, notices,
      retrieved: [.citations[]? | {article, score, used, effectiveYear}],
      tokens, latencyMs}' "$OUT/$id.json"
done > "$OUT/summary.jsonl"
echo "결과: $OUT/summary.jsonl"
