/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra tạo combo với Input đã đối chiếu Report 5.1.
 */
package com.gcmb.backend.pricing.service;

import com.gcmb.backend.pricing.dto.*;
import com.gcmb.backend.pricing.repository.RoomCatalogRepository;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ComboPackageServiceTest {
    static Stream<Arguments> reportCombos() {
        return Stream.of(
            Arguments.of("CPM-001", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-001", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-002", new PriceCommand(UUID.fromString("67a13503-e5d5-43fc-80dc-8b6f917c1ef0"), "CB-MUSIC-HB-002", "Combo Music Box 2 giờ Hoa Bằng", "Gói Music Box 120 phút", 120, 0, 1440, new BigDecimal("246000"), 0, 0), null),
            Arguments.of("CPM-003", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Mã combo."),
            Arguments.of("CPM-004", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "   ", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Mã combo."),
            Arguments.of("CPM-005", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "A", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Mã combo phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("CPM-006", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-007", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "COMBO-CINEMA-HOA-BANG-PHONG-QUEEN-HAI-GIO-NGAY-THUONG-SO-003", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-008", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "COMBO-CINEMA-HOA-BANG-PHONG-QUEEN-HAI-GIO-NGAY-THUONG-SO-0003", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Mã combo phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("CPM-009", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-a_01", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-010", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB 01", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Mã combo phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("CPM-011", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB@01", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Mã combo phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("CPM-012", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CPM-DUP-12", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Mã combo “CPM-DUP-12” đã tồn tại trong danh sách combo đang hoạt động. Vui lòng nhập mã khác."),
            Arguments.of("CPM-013", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-013", "", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Tên combo."),
            Arguments.of("CPM-014", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-014", "   ", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Tên combo."),
            Arguments.of("CPM-015", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-015", "A", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-016", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-016", "Gói combo phòng Queen hai giờ tại cơ sở Hoa Bằng kèm thời gian ưu đãi — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định ", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-017", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-017", "Gói combo phòng Queen hai giờ tại cơ sở Hoa Bằng kèm thời gian ưu đãi — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hX", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Tên combo chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("CPM-018", new PriceCommand(null, "CB-QUEEN-HB-018", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Hạng áp dụng."),
            Arguments.of("CPM-019", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-019", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", null, 0, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Thời lượng (phút)."),
            
            Arguments.of("CPM-021", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-021", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 0, 0, 1440, new BigDecimal("236000"), 0, 0), "Thời lượng phải lớn hơn 0."),
            Arguments.of("CPM-022", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-022", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 1, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-023", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-023", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, null, 0, 0), "Vui lòng bổ sung Giá combo."),
            Arguments.of("CPM-024", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-024", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("-1"), 0, 0), "Giá combo phải lớn hơn hoặc bằng 0."),
            Arguments.of("CPM-025", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-025", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("0"), 0, 0), null),
            Arguments.of("CPM-026", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-026", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000.5"), 0, 0), "Giá combo phải là số tiền nguyên đồng, không có phần thập phân."),
            Arguments.of("CPM-027", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-027", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("1"), 0, 0), null),
            Arguments.of("CPM-028", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-028", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, null, 1440, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Bắt đầu."),
            Arguments.of("CPM-029", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-029", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, null, new BigDecimal("236000"), 0, 0), "Vui lòng bổ sung Kết thúc."),
            Arguments.of("CPM-030", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-030", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-031", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-031", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 1439, 1440, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-032", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-032", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, -1, 1440, new BigDecimal("236000"), 0, 0), "Khung giờ áp dụng combo không hợp lệ."),
            Arguments.of("CPM-033", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-033", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 1440, 1440, new BigDecimal("236000"), 0, 0), "Khung giờ áp dụng combo không hợp lệ."),
            Arguments.of("CPM-034", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-034", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1441, new BigDecimal("236000"), 0, 0), "Khung giờ áp dụng combo không hợp lệ."),
            Arguments.of("CPM-035", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-035", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 1380, 420, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-036", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-036", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 420, 420, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-037", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CÓ_DẤU", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Mã combo phải có từ 2 đến 60 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-)."),
            Arguments.of("CPM-038", new PriceCommand(UUID.fromString("e863438a-07dc-396d-aab9-7abe1cbff9b5"), "CB-QUEEN-HB-038", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 0, 0), "Không tìm thấy hạng phòng."),
            Arguments.of("CPM-039", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-039", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 0, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-040", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-040", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 1380, 0, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-041", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-041", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, -1, new BigDecimal("236000"), 0, 0), "Khung giờ áp dụng combo không hợp lệ."),
            Arguments.of("CPM-042", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-042", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1, new BigDecimal("236000"), 0, 0), null),
            Arguments.of("CPM-043", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-043", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000.0"), 0, 0), null),
            Arguments.of("CPM-044", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"), "CB-QUEEN-HB-044", "Combo Queen 2 giờ Hoa Bằng", "Gói phòng Queen 120 phút", 120, 0, 1440, new BigDecimal("236000"), 2, 1), null)
        );
    }

    @ParameterizedTest(name = "{0} | tạo combo")
    @MethodSource("reportCombos")
    void createsOrRejectsComboWithReportInputs(String id, PriceCommand command, String expectedError) {
        RoomCatalogRepository repository = mock(RoomCatalogRepository.class);
        RoomCatalogService service = new RoomCatalogService(repository);
        if (expectedError != null && !id.equals("CPM-012") && !id.equals("CPM-038")) {
            ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.createPrice("COMBO", command.roomTypeId(), command));
            assertEquals(expectedError, failure.getReason(), id);
            verifyNoInteractions(repository);
            return;
        }
        if (id.equals("CPM-038")) {
            when(repository.findRoomType(command.roomTypeId())).thenReturn(List.of());
            ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.createPrice("COMBO", command.roomTypeId(), command));
            assertEquals(expectedError, failure.getReason());
            verify(repository, never()).insertCombo(any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any());
            return;
        }
        RoomTypeView room = new RoomTypeView(command.roomTypeId(), "RT-QN",
            "Phòng chiếu Queen Hoa Bằng", "CINEMA", 4, "Phòng chiếu ghế đôi", true);
        when(repository.findRoomType(command.roomTypeId())).thenReturn(List.of(room));
        if (id.equals("CPM-012")) {
            when(repository.countActiveCombos(command.code())).thenReturn(1);
            ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.createPrice("COMBO", command.roomTypeId(), command));
            assertEquals(expectedError, failure.getReason());
            verify(repository, never()).insertCombo(any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), any());
            return;
        }
        when(repository.nextComboVersion(command.code())).thenReturn(1L);
        Map<String,Object> saved = new HashMap<>();
        doAnswer(call -> {
            String[] keys = {"id","code","version","roomType","mode","name","duration","price","from","to","drinks","food","description"};
            for (int i=0; i<keys.length; i++) saved.put(keys[i], call.getArgument(i));
            return null;
        }).when(repository).insertCombo(any(), anyString(), any(), any(), anyString(), anyString(), any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), anyString());
        when(repository.findPrice(any(UUID.class), eq("COMBO"))).thenAnswer(call ->
            List.of(new PriceCatalogItem(call.getArgument(0), "COMBO", (String)saved.get("code"),
                command.roomTypeId(), room.name(), (String)saved.get("name"), (String)saved.get("description"),
                (Integer)saved.get("duration"), (Integer)saved.get("from"), (Integer)saved.get("to"),
                (BigDecimal)saved.get("price"), true, null, (Integer)saved.get("drinks"), (Integer)saved.get("food"))));

        PriceCatalogItem actual = service.createPrice("COMBO", command.roomTypeId(), command);

        assertEquals(command.code().trim().toUpperCase(Locale.ROOT), actual.code(), id);
        assertEquals(command.name().trim(), actual.name(), id);
        assertEquals(command.description().trim(), actual.description(), id);
        assertEquals(command.roomTypeId(), actual.roomTypeId(), id);
        assertEquals(command.durationMinutes(), actual.durationMinutes(), id);
        assertEquals(0, command.price().compareTo(actual.price()), id);
        boolean wholeDay = command.minuteFrom().equals(command.minuteTo());
        assertEquals(wholeDay ? 0 : command.minuteFrom(), actual.minuteFrom(), id);
        assertEquals(wholeDay || command.minuteTo()==0 ? 1440 : command.minuteTo(), actual.minuteTo(), id);
        assertEquals(command.includedFnbQuantity()==null ? 0 : command.includedFnbQuantity(), actual.includedFnbQuantity(), id);
        assertEquals(command.includedFoodQuantity()==null ? 0 : command.includedFoodQuantity(), actual.includedFoodQuantity(), id);
        assertTrue(actual.active(), id);
        verify(repository).insertCombo(any(), anyString(), any(), any(), anyString(), anyString(), any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), anyString());
    }

    static Stream<Arguments> invalidUpdates() {
        return Stream.of(
            Arguments.of("CPM-049", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-049",null,"Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0), "Vui lòng bổ sung Tên combo."),
            Arguments.of("CPM-050", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-050","   ","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0), "Vui lòng bổ sung Tên combo."),
            Arguments.of("CPM-052", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-052","Gói combo phòng Queen hai giờ tại cơ sở Hoa Bằng kèm thời gian ưu đãi — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hX","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0), "Tên combo chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("CPM-053", new PriceCommand(null,"CIN_C1_QN","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0), "Vui lòng bổ sung Hạng áp dụng."),
            Arguments.of("CPM-054", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-054","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",0,0,1440,new BigDecimal("236000"),0,0), "Thời lượng phải lớn hơn 0."),
            
            Arguments.of("CPM-057", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-057","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,null,0,0), "Vui lòng bổ sung Giá combo."),
            Arguments.of("CPM-058", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-058","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("-1"),0,0), "Giá combo phải lớn hơn hoặc bằng 0."),
            Arguments.of("CPM-059", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-059","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("250000.5"),0,0), "Giá combo phải là số tiền nguyên đồng, không có phần thập phân."),
            Arguments.of("CPM-063", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-063","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",null,0,1440,new BigDecimal("236000"),0,0), "Vui lòng bổ sung Thời lượng (phút)."),
            Arguments.of("CPM-064", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-064","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,null,1440,new BigDecimal("236000"),0,0), "Vui lòng bổ sung Bắt đầu."),
            Arguments.of("CPM-065", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-065","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,null,new BigDecimal("236000"),0,0), "Vui lòng bổ sung Kết thúc."),
            Arguments.of("CPM-066", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-066","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,-1,1440,new BigDecimal("236000"),0,0), "Khung giờ áp dụng combo không hợp lệ."),
            Arguments.of("CPM-067", new PriceCommand(UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),"CB-QUEEN-HB-067","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1441,new BigDecimal("236000"),0,0), "Khung giờ áp dụng combo không hợp lệ.")
        );
    }

    @ParameterizedTest(name="{0} | cập nhật combo không hợp lệ")
    @MethodSource("invalidUpdates")
    void rejectsInvalidComboUpdate(String id, PriceCommand command, String message) {
        RoomCatalogRepository repository=mock(RoomCatalogRepository.class);
        RoomCatalogService service=new RoomCatalogService(repository);

        ResponseStatusException failure=assertThrows(ResponseStatusException.class,
            () -> service.updatePrice("COMBO",UUID.fromString("39ac927b-d8a7-4685-a1e5-818197642048"),command));

        assertEquals(message,failure.getReason(),id);
        verifyNoInteractions(repository);
    }


    static Stream<Arguments> deletions() {
        return Stream.of(
            Arguments.of("CPM-069",UUID.fromString("b2acb9cf-364e-3b08-bc60-d3c4778bbb4b"),true,false),
            Arguments.of("CPM-070",UUID.fromString("61d52d39-e612-3198-8ae4-489b8054c7e2"),false,false),
            Arguments.of("CPM-071",UUID.fromString("33baeb99-6b0c-3d2f-98c5-70a08523e81f"),false,false),
            Arguments.of("CPM-072",UUID.fromString("39ac927b-d8a7-4685-a1e5-818197642048"),true,true)
        );
    }

    @ParameterizedTest(name="{0} | xóa combo")
    @MethodSource("deletions")
    void deletesOnlyUnreferencedCombo(String id, UUID comboId, boolean active, boolean referenced) {
        RoomCatalogRepository repository=mock(RoomCatalogRepository.class);
        RoomCatalogService service=new RoomCatalogService(repository);
        UUID type=UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
        PriceCatalogItem item=new PriceCatalogItem(comboId,"COMBO","CIN_C1_QN",type,"Queen",
            "Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),active);
        when(repository.findPrice(comboId,"COMBO")).thenReturn(id.equals("CPM-071")?List.of():List.of(item));
        if(id.equals("CPM-071")) {
            ResponseStatusException failure=assertThrows(ResponseStatusException.class,()->service.deletePrice("COMBO",comboId));
            assertEquals("Không tìm thấy mức giá.",failure.getReason());
            verify(repository,never()).deleteCombo(any());
        } else if(referenced) {
            when(repository.deleteCombo(comboId)).thenThrow(new org.springframework.dao.DataIntegrityViolationException("booking reference"));
            ResponseStatusException failure=assertThrows(ResponseStatusException.class,()->service.deletePrice("COMBO",comboId));
            assertEquals("Không thể thực hiện cách xóa này vì sẽ làm mất hoặc thay đổi dữ liệu liên quan. Lịch sử nghiệp vụ và các bản ghi liên quan phải được giữ nguyên.",failure.getReason());
            verify(repository).deleteCombo(comboId);
        } else {
            when(repository.deleteCombo(comboId)).thenReturn(1);
            service.deletePrice("COMBO",comboId);
            verify(repository).findPrice(comboId,"COMBO");
            verify(repository).deleteCombo(comboId);
            verifyNoMoreInteractions(repository);
        }
    }

}
