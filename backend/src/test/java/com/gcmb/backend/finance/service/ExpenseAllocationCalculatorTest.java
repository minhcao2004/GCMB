package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ExpenseAllocationCalculatorTest {
    @Test
    @DisplayName("FIN-016 | Allocate projector maintenance cost over 12 months")
    void allocatesWholeDongAndRemainder() {
        var allocations = ExpenseAllocationCalculator.calculate(new BigDecimal("1000001"), 12);

        assertEquals(IntStream.rangeClosed(1, 12).boxed().toList(),
            allocations.stream().map(ExpenseAllocationCalculator.Line::sequence).toList());
        assertEquals(List.of(83334L, 83334L, 83334L, 83334L, 83334L, 83333L, 83333L, 83333L,
            83333L, 83333L, 83333L, 83333L), allocations.stream().map(ExpenseAllocationCalculator.Line::amount).toList());
        assertEquals(1000001L, allocations.stream().mapToLong(ExpenseAllocationCalculator.Line::amount).sum());
    }
}
