package com.gcmb.backend.finance.service;

import static com.gcmb.backend.finance.service.OperatingPolicyService.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.finance.repository.OperatingPolicyRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OperatingPolicyRulesTest {
    private static final Identity EXECUTIVE = new Identity(UUID.randomUUID(), "executive", "HEAD_OFFICE_MANAGER", "/qlcc", null, null);
    private static final UUID VERSION = UUID.randomUUID();
    private static final LocalDate TODAY = LocalDate.now(FinancialPeriodService.ZONE);
    private final OperatingPolicyRepository repository = mock(OperatingPolicyRepository.class);
    private final FinanceAccess access = mock(FinanceAccess.class);
    private final OperatingPolicyService service = new OperatingPolicyService(repository, access);

    @ParameterizedTest
    @ValueSource(strings = {"NIGHT_SHIFT_PREMIUM", "PAYMENT_APPROVAL_LIMIT", "ATTENDANCE_REWARD"})
    void locksTheCurrentPolicyVersionAndPersistsTheNewEffectiveValue(String key) {
        var effective = ATTENDANCE_REWARD.equals(key) ? TODAY.plusMonths(1).withDayOfMonth(1)
            : NIGHT_SHIFT_PREMIUM.equals(key) ? TODAY.plusDays(1) : TODAY;
        var hours = ATTENDANCE_REWARD.equals(key) ? new BigDecimal("100.0") : null;
        var history = List.<Map<String, Object>>of(Map.of("key", key));
        when(repository.latestId(key)).thenReturn(VERSION);
        when(repository.history()).thenReturn(history);

        assertThat(service.update(EXECUTIVE, key, BigDecimal.TEN, hours, effective, "  Theo chính sách mới  ", VERSION)).isSameAs(history);
        verify(access).role(EXECUTIVE, "HEAD_OFFICE_MANAGER");
        var order = inOrder(repository);
        order.verify(repository).lock(key);
        order.verify(repository).latestId(key);
        order.verify(repository).insert(key, BigDecimal.TEN, hours == null ? null : 100, effective, EXECUTIVE.id(), "Theo chính sách mới");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.5", "1000000000000", "null"})
    void refusesNegativeFractionalMissingAndOversizedAmounts(String text) {
        var amount = "null".equals(text) ? null : new BigDecimal(text);
        assertThat(failure(PAYMENT_APPROVAL_LIMIT, amount, null, TODAY, "Lý do", VERSION)).contains("Số tiền phải là số nguyên");
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "745", "1.5", "null"})
    void validatesAttendanceThresholdBeforeLocking(String text) {
        var threshold = "null".equals(text) ? null : new BigDecimal(text);
        assertThat(failure(ATTENDANCE_REWARD, BigDecimal.ONE, threshold, TODAY.plusMonths(1).withDayOfMonth(1), "Lý do", VERSION))
            .contains("1 đến 744 giờ");
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @CsvSource({"NIGHT_SHIFT_PREMIUM,0,ngày mai", "ATTENDANCE_REWARD,0,đầu tháng sau", "PAYMENT_APPROVAL_LIMIT,-1,quá khứ"})
    void checksEffectiveDatesPerPolicy(String key, int offset, String text) {
        assertThat(failure(key, BigDecimal.ONE, BigDecimal.TEN, TODAY.plusDays(offset), "Lý do", VERSION)).contains(text);
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsUnknownPolicyBadReasonAndStaleRevision() {
        assertThat(failure("OTHER", BigDecimal.ONE, null, TODAY, "Lý do", VERSION)).contains("Chính sách không hợp lệ");
        for (String reason : new String[] {null, "  ", "x".repeat(501)}) {
            assertThat(failure(PAYMENT_APPROVAL_LIMIT, BigDecimal.ONE, null, TODAY, reason, VERSION)).contains("500 ký tự");
        }
        when(repository.latestId(PAYMENT_APPROVAL_LIMIT)).thenReturn(UUID.randomUUID());
        assertThat(failure(PAYMENT_APPROVAL_LIMIT, BigDecimal.ONE, null, TODAY, "Lý do", null)).contains("Chính sách đã thay đổi");
        assertThat(failure(PAYMENT_APPROVAL_LIMIT, BigDecimal.ONE, null, TODAY, "Lý do", VERSION)).contains("Chính sách đã thay đổi");
        verify(repository, never()).insert(any(), any(), any(), any(), any(), any());
    }

    @Test
    void readsThePolicyAtTheCorrectBusinessDate() {
        when(repository.amountAt(PAYMENT_APPROVAL_LIMIT, TODAY)).thenReturn(BigDecimal.TEN);
        when(repository.amountAt(NIGHT_SHIFT_PREMIUM, TODAY)).thenReturn(BigDecimal.ONE);
        assertThat(service.paymentLimitForNewRequest()).isEqualTo(BigDecimal.TEN);
        assertThat(service.amountAt(NIGHT_SHIFT_PREMIUM, TODAY)).isEqualTo(BigDecimal.ONE);
        service.attendanceRewardForMonth(TODAY);
        verify(repository).attendanceRewardAt(ATTENDANCE_REWARD, TODAY.withDayOfMonth(1));
        verify(repository).lock(PAYMENT_APPROVAL_LIMIT);
    }

    private String failure(String key, BigDecimal amount, BigDecimal hours, LocalDate date, String reason, UUID revision) {
        return assertThrows(AuthFailure.class, () -> service.update(EXECUTIVE, key, amount, hours, date, reason, revision)).getMessage();
    }
}
