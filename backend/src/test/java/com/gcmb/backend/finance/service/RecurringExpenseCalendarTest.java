package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecurringExpenseCalendarTest {
    @ParameterizedTest(name = "FIN-043 | due month {0}, configured day {1}")
    @CsvSource({"2026-11,15,2026-11-15", "2026-02,31,2026-02-28", "2028-02,31,2028-02-29"})
    void resolvesScheduledDueDate(YearMonth dueMonth, int dueDay, LocalDate expected) {
        assertEquals(expected, RecurringExpenseCalendar.dueDate(dueMonth, dueDay));
    }

    @ParameterizedTest(name = "FIN-044 | due month {0}, accounting mode {1}")
    @CsvSource({"2026-11,SAME_MONTH,2026-11-01", "2027-01,PREVIOUS_MONTH,2026-12-01"})
    void resolvesAccountingMonth(YearMonth dueMonth, String mode, LocalDate expected) {
        assertEquals(expected, RecurringExpenseCalendar.periodMonth(dueMonth, mode));
    }

    @ParameterizedTest(name = "FIN-045 | accounting month {0}, term end {1}")
    @CsvSource({"2026-10-01,2027-01-01,false", "2026-11-01,2027-01-01,true", "2027-01-01,2027-01-01,true",
        "2027-02-01,2027-01-01,false", "2027-02-01,,true"})
    void checksInclusiveTerm(LocalDate periodMonth, LocalDate endMonth, boolean expected) {
        assertEquals(expected, RecurringExpenseCalendar.withinTerm(periodMonth, LocalDate.of(2026, 11, 1), endMonth));
    }
}
