# TaxDesk | SKALA증권 세무상담 데스크

금융소득 종합과세 상담을 주제로, 법령 근거 검색과 규칙 기반 계산을 연결한 Spring AI 실습 데모입니다.
서버가 질문 경로와 계좌 조회·과세 판정·세액 계산 순서를 제어하고, 모델은 주어진 근거와 결과를 답변으로 설명합니다.

SKALA 교육 과정의 1인 프로젝트입니다. 계좌 데이터는 합성이며, 계산 규칙은 세무 전문가 검토 전입니다. 실제 금융기관·마이데이터·상품 가입 시스템과 연결된 서비스가 아닙니다.

[포트폴리오의 설명·화면](https://inwoo-jang.github.io/inwoo-portfolio/portfolio.html#p-taxdesk)

## 살펴볼 구현

- 질문을 규정 설명·계산·행동 요청 등으로 나누는 라우팅
- 법령 문서 색인·검색과 답변의 출처 연결
- 서버 코드가 정한 순서에 따른 금융소득 조회·과세 판정·계산
- 다른 종합소득을 모를 때 계산 전에 다시 묻는 처리
- 로그인 계정에 따른 조회 범위와 관리자 경로 구분
- 상담 화면, 실험 콘솔, 도구 호출·사용량 기록

구현의 중심은 [TaxDeskService.java](src/main/java/com/inwoo/taxdesk/chat/TaxDeskService.java), 계산은 [tools](src/main/java/com/inwoo/taxdesk/tools), 검색은 [rag](src/main/java/com/inwoo/taxdesk/rag)에서 확인할 수 있습니다.

## 로컬 실행

Java 21이 필요합니다. 의존성 버전과 실행 설정은 [build.gradle](build.gradle), [설정 파일](src/main/resources/application.properties)을 기준으로 합니다.
문서 색인과 일반 상담 답변의 모델 호출에는 OpenAI API 키가 필요합니다.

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
- `admin:admin`은 코드·실험 문서에 정의된 로컬 실습용 계정입니다. 고객 계정과 실험 순서는 [RUNBOOK](docs/RUNBOOK.md)에서 확인합니다.
- DB와 벡터 스토어는 인메모리이므로 서버를 다시 시작하면 문서를 다시 색인해야 합니다.

## 테스트와 실험 기록

```bash
./gradlew test
```

기본 테스트에서는 `eval` 태그를 제외합니다. 실제 모델을 사용하는 평가는 별도 실행하며, API 사용 요금이 발생할 수 있습니다.

```bash
./gradlew test -Peval
```

테스트 코드는 [src/test](src/test), 평가 입력은 [golden.json](src/test/resources/golden.json)에 있습니다.
테스트 실행 여부, 모델 응답 품질, 세무 계산의 정확성은 서로 다른 확인 항목입니다.

## 문서 안내

| 문서 | 내용 |
| --- | --- |
| [PLAN](docs/PLAN.md) | 구현 계획과 단계 |
| [RUNBOOK](docs/RUNBOOK.md) | 기동·계정 전환·실험 실행 순서 |
| [QUESTIONS](docs/QUESTIONS.md) | 질문과 시나리오 |
| [EXPERIMENTS](docs/EXPERIMENTS.md) | 실험 조건과 측정 방법 |
| [RESULTS](docs/RESULTS.md) | 당시 관찰한 실행·실패 기록 |
| [SOURCES](docs/SOURCES.md) | 사용한 법령 출처 |
| [REPORT](docs/REPORT.md) | 작성 당시의 보고서 |

계획·보고서·과거 결과는 각각 작성 시점의 기록입니다. 현재 동작은 공개된 코드와 직접 실행한 결과를 기준으로 확인합니다.

## 한계

세무 계산은 실습용 예상치이며 자문이나 확정 세액이 아닙니다. 합성 데이터·인메모리 저장소·실습용 인증 설정을 사용하므로 실제 고객 정보를 넣거나 운영 서비스로 사용하기 전에 별도 검토와 구현이 필요합니다.

