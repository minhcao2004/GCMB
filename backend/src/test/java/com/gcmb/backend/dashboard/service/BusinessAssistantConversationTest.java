package com.gcmb.backend.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.dashboard.service.BusinessAssistantService.Question;
import com.gcmb.backend.dashboard.service.BusinessAssistantService.Turn;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

class BusinessAssistantConversationTest {
    private static final Identity MANAGER = new Identity(UUID.randomUUID(), "manager", "HEAD_OFFICE_MANAGER", "/qlcc", null, null);
    private static final UUID BRANCH = UUID.fromString("db501dee-4542-4806-bb00-caf66c011f7e");
    private static final String MONTH = "2026-11";
    private static final String DATE = "2026-11-30";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Question SALES = new Question(MONTH, BRANCH, "Doanh thu kỳ này?", null);

    private final BusinessAssistantContext context = mock(BusinessAssistantContext.class);
    private final HttpClient http = mock(HttpClient.class);
    private final BusinessAssistantService assistant = configure(true, "demo-test-key", "gemini-test");

    @BeforeEach
    void reportFixture() {
        when(context.snapshot(MANAGER, MONTH, BRANCH)).thenAnswer(call -> facts("OPEN"));
        when(context.catalog(MANAGER)).thenReturn(List.of(Map.of("status", "ACTIVE")));
    }

    @ParameterizedTest
    @CsvSource({"false, demo, gemini-test, chưa được cấu hình", "true, '', gemini-test, chưa được cấu hình",
        "true, demo, invalid/model, chưa hợp lệ"})
    void rejectsInvalidProviderConfigurationBeforeSending(boolean enabled, String key, String model, String reason) {
        var configured = configure(enabled, key, model);
        var error = assertThrows(AuthFailure.class, () -> configured.chat(MANAGER, SALES));
        assertThat(error.status()).isEqualTo(503);
        assertThat(error).hasMessageContaining(reason);
        assertThat(configured.overview(MANAGER, MONTH, BRANCH)).containsEntry("configured", enabled && !key.isBlank());
        verifyNoInteractions(http);
    }

    static Stream<Question> invalidQuestions() {
        return Stream.of(null, new Question(MONTH, BRANCH, null, null), new Question(MONTH, BRANCH, " ", null),
            new Question(MONTH, BRANCH, "a".repeat(2001), null),
            questionWithTurns(java.util.Collections.nCopies(9, new Turn("user", "a"))),
            questionWithTurns(java.util.Arrays.asList((Turn) null)), questionWithTurns(List.of(new Turn(null, "a"))),
            questionWithTurns(List.of(new Turn("system", "hidden"))), questionWithTurns(List.of(new Turn("user", null))),
            questionWithTurns(List.of(new Turn("user", "a".repeat(4001)))),
            questionWithTurns(java.util.Collections.nCopies(4, new Turn("user", "a".repeat(3100)))));
    }

    @ParameterizedTest
    @MethodSource("invalidQuestions")
    void rejectsMalformedInputBeforeLoadingData(Question question) {
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, question)).status()).isEqualTo(400);
        verify(context).authorize(MANAGER);
        verifyNoMoreInteractions(context);
        verifyNoInteractions(http);
    }

    @Test
    void returnsBusinessAnswerWithoutExposingModelThoughtsAndThrottlesImmediateRepeat() throws Exception {
        respond(response(200, payload("STOP", List.of(Map.of("thought", true, "text", "internal"),
            Map.of("text", "Đối chiếu `MonthlyPerformanceService`."), Map.of("text", "Kết quả 1200 đồng.")))));
        var question = questionWithTurns(List.of(new Turn("user", "Cơ sở nào?"), new Turn("assistant", "Hoa Bằng")));

        assertThat(assistant.chat(MANAGER, question)).containsEntry("answer", "Đối chiếu báo cáo kinh doanh.\nKết quả 1200 đồng.");
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES)).status()).isEqualTo(429);
        verify(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void retriesAnUnhelpfulGreetingForBusinessQuestionsButAcceptsAnExplicitGreeting() throws Exception {
        respond(response(200, answer("Xin chào bạn")), response(200, answer("Lợi nhuận là 300 đồng.")),
            response(200, answer("Xin chào")));
        assertThat(assistant.chat(MANAGER, SALES)).containsEntry("answer", "Lợi nhuận là 300 đồng.");
        var fresh = configure(true, "demo", "gemini-test");
        assertThat(fresh.chat(MANAGER, new Question(MONTH, BRANCH, "Chào trợ lý!", null))).containsEntry("answer", "Xin chào");
        verify(http, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void keepsStaffTenureDetailsInTheLocalDisplayAnswer() throws Exception {
        when(context.staffTenureAnswer(MANAGER, BRANCH)).thenReturn("Nhân viên có thâm niên cao nhất");
        respond(response(200, tools(call("read_staff_tenure", Map.of("branch_id", BRANCH.toString())))));
        var result = assistant.chat(MANAGER, SALES);
        assertThat(result).containsEntry("displayAnswer", "Nhân viên có thâm niên cao nhất");
        assertThat(result.get("answer").toString()).doesNotContain("Nhân viên có thâm niên cao nhất");
        verify(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void dispatchesOnlyReadOnlyReportToolsUsingTheirValidatedScope() throws Exception {
        var args = Map.<String, Object>of("branch_id", BRANCH.toString(), "start_date", DATE, "end_date", DATE,
            "start_month", MONTH, "end_month", MONTH, "month", MONTH, "kind", "ROOM_COMBO", "include_branch_months", true);
        when(context.staffHeadcount(MANAGER, BRANCH)).thenReturn(facts("ACTIVE"));
        when(context.workforceActivity(MANAGER, BRANCH, DATE, DATE)).thenReturn(facts("INACTIVE"));
        when(context.dailyReport(MANAGER, DATE, DATE, BRANCH)).thenReturn(facts("CLOSED"));
        when(context.popularity(MANAGER, "ROOM_COMBO", MONTH, MONTH, BRANCH, 10)).thenReturn(facts("ROOM_COMBO"));
        when(context.reports(MANAGER, MONTH, MONTH, BRANCH, true)).thenReturn(facts("FNB_ITEM"));
        respond(response(200, tools(call("read_staff_headcount", args), call("read_workforce_activity", args),
            call("read_daily_business_report", args), call("read_popularity", args), call("read_business_snapshot", args),
            call("read_business_reports", args))), response(200, answer("Đã đối chiếu báo cáo.")));

        assertThat(assistant.chat(MANAGER, SALES)).containsEntry("answer", "Đã đối chiếu báo cáo.");
        verify(context).staffHeadcount(MANAGER, BRANCH);
        verify(context).workforceActivity(MANAGER, BRANCH, DATE, DATE);
        verify(context).dailyReport(MANAGER, DATE, DATE, BRANCH);
        verify(context).popularity(MANAGER, "ROOM_COMBO", MONTH, MONTH, BRANCH, 10);
        verify(context, times(2)).snapshot(MANAGER, MONTH, BRANCH);
        verify(context).reports(MANAGER, MONTH, MONTH, BRANCH, true);
    }

    @Test
    void rejectsToolRequestsPastTheBudget() throws Exception {
        var calls = java.util.Collections.nCopies(7, call("read_staff_headcount", Map.of()));
        respond(response(200, payload("STOP", calls)));
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES)))
            .hasMessageContaining("cần nhiều bước");
        verify(context, never()).staffHeadcount(any(), any());
    }

    @Test
    void rejectsInvalidToolArgumentsAndRecoversWithAPlainAnswer() throws Exception {
        respond(response(200, tools(call("read_staff_headcount", Map.of("branch_id", "invalid")),
            call("unrecognized_report", Map.of()), call("read_staff_headcount", Map.of("branch_id", " ")))),
            response(200, answer("Không có số liệu cơ sở cụ thể.")));
        when(context.staffHeadcount(MANAGER, null)).thenReturn(facts("CINEMA"));
        assertThat(assistant.chat(MANAGER, SALES)).containsEntry("answer", "Không có số liệu cơ sở cụ thể.");
        verify(context).staffHeadcount(MANAGER, null);
    }

    @ParameterizedTest
    @CsvSource({"429,429", "401,503", "418,502"})
    void translatesProviderStatuses(int status, int expected) throws Exception {
        respond(response(status, "{}"));
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES)).status()).isEqualTo(expected);
    }

    @Test
    void retriesOnlyOnceOnTransientProviderFailure() throws Exception {
        respond(response(503, "{}"), response(503, "{}"));
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES)).status()).isEqualTo(503);
        verify(http, times(2)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    static Stream<Arguments> providerFailureBodies() {
        return Stream.of(Arguments.of("{", "Phản hồi AI không hợp lệ"),
            Arguments.of(payload("SAFETY", List.of()), "chưa thể trả lời"),
            Arguments.of(payload("MAX_TOKENS", List.of(Map.of("text", "Một phần"))), "chưa hoàn tất"),
            Arguments.of(payload("STOP", List.of(Map.of("text", " "))), "chưa trả về nội dung"));
    }

    @ParameterizedTest
    @MethodSource("providerFailureBodies")
    void rejectsInvalidOrIncompleteProviderAnswers(String body, String reason) throws Exception {
        respond(response(200, body));
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES))).hasMessageContaining(reason);
    }

    @Test
    void treatsAnOversizedSnapshotAsARequestErrorBeforeContactingProvider() {
        when(context.snapshot(MANAGER, MONTH, BRANCH)).thenReturn(facts("z".repeat(61000)));
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES)).status()).isEqualTo(400);
        verifyNoInteractions(http);
    }

    @Test
    void distinguishesProviderTimeoutFromConnectionFailure() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new HttpTimeoutException("slow"), new IOException("unreachable"));
        assertThat(assertThrows(AuthFailure.class, () -> assistant.chat(MANAGER, SALES)).status()).isEqualTo(504);
        var fresh = configure(true, "demo", "gemini-test");
        assertThat(assertThrows(AuthFailure.class, () -> fresh.chat(MANAGER, SALES)).status()).isEqualTo(502);
    }

    private BusinessAssistantService configure(boolean enabled, String key, String model) {
        var builder = mock(HttpClient.Builder.class, RETURNS_SELF);
        when(builder.build()).thenReturn(http);
        try (var clients = mockStatic(HttpClient.class)) {
            clients.when(HttpClient::newBuilder).thenReturn(builder);
            return new BusinessAssistantService(context, JSON, enabled, key, model);
        }
    }

    private static Question questionWithTurns(List<Turn> turns) { return new Question(MONTH, BRANCH, SALES.message(), turns); }

    private static Map<String, Object> facts(String status) {
        return new LinkedHashMap<>(Map.of("totals", List.of(Map.of("status", status, "revenue", 1200))));
    }

    private static Map<String, Object> call(String name, Map<String, Object> args) {
        return Map.of("functionCall", Map.of("name", name, "args", args, "id", name));
    }

    @SafeVarargs
    private static String tools(Map<String, Object>... calls) { return payload("STOP", List.of(calls)); }

    private static String answer(String text) { return payload("STOP", List.of(Map.of("text", text))); }

    private static String payload(String reason, List<Map<String, Object>> parts) {
        return JSON.writeValueAsString(Map.of("candidates", List.of(Map.of("finishReason", reason,
            "content", Map.of("role", "model", "parts", parts)))));
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    @SafeVarargs
    @SuppressWarnings("unchecked")
    private final void respond(HttpResponse<String> first, HttpResponse<String>... next) throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(first, next);
    }
}
