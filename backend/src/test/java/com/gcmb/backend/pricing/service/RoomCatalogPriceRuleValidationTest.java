/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm thử dữ liệu đầu vào khi tạo quy tắc giá phòng.
 */
package com.gcmb.backend.pricing.service;

import com.gcmb.backend.pricing.dto.PriceRuleCommand;
import com.gcmb.backend.pricing.repository.RoomCatalogRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class RoomCatalogPriceRuleValidationTest {
    private static final UUID QUEEN_ID = UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");

    @Mock RoomCatalogRepository repository;

    static Stream<Arguments> invalidCreateInputs() {
        return Stream.of(
            Arguments.of("RPM-002", 1, new PriceRuleCommand("A", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Mã quy tắc giá phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("RPM-002", 2, new PriceRuleCommand("GIA-GIO-CINEMA-HOA-BANG-PHONG-QUEEN-NGAY-THUONG-KHUNG-SO-0003", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Mã quy tắc giá phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("RPM-003", 1, new PriceRuleCommand("A A", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Mã quy tắc giá phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("RPM-003", 2, new PriceRuleCommand("HẠNG", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Mã quy tắc giá phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("RPM-003", 3, new PriceRuleCommand("A@A", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Mã quy tắc giá phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("RPM-004", 1, new PriceRuleCommand("BG-QUEEN-HB-004", null, QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Vui lòng bổ sung Tên quy tắc giá."),
            Arguments.of("RPM-004", 2, new PriceRuleCommand("BG-QUEEN-HB-004", "", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2025-11-27"), null,
                0, 1440, new BigDecimal("96000")),
                "Vui lòng bổ sung Tên quy tắc giá."),
            Arguments.of("RPM-004", 3, new PriceRuleCommand("BG-QUEEN-HB-004", "   ", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2025-11-27"), null,
                0, 1440, new BigDecimal("96000")),
                "Vui lòng bổ sung Tên quy tắc giá."),
            Arguments.of("RPM-006", 1, new PriceRuleCommand("BG-QUEEN-HB-006", "Bảng giá giờ phòng Queen Hoa Bằng áp dụng các ngày trong tuần — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hiện hành", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Tên quy tắc giá chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("RPM-008", 1, new PriceRuleCommand("BG-QUEEN-HB-008", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                null, LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Vui lòng chọn ít nhất một ngày trong tuần áp dụng mức giá này."),
            Arguments.of("RPM-008", 2, new PriceRuleCommand("BG-QUEEN-HB-008", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000")),
                "Vui lòng chọn ít nhất một ngày trong tuần áp dụng mức giá này."),
            Arguments.of("RPM-010", 1, new PriceRuleCommand("BG-QUEEN-HB-010", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), null, null,
                0, 1440, new BigDecimal("96000")),
                "Vui lòng bổ sung Ngày bắt đầu."),
            Arguments.of("RPM-013", 1, new PriceRuleCommand("BG-QUEEN-HB-013", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), LocalDate.parse("2026-10-31"),
                0, 1440, new BigDecimal("96000")),
                "Ngày kết thúc hiệu lực phải bằng hoặc sau ngày bắt đầu hiệu lực."),
            Arguments.of("RPM-015", 1, new PriceRuleCommand("BG-QUEEN-HB-015", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                -1, 1440, new BigDecimal("96000")),
                "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-015", 2, new PriceRuleCommand("BG-QUEEN-HB-015", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                1440, 1440, new BigDecimal("96000")),
                "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-015", 3, new PriceRuleCommand("BG-QUEEN-HB-015", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, -1, new BigDecimal("96000")),
                "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-015", 4, new PriceRuleCommand("BG-QUEEN-HB-015", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1441, new BigDecimal("96000")),
                "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-018", 1, new PriceRuleCommand("BG-QUEEN-HB-018", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("-1")),
                "Đơn giá phải lớn hơn hoặc bằng 0."),
            Arguments.of("RPM-019", 1, new PriceRuleCommand("BG-QUEEN-HB-019", "Giá giờ ngày thường phòng Queen Hoa Bằng", QUEEN_ID,
                List.of(1, 2, 3, 4, 5, 6, 7), LocalDate.parse("2026-11-01"), null,
                0, 1440, new BigDecimal("96000.5")),
                "Đơn giá phải là số tiền nguyên đồng, không có phần thập phân.")
        );
    }

    @ParameterizedTest(name = "{0} | biến thể {1}")
    @MethodSource("invalidCreateInputs")
    void rejectsInvalidPriceRule(String testCaseId, int variant, PriceRuleCommand command, String reason) {
        var service = new RoomCatalogService(repository);

        var failure = assertThrows(ResponseStatusException.class, () -> service.createPriceRule(command));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(reason, failure.getReason());
        verifyNoInteractions(repository);
    }
}
