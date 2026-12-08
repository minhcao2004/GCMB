/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra cấu hình và cập nhật quy tắc giá theo Report 5.1.
 */
package com.gcmb.backend.pricing.service;

import com.gcmb.backend.pricing.dto.*;
import com.gcmb.backend.pricing.repository.RoomCatalogRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PriceRuleLifecycleTest {
    private static final UUID TYPE=UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
    private static final UUID PREVIOUS=UUID.fromString("2ea8b79c-7dbe-4107-843c-c1eb7a67d629");
    static Stream<Arguments> commands() {
        return Stream.of(
            Arguments.of("RPM-001", false, new PriceRuleCommand("AA","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-001", false, new PriceRuleCommand("GIA-GIO-CINEMA-HOA-BANG-PHONG-QUEEN-NGAY-THUONG-KHUNG-SO-003","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-005", false, new PriceRuleCommand("BG-QUEEN-HB-005","Bảng giá giờ phòng Queen Hoa Bằng áp dụng các ngày trong tuần — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hiện hàn",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-007", false, new PriceRuleCommand("BG-QUEEN-HB-007","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-007", false, new PriceRuleCommand("BG-QUEEN-HB-007","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-009", false, new PriceRuleCommand("BG-QUEEN-HB-009","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(0),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Ngày áp dụng không hợp lệ."),
            Arguments.of("RPM-009", false, new PriceRuleCommand("BG-QUEEN-HB-009","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(8),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Ngày áp dụng không hợp lệ."),
            Arguments.of("RPM-009", false, new PriceRuleCommand("BG-QUEEN-HB-009","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,null,LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Vui lòng chọn ít nhất một ngày trong tuần áp dụng mức giá này."),
            Arguments.of("RPM-011", false, new PriceRuleCommand("BG-QUEEN-HB-011","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-012", false, new PriceRuleCommand("BG-QUEEN-HB-012","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),LocalDate.parse("2026-11-01"),0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-014", false, new PriceRuleCommand("BG-QUEEN-HB-014","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1,new BigDecimal("96000")), null),
            Arguments.of("RPM-014", false, new PriceRuleCommand("BG-QUEEN-HB-014","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,1439,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-016", false, new PriceRuleCommand("BG-QUEEN-HB-016","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,480,480,new BigDecimal("96000")), null),
            Arguments.of("RPM-017", false, new PriceRuleCommand("BG-QUEEN-HB-017","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("0")), null),
            Arguments.of("RPM-020", false, new PriceRuleCommand("BG-QUEEN-HB-020","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,720,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-021", false, new PriceRuleCommand(" qn-new "," Giá giờ lẻ mới ",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-022", false, new PriceRuleCommand("QN01","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Mã quy tắc giá “QN01” đã tồn tại trong hệ thống. Vui lòng nhập mã khác."),
            Arguments.of("RPM-023", false, new PriceRuleCommand("BG-QUEEN-HB-023","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Cấu hình giá bị trùng với Giá giờ lẻ Queen về hạng phòng, ngày áp dụng và khung giờ. Vui lòng điều chỉnh thời gian áp dụng."),
            Arguments.of("RPM-028", true, new PriceRuleCommand("BG-QN-HOURLY",null,TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Vui lòng bổ sung Tên quy tắc giá."),
            Arguments.of("RPM-028", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,null), "Vui lòng bổ sung Đơn giá."),
            Arguments.of("RPM-029", true, new PriceRuleCommand("BG-QN-HOURLY","Bảng giá giờ phòng Queen Hoa Bằng áp dụng các ngày trong tuần — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hiện hàn",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-030", true, new PriceRuleCommand("BG-QN-HOURLY","Bảng giá giờ phòng Queen Hoa Bằng áp dụng các ngày trong tuần — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hiện hànhX",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Tên quy tắc giá chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("RPM-031", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,List.of(),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Vui lòng chọn ít nhất một ngày trong tuần áp dụng mức giá này."),
            Arguments.of("RPM-031", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(0),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Ngày áp dụng không hợp lệ."),
            Arguments.of("RPM-031", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(8),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Ngày áp dụng không hợp lệ."),
            Arguments.of("RPM-031", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,null,LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Vui lòng chọn ít nhất một ngày trong tuần áp dụng mức giá này."),
            Arguments.of("RPM-032", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),null,null,0,1440,new BigDecimal("96000")), "Vui lòng bổ sung Ngày bắt đầu."),
            Arguments.of("RPM-033", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-034", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),LocalDate.parse("2026-11-01"),0,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-035", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),LocalDate.parse("2026-10-31"),0,1440,new BigDecimal("96000")), "Ngày kết thúc hiệu lực phải bằng hoặc sau ngày bắt đầu hiệu lực."),
            Arguments.of("RPM-036", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1,new BigDecimal("96000")), null),
            Arguments.of("RPM-036", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,1439,1440,new BigDecimal("96000")), null),
            Arguments.of("RPM-037", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,480,480,new BigDecimal("96000")), null),
            Arguments.of("RPM-038", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,-1,1440,new BigDecimal("96000")), "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-038", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,1440,1440,new BigDecimal("96000")), "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-038", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,-1,new BigDecimal("96000")), "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-038", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1441,new BigDecimal("96000")), "Khung giờ áp dụng không hợp lệ."),
            Arguments.of("RPM-039", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("0")), null),
            Arguments.of("RPM-040", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("-1")), "Đơn giá phải lớn hơn hoặc bằng 0."),
            Arguments.of("RPM-041", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000.5")), "Đơn giá phải là số tiền nguyên đồng, không có phần thập phân."),
            Arguments.of("RPM-043", true, new PriceRuleCommand("BG-QN-NEW","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Không thể đổi mã quy tắc khi đang sửa."),
            Arguments.of("RPM-044", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("96000")), "Không tìm thấy quy tắc giá."),
            Arguments.of("RPM-042", true, new PriceRuleCommand("BG-QN-HOURLY","Giá cập nhật",TYPE,Arrays.asList(1,2,3,4,5,6,7),LocalDate.parse("2026-11-01"),null,0,1440,new BigDecimal("120000")), null),
            Arguments.of("RPM-045", true, new PriceRuleCommand("BG-QN-HOURLY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,Arrays.asList(1, 2, 3, 4, 5, 6, 7),LocalDate.parse("2026-11-01"),null,720,1440,new BigDecimal("96000")), "Cấu hình giá bị trùng với Giá giờ lẻ Queen về hạng phòng, ngày áp dụng và khung giờ. Vui lòng điều chỉnh thời gian áp dụng.")
        );
    }

    @ParameterizedTest(name="{0} | update={1}")
    @MethodSource("commands")
    void savesOrRejectsRuleFromReport(String id, boolean update, PriceRuleCommand command, String message) {
        RoomCatalogRepository repository=mock(RoomCatalogRepository.class);
        RoomCatalogService service=new RoomCatalogService(repository);
        RoomTypeView room=new RoomTypeView(TYPE,"RT-QN","Queen","CINEMA",4,"Phòng Queen",true);
        when(repository.findRoomType(TYPE)).thenReturn(List.of(room));
        PriceRuleView previous=new PriceRuleView(PREVIOUS,"BG-QN-HOURLY",1,TYPE,"Queen","Giá giờ",
            List.of(1,2,3,4,5,6,7),LocalDate.of(2026,11,1),null,0,1440,new BigDecimal("96000"),true);
        UUID selectedId=id.equals("RPM-044")?UUID.fromString("6a98f311-efec-327f-a90f-355363d16120"):PREVIOUS;
        if(update)when(repository.findPriceRule(selectedId)).thenReturn(id.equals("RPM-044")?List.of():List.of(previous));
        when(repository.activePriceRuleCodeExists(anyString())).thenReturn(id.equals("RPM-022"));
        when(repository.overlappingPriceRuleName(any(),any(),any(),any(),anyInt(),anyInt(),any()))
            .thenReturn(Set.of("RPM-023","RPM-045").contains(id)?"Giá giờ lẻ Queen":null);
        if(message!=null) {
            ResponseStatusException failure=assertThrows(ResponseStatusException.class,
                () -> { if(update)service.updatePriceRule(selectedId,command);else service.createPriceRule(command); });
            assertEquals(message,failure.getReason(),id);
            verify(repository,never()).insertPriceRule(any(),any(),anyInt(),any(),any(),any(),any(),anyInt(),anyInt(),any(),any());
            verify(repository,never()).deactivatePriceRule(any());
            return;
        }
        when(repository.nextPriceRuleVersion(anyString())).thenReturn(update?2:1);
        Map<String,Object> saved=new HashMap<>();
        doAnswer(call -> {
            String[] keys={"id","code","version","type","name","from","to","minuteFrom","minuteTo","weekdays","price"};
            for(int i=0;i<keys.length;i++)saved.put(keys[i],call.getArgument(i));
            return null;
        }).when(repository).insertPriceRule(any(),anyString(),anyInt(),any(),anyString(),any(),any(),anyInt(),anyInt(),any(),any());
        when(repository.findPriceRule(any(UUID.class))).thenAnswer(call -> {
            UUID key=call.getArgument(0);
            if(key.equals(PREVIOUS))return List.of(previous);
            return List.of(new PriceRuleView(key,(String)saved.get("code"),(Integer)saved.get("version"),
                (UUID)saved.get("type"),"Queen",(String)saved.get("name"),(List<Integer>)saved.get("weekdays"),
                (LocalDate)saved.get("from"),(LocalDate)saved.get("to"),(Integer)saved.get("minuteFrom"),
                (Integer)saved.get("minuteTo"),(BigDecimal)saved.get("price"),true));
        });
        PriceRuleView actual=update?service.updatePriceRule(selectedId,command):service.createPriceRule(command);
        assertEquals(update?previous.code():command.code().trim().toUpperCase(Locale.ROOT),actual.code(),id);
        assertEquals(command.name().trim(),actual.name(),id);
        assertEquals(TYPE,actual.roomTypeId(),id);
        assertEquals(command.weekdays(),actual.weekdays(),id);
        assertEquals(command.validFrom(),actual.validFrom(),id);
        assertEquals(command.validTo(),actual.validTo(),id);
        assertEquals(command.minuteFrom().equals(command.minuteTo())?0:command.minuteFrom(),actual.minuteFrom(),id);
        assertEquals(command.minuteFrom().equals(command.minuteTo())||command.minuteTo()==0?1440:command.minuteTo(),actual.minuteTo(),id);
        assertEquals(0,command.hourlyPrice().compareTo(actual.hourlyPrice()),id);
        assertEquals(update?2:1,actual.version(),id);
        assertTrue(actual.active(),id);
        verify(repository).insertPriceRule(any(),anyString(),anyInt(),any(),anyString(),any(),any(),anyInt(),anyInt(),any(),any());
        if(update)verify(repository).deactivatePriceRule(PREVIOUS);
    }
}
