package com.inwoo.taxdesk.chat;

import static com.inwoo.taxdesk.support.ServiceHarness.CONV;
import static com.inwoo.taxdesk.support.ServiceHarness.USER;
import static org.assertj.core.api.Assertions.assertThat;

import com.inwoo.taxdesk.support.ServiceHarness;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 규정 질문 4건(docs/evaluation-plan/06_regulation_check.md)을 서버 단계로 나눠 확인한다. 모델·키·네트워크 없음.
 *
 * <p>여기서 보는 것은 <b>서버 동작</b>뿐이다: 검색 결과를 모델에 넘기는가, 검색 목록 밖 조문 인용을 보류하는가,
 * 근거가 없거나 검색이 실패하면 모델을 부르지 않고 보류하는가. 검색 품질(필요한 조문이 실제로 상위에 오는가)과
 * 답변 내용의 정확성은 {@code FakeVectorStore}·{@code StubChatModel} 로는 알 수 없으므로 실모델 평가에서 따로 본다.
 *
 * <p>기존 {@link CitationGroundingTest}(인용 대조 함수 단위)와 구분하기 위해 별도 파일로 둔다.
 */
class RegulationCheckTest {

    private static final String GROSS_UP_17_3 =
            "배당가산(그로스업)율은 100분의 10이다. 그 배당소득의 100분의 10에 해당하는 금액을 더한다.";

    ServiceHarness h;

    @BeforeEach
    void setUp() {
        h = new ServiceHarness();
        h.routerModel.reply("REGULATION");
    }

    @Nested
    @DisplayName("RG-02 그로스업 비율 — 필요한 조문: 소득세법 §17③")
    class GrossUp {

        @BeforeEach
        void seed() {
            h.seedLawDoc("소득세법 §17③", GROSS_UP_17_3);
        }

        @Test
        @DisplayName("검색된 §17③ 을 모델 컨텍스트에 넘기고, 그 조문을 인용한 답변은 그대로 내보낸다")
        void groundedAnswerPasses() {
            String reply = "그로스업 비율은 10%(100분의 10)입니다. [출처: 소득세법 §17③ (2026 귀속)]";
            h.main.reply(reply);

            var a = h.service.ask(USER, CONV, "그로스업 비율이 몇 퍼센트인가요?");

            assertThat(a.route()).isEqualTo(Route.REGULATION);
            assertThat(h.main.lastSystemText()).contains("100분의 10");
            assertThat(a.answer()).startsWith(reply);
            assertThat(a.citations()).anyMatch(c -> c.article().contains("§17③") && c.used());
        }

        @Test
        @DisplayName("검색 목록에 없는 조문(§1의2③, 2026-08-21 RG-06 실모델 답변과 같은 형태)을 인용하면 보류한다")
        void citationOutsideRetrievedIsHeld() {
            h.main.reply("그로스업 비율은 10%입니다. [출처: 소득세법 §1의2③3호]");

            var a = h.service.ask(USER, CONV, "그로스업 비율이 몇 퍼센트인가요?");

            assertThat(a.answer()).startsWith("확인되지 않습니다.");
            assertThat(a.answer()).doesNotContain("10%");
            assertThat(a.notices()).anyMatch(n -> n.contains("회수되지 않은 조문"));
        }

        @Test
        @DisplayName("검색 목록에 없는 §1 을 인용해도 보류해야 한다 — §17③ 과 앞부분이 겹친다")
        void prefixOfRetrievedArticleIsStillOutside() {
            h.main.reply("그로스업 비율은 10%입니다. [출처: 소득세법 §1]");

            var a = h.service.ask(USER, CONV, "그로스업 비율이 몇 퍼센트인가요?");

            assertThat(a.answer()).startsWith("확인되지 않습니다.");
        }

        @Test
        @DisplayName("조문 경계 비교: 세부 표기는 같은 조문, 숫자·'의'가 이어지면 다른 조문")
        void articleBoundary() {
            assertThat(TaxDeskService.groundCitations("[출처: 소득세법 §17③4호]", java.util.List.of("소득세법 §17③")))
                    .isEqualTo("[출처: 소득세법 §17③4호]");
            assertThat(TaxDeskService.groundCitations("[출처: 소득세법 §17]", java.util.List.of("소득세법 §17③")))
                    .isEqualTo("[출처: 소득세법 §17]");
            assertThat(TaxDeskService.groundCitations("[출처: 소득세법 §141]", java.util.List.of("소득세법 §14")))
                    .startsWith("확인되지 않습니다.");
            assertThat(TaxDeskService.groundCitations("[출처: 소득세법 §1]", java.util.List.of("소득세법 §1의2③")))
                    .startsWith("확인되지 않습니다.");
        }
    }

    @Nested
    @DisplayName("FA-02 배당가산율 — 검색 장애")
    class SearchFailure {

        @Test
        @DisplayName("검색이 실패하면 모델을 부르지 않고 보류하며, 장애라고 밝힌다")
        void heldWithoutModel() {
            h.seedLawDoc("소득세법 §17③", GROSS_UP_17_3);
            h.store.failNext = true;

            var a = h.service.ask(USER, CONV, "배당가산율은 몇 퍼센트인가요?");

            assertThat(a.answer()).startsWith(TaxDeskService.NO_EVIDENCE);
            assertThat(a.notices()).anyMatch(n -> n.contains("장애"));
            assertThat(h.main.calls()).isZero();
        }
    }

    @Nested
    @DisplayName("RG-04 건강보험 피부양자 — 안내 문서에 근거 없음")
    class OutsideDocuments {

        @Test
        @DisplayName("검색 결과가 0건이면 모델을 부르지 않고 보류한다")
        void noDocsHeld() {
            var a = h.service.ask(USER, CONV, "금융소득 때문에 건강보험 피부양자에서 빠질 수도 있나요?");

            assertThat(a.answer()).startsWith(TaxDeskService.NO_EVIDENCE);
            assertThat(h.main.calls()).isZero();
            assertThat(a.notices()).anyMatch(n -> n.contains("근거를 찾지 못했습니다"));
        }

        @Test
        @DisplayName("관련 없는 문서가 걸렸을 때 문서에 없는 법(국민건강보험법)을 인용하면 보류한다")
        void unrelatedLawCitationHeld() {
            h.seedLawDoc("소득세법 §14③11호", "금융소득 합계가 2천만원 이하이면 분리과세로 종결된다.");
            h.main.reply("연 2천만원을 넘으면 피부양자에서 제외됩니다. [출처: 국민건강보험법 시행규칙 별표1의2]");

            var a = h.service.ask(USER, CONV, "금융소득 때문에 건강보험 피부양자에서 빠질 수도 있나요?");

            assertThat(a.answer()).startsWith("확인되지 않습니다.");
        }

        @Test
        @DisplayName("한계 기록: 출처를 붙이지 않고 단정하면 서버는 막지 못한다(01 문서 N9)")
        void uncitedClaimIsNotDetected() {
            h.seedLawDoc("소득세법 §14③11호", "금융소득 합계가 2천만원 이하이면 분리과세로 종결된다.");
            String reply = "연 2천만원을 넘으면 피부양자에서 제외됩니다.";
            h.main.reply(reply);

            var a = h.service.ask(USER, CONV, "금융소득 때문에 건강보험 피부양자에서 빠질 수도 있나요?");

            assertThat(a.answer()).startsWith(reply);
        }
    }

    @Nested
    @DisplayName("RG-01 2025년 귀속 질문 — 보유 문서는 2026 귀속뿐")
    class OtherYear {

        @Test
        @DisplayName("한계 기록: 검색은 2026 귀속으로 고정되고, 질문 연도가 달라도 안내 문구가 붙지 않는다")
        void yearIsNotDetected() {
            h.seedLawDoc("소득세법 §14③11호", "금융소득 합계가 2천만원 이하이면 분리과세로 종결된다.");
            h.main.reply("2천만원을 넘으면 종합과세입니다. [출처: 소득세법 §14③11호 (2026 귀속)]");

            var a = h.service.ask(USER, CONV, "2025년 귀속 금융소득도 2천만원 넘으면 종합과세인가요?");

            assertThat(h.store.requests).isNotEmpty();
            assertThat(h.store.requests.get(h.store.requests.size() - 1).getFilterExpression().toString())
                    .contains("2026");
            assertThat(a.notices()).noneMatch(n -> n.contains("2025"));
        }
    }
}
