# TaxDesk | SKALA증권 세무상담 데스크

금융소득 종합과세 상담을 주제로, 법령 근거 검색과 규칙 기반 계산을 연결한 Spring AI 실습 데모입니다.
서버가 질문 경로와 계좌 조회·과세 판정·세액 계산 순서를 제어하고, 모델은 주어진 근거와 결과를 답변으로 설명합니다.

SKALA 교육 과정의 1인 프로젝트입니다. 계좌 데이터는 합성이며, 계산 규칙은 세무 전문가 검토 전입니다. 실제 금융기관·마이데이터·상품 가입 시스템과 연결된 서비스가 아닙니다.

[포트폴리오의 설명·화면](https://inwoo-jang.github.io/inwoo-portfolio/edition/read/project-taxdesk/)

## 살펴볼 구현

- **모르면 계산하지 않습니다.** 다른 종합소득을 모르면 계산 전에 되묻고, 0원을 포함해 금액이 확인되면 계산을 이어갑니다. 총급여·매출을 말하면 '소득금액'을 다시 묻습니다. 계좌 조회 실패·근거 없음·규칙 버전 미검증이면 판정을 보류합니다.
- **검색 결과에 없는 조문을 인용하면 답변을 내보내지 않습니다.** 답변의 `[출처: …]` 를 검색된 조문과 조문 경계 단위로 대조합니다(§17③ 이 검색됐을 때 §17③4호는 허용, §1은 보류).
- **확인 범위와 빠진 부분을 구분합니다.** 자사·연동 기관 금액, 판정에서 빠진 비과세·분리과세 금액, 타사 금액(미확인 / 없다고 답함 / 고객이 말한 금액)을 따로 보여주고, 모르는 값을 0원으로 그리지 않습니다.
- **쓰기는 확인 후에만.** 절세상품 자격확인 신청은 미리보기 → "신청합니다" 확인 → 접수 순서입니다. 실제 가입 시스템과는 연결되어 있지 않습니다.
- **계정 경계.** 계좌 조회·대화방·현황 API 모두 로그인 계정으로 범위가 묶입니다. `admin` 은 상담 API 를 쓸 수 없습니다.

구현의 중심은 [TaxDeskService.java](src/main/java/com/inwoo/taxdesk/chat/TaxDeskService.java), 계산은 [tools](src/main/java/com/inwoo/taxdesk/tools), 검색은 [rag](src/main/java/com/inwoo/taxdesk/rag)에서 확인할 수 있습니다.

```text
src/main/java/com/inwoo/taxdesk/
├── chat/      대화 흐름(TaxDeskService) · 라우팅 · 대화 상태 · 금액 파싱 · 응답 계약(AnswerDto)
├── rag/       색인(IngestService) · 문서 메타데이터(귀속연도·시행본·원문·확인일)
├── tools/     계좌 조회 · 판정/세액 계산(TaxCalcTools) · 신청
├── advisor/   입력 안전 · 개인정보 마스킹 · 감사 로그
├── web/       HTTP · 보안(SecurityConfig) · 현황 API(IncomeController)
├── eval/      평가 채점(EvalService) · 평가셋 스키마
└── config/    규칙 설정(TaxDeskProperties) · 합성 데이터 시드
src/main/resources/
├── tax-docs/              검색용 문서 (법령 요약 + 가상 증권사 자체 안내)
├── static/index.html      고객 상담 화면 + 내 금융소득 패널
├── static/console.html    실험·관리 콘솔
└── application.properties 세율표·기준금액·규칙 버전 — 세법이 바뀌면 코드가 아니라 여기가 바뀝니다
```

## 로컬 실행

Java 21이 필요합니다. 의존성 버전과 실행 설정은 [build.gradle](build.gradle), [설정 파일](src/main/resources/application.properties)을 기준으로 합니다.
문서 색인과 일반 상담 답변의 모델 호출에는 OpenAI API 키가 필요합니다(유료).

```bash
git clone https://github.com/inwoo-jang/skala-taxdesk.git
cd skala-taxdesk
export OPENAI_API_KEY_SKALA1="본인의_API_키"
./gradlew bootRun --args='--server.port=8099'
```

다른 터미널에서 문서를 색인합니다.

```bash
curl -u admin:admin -X POST http://localhost:8099/admin/ingest
```

- 고객 상담 화면: [http://localhost:8099/index.html](http://localhost:8099/index.html)
- 실험·관리 콘솔: [http://localhost:8099/console.html](http://localhost:8099/console.html)
- API 문서: [http://localhost:8099/swagger-ui.html](http://localhost:8099/swagger-ui.html)
- DB와 벡터 스토어는 인메모리이므로 서버를 다시 시작하면 문서를 다시 색인해야 합니다.

브라우저 Basic 인증 창이 뜨면 아래 로컬 실습용 계정으로 로그인합니다. 실험 순서는 [RUNBOOK](docs/RUNBOOK.md)에 있습니다.

| 계정 / 비밀번호 | 합성 데이터 시나리오 |
|---|---|
| `antman` / `pass1` | 2천만원 이하 — 분리과세 종결 |
| `isabu` / `pass2` | 비과세·분리과세 상품을 빼면 판정이 바뀌는 경우 |
| `jonber` / `pass3` | 비교과세에서 ② 선택 |
| `richman` / `pass4` | 고소득 · 배당가산 |
| `americano` / `pass5` | 해외배당 위주 |
| `admin` / `admin` | 관리자 — 색인·신청 승인·사용량 (`/console.html`) |

**키 없이도 되는 것:** 서버 기동(`OPENAI_API_KEY_SKALA1=dummy`), 내 금융소득 패널(`GET /income/overview`), 거절·되묻기·보류처럼 모델을 거치지 않는 응답, 모든 테스트와 오프라인 평가.

## 테스트와 평가

```bash
./gradlew test                       # 모델·키·네트워크 없이 돕니다 (현재 135개)
open build/eval/offline-report.md    # 위 명령이 함께 만드는 평가 보고서

# 유료 — 실제 모델·색인으로 조문 인용을 채점합니다. 기본 test 에서는 eval 태그를 제외합니다.
OPENAI_API_KEY_SKALA1=sk-... ./gradlew test -Peval --tests '*GoldenSetEvalTest*'
```

테스트 실행 여부, 모델 응답 품질, 세무 계산의 정확성은 서로 다른 확인 항목입니다.

- **규정 질문 검증**: 질문 4개를 검색·인용·보류 단계로 나눠 본 기록은 [06_regulation_check.md](docs/evaluation-plan/06_regulation_check.md)에 있습니다. 검색 결과에 없는 조문(§1)을 §17③ 과 같은 조문으로 통과시키던 인용 대조를 고쳤고, 회귀 테스트는 [RegulationCheckTest](src/test/java/com/inwoo/taxdesk/chat/RegulationCheckTest.java)입니다. 실모델 파일럿은 아직 실행하지 않았습니다.
- **평가셋**: [golden.json](src/test/resources/golden.json) 52건입니다. 스키마와 검토 상태 정의는 [GoldenSet.java](src/main/java/com/inwoo/taxdesk/eval/GoldenSet.java)에 있습니다.

| 종류 | 건수 | 기대값의 출처 | 통과율에 넣나 |
|---|---:|---|---|
| 서비스 규칙 (라우팅·차단·되묻기·보류·신청 확인·격리) | 31 | 개선계획의 요구사항 (`spec`) | 넣는다 |
| 판정·세액 | 15 | 법령 구조로 별도 계산, **전문가 검토 전** (`unreviewed`) | 빼고 일치 여부만 보고 |
| 조문 인용 | 6 | 문서 머리말의 출처 조문, 검토 전 | 빼고 적중 여부만 보고 (모델 필요) |

세액 항목의 "일치"는 독립 계산과 구현이 같은 값을 냈다는 뜻이지 세무상 정답이라는 뜻이 아닙니다. 각 항목의 `basis` 에 계산 전개와 가정이 적혀 있습니다.

## 문서 안내

| 문서 | 내용 |
| --- | --- |
| [evaluation-plan](docs/evaluation-plan) | 현재 검증 범위, 평가 계획, 규정 질문 검증 기록 |
| [PLAN](docs/PLAN.md) | 구현 계획과 단계 |
| [RUNBOOK](docs/RUNBOOK.md) | 기동·계정 전환·실험 실행 순서 |
| [QUESTIONS](docs/QUESTIONS.md) | 질문과 시나리오 |
| [EXPERIMENTS](docs/EXPERIMENTS.md) | 실험 조건과 측정 방법 |
| [RESULTS](docs/RESULTS.md) | 당시 관찰한 실행·실패 기록 |
| [SOURCES](docs/SOURCES.md) | 사용한 법령 출처 |
| [REPORT](docs/REPORT.md) | 작성 당시의 보고서 |

계획·보고서·과거 결과는 각각 작성 시점의 기록입니다. 현재 동작은 공개된 코드와 직접 실행한 결과를 기준으로 확인합니다.

## 한계

세무 계산은 실습용 예상치이며 자문이나 확정 세액이 아닙니다.

- **세무 정확성 미검증.** 세율표·기준금액·배당가산·비교과세는 소득세법 원문과 대조한 기록이 있으나([SOURCES](docs/SOURCES.md)), 부칙 적용례와 고배당기업 배당소득 특례(조특법 §104의27)는 확인하지 않았습니다. 특례는 자동 적용하지 않고 안내만 합니다.
- **출처 없는 단정과 귀속 연도.** 출처를 붙이지 않은 세법 주장은 서버가 검사하지 못하고, 2026 귀속 외 연도를 물어도 2026 문서로 답할 수 있습니다.
- **공제·기납부세액은 미상과 0을 구분하지 않습니다.** 말하지 않으면 0으로 계산됩니다.
- **합성 데이터·휘발성.** 계좌는 시드 데이터이고 마이데이터 연동은 없습니다. H2 와 벡터 스토어가 인메모리라 재시작하면 색인·대화·신청 기록이 사라집니다.
- **데모 보안.** 평문 비밀번호의 인메모리 계정, Basic 인증, CSRF 비활성화를 씁니다. 실제 고객 정보를 넣거나 운영 서비스로 쓰기 전에 별도 검토와 구현이 필요합니다.
