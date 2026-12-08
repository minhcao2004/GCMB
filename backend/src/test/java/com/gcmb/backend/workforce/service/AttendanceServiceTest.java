package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.workforce.repository.AttendanceRepository;
import com.gcmb.backend.workforce.repository.ShiftRepository;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AttendanceServiceTest {
    @Test
    @DisplayName("SHM-058 | Xem công ca sáng tại Hoa Bằng ngày 26/11/2026")
    void dailyReturnsRequestedDate() {
        var attendance = mock(AttendanceRepository.class);
        var shifts = mock(ShiftRepository.class);
        var shiftService = mock(ShiftService.class);
        var service = new AttendanceService(attendance, shifts, shiftService);
        var branch = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
        var manager = new Identity(UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194"), "qlcs.hoabang",
            "BRANCH_MANAGER", "/", branch, "Hoa Bằng");
        var day = LocalDate.of(2026, 11, 26);
        var zone = ZoneId.of("Asia/Ho_Chi_Minh");
        var start = Timestamp.from(day.atTime(LocalTime.of(7, 0)).atZone(zone).toInstant());
        var end = Timestamp.from(day.atTime(LocalTime.NOON).atZone(zone).toInstant());
        var row = new HashMap<String, Object>(Map.of(
            "attendanceId", UUID.fromString("71f5fbc7-6cb5-349f-8824-6130a414f805"), "status", "WORKED",
            "startsAt", start, "endsAt", end, "actualIn", start, "actualOut", end,
            "workedMinutes", 300, "breakMinutes", 0));
        List<Map<String, Object>> issues = List.of(Map.of("status", "OPEN", "note", "Kiểm tra máy chấm công"));
        when(shiftService.scope(manager, false, true)).thenReturn(Map.of("name", "Hoa Bằng", "timezone", zone.toString(),
            "status", "ACTIVE"));
        when(attendance.rows(branch, day, day.plusDays(1))).thenReturn(List.of(row));
        when(attendance.issues(branch, day, day.plusDays(1))).thenReturn(issues);

        Map<String, Object> result = service.daily(manager, day);

        assertEquals(day.toString(), result.get("date"));
        assertEquals("Hoa Bằng", result.get("branchName"));
        var results = (List<?>) result.get("rows");
        assertEquals(1, results.size());
        var actual = (Map<?, ?>) results.get(0);
        assertEquals(start, actual.get("startsAt"));
        assertEquals(end, actual.get("endsAt"));
        assertEquals("WORKED", actual.get("status"));
        assertEquals(300, actual.get("workedMinutes"));
        assertEquals(true, actual.get("valid"));
        assertEquals(issues, result.get("issues"));
        verify(attendance).period(branch, day.withDayOfMonth(1), false);
        verify(attendance).rows(branch, day, day.plusDays(1));
        verify(attendance).issues(branch, day, day.plusDays(1));
        verifyNoMoreInteractions(attendance);
    }
}
