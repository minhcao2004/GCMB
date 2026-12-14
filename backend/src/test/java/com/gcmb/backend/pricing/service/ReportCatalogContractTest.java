package com.gcmb.backend.pricing.service;
import com.gcmb.backend.pricing.dto.*;
import com.gcmb.backend.pricing.repository.RoomCatalogRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportCatalogContractTest {
 static final UUID TYPE=UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
 static final UUID MUSIC=UUID.fromString("67a13503-e5d5-43fc-80dc-8b6f917c1ef0");
 static final UUID PREVIOUS=UUID.fromString("39ac927b-d8a7-4685-a1e5-818197642048");
 static Stream<Arguments> comboUpdates(){return Stream.of(Arguments.of("CPM-048",new PriceCommand(TYPE,"CB-QUEEN-HB-EDIT","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0)),
Arguments.of("CPM-051",new PriceCommand(TYPE,"CIN_C1_QN","Gói combo phòng Queen hai giờ tại cơ sở Hoa Bằng kèm thời gian ưu đãi — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định.","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0)),
Arguments.of("CPM-056",new PriceCommand(TYPE,"CIN_C1_QN","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",1,0,1440,new BigDecimal("236000"),0,0)),
Arguments.of("CPM-060",new PriceCommand(TYPE,"CIN_C1_QN","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,1380,420,new BigDecimal("236000"),0,0)),
Arguments.of("CPM-061",new PriceCommand(TYPE,"CIN_C1_QN","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,420,420,new BigDecimal("236000"),0,0)),
Arguments.of("CPM-062",new PriceCommand(TYPE,"CIN_C1_QN","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("236000"),0,0)),
Arguments.of("CPM-068",new PriceCommand(TYPE,"CIN_C1_QN","Combo Queen 2 giờ Hoa Bằng","Gói phòng Queen 120 phút",120,0,1440,new BigDecimal("250000"),3,4)));}
 @ParameterizedTest(name="{0}") @MethodSource("comboUpdates")
 void replacesComboVersion(String id,PriceCommand command){
  var repo=mock(RoomCatalogRepository.class);var service=new RoomCatalogService(repo);
  UUID selected=id.equals("CPM-062")?UUID.fromString("954db93c-3f00-3850-9e73-42a3edc64908"):PREVIOUS;
  var before=new PriceCatalogItem(PREVIOUS,"COMBO","CIN_C1_QN",TYPE,"Queen","Combo Queen","Gói Queen",120,0,1440,new BigDecimal("236000"),true,null,2,1);
  when(repo.findPrice(selected,"COMBO")).thenReturn(id.equals("CPM-062")?List.of():List.of(before));
  if(id.equals("CPM-062")){
    assertEquals("Không tìm thấy mức giá.",assertThrows(ResponseStatusException.class,()->service.updatePrice("COMBO",selected,command)).getReason());
    verify(repo).findPrice(selected,"COMBO");verifyNoMoreInteractions(repo);return;
  }
  when(repo.findRoomType(TYPE)).thenReturn(List.of(new RoomTypeView(TYPE,"RT-QN","Queen","CINEMA",4,"Ghế đôi",true)));
  when(repo.nextComboVersion("CIN_C1_QN")).thenReturn(2L);
  Map<String,Object> saved=new HashMap<>();
  doAnswer(c->{String[]keys={"id","code","version","type","mode","name","duration","price","from","to","drinks","food","description"};for(int i=0;i<keys.length;i++)saved.put(keys[i],c.getArgument(i));return null;}).when(repo).insertCombo(any(),any(),any(),any(),any(),any(),any(),any(),anyInt(),anyInt(),anyInt(),anyInt(),any());
  when(repo.findPrice(any(UUID.class),eq("COMBO"))).thenAnswer(c->{
   UUID key=c.getArgument(0);if(key.equals(PREVIOUS))return List.of(before);
   return List.of(new PriceCatalogItem(key,"COMBO",(String)saved.get("code"),(UUID)saved.get("type"),"Queen",(String)saved.get("name"),(String)saved.get("description"),(Integer)saved.get("duration"),(Integer)saved.get("from"),(Integer)saved.get("to"),(BigDecimal)saved.get("price"),true,null,(Integer)saved.get("drinks"),(Integer)saved.get("food")));
  });
  var after=service.updatePrice("COMBO",selected,command);
  assertNotEquals(before.id(),after.id());assertEquals("CIN_C1_QN",after.code());assertEquals(2L,saved.get("version"));assertEquals(TYPE,after.roomTypeId());
  assertEquals(command.name().trim(),after.name());assertEquals(command.description().trim(),after.description());assertEquals(command.durationMinutes(),after.durationMinutes());
  assertEquals(command.minuteFrom().equals(command.minuteTo())?0:command.minuteFrom(),after.minuteFrom());assertEquals(command.minuteFrom().equals(command.minuteTo())||command.minuteTo()==0?1440:command.minuteTo(),after.minuteTo());
  assertEquals(command.price(),after.price());assertEquals(command.includedFnbQuantity(),after.includedFnbQuantity());assertEquals(command.includedFoodQuantity(),after.includedFoodQuantity());
  if(id.equals("CPM-051"))assertEquals(200,after.name().length());
  var order=inOrder(repo);order.verify(repo).retireCombo(PREVIOUS);order.verify(repo).insertCombo(any(),eq("CIN_C1_QN"),eq(2L),eq(TYPE),eq("CINEMA"),eq(command.name().trim()),eq(command.durationMinutes()),eq(command.price()),eq(after.minuteFrom()),eq(after.minuteTo()),eq(command.includedFnbQuantity()),eq(command.includedFoodQuantity()),eq(command.description().trim()));
  assertEquals(new BigDecimal("236000"),before.price());assertEquals(2,before.includedFnbQuantity());assertEquals(1,before.includedFoodQuantity());
 }
 @ParameterizedTest(name="{0}") @ValueSource(strings={"RTM-001","RTM-011"})
 void rejectsNullRoomType(String id){var repo=mock(RoomCatalogRepository.class);var service=new RoomCatalogService(repo);var fail=assertThrows(ResponseStatusException.class,()->{if(id.equals("RTM-001"))service.createRoomType(null);else service.updateRoomType(TYPE,null);});assertEquals("Vui lòng bổ sung Mã hạng phòng.",fail.getReason());verifyNoInteractions(repo);}
 @ParameterizedTest(name="{0}") @ValueSource(strings={"RTM-018","RPM-025","RPM-026","RPM-027","CPM-045","CPM-046","CPM-047"})
 void readsCatalogWithExactFilters(String id){
  var repo=mock(RoomCatalogRepository.class);var service=new RoomCatalogService(repo);
  if(id.equals("RTM-018")){var expected=List.of(new RoomTypeView(MUSIC,"RT-MUSIC","Music Box","MUSIC_BOX",4,"Phòng hát",true),new RoomTypeView(TYPE,"RT-QN","Queen","CINEMA",4,"Ghế đôi",true));when(repo.findRoomTypes()).thenReturn(expected);assertSame(expected,service.roomTypes());verify(repo).findRoomTypes();}
  else if(id.startsWith("RPM")){UUID type=id.equals("RPM-025")?null:id.equals("RPM-026")?TYPE:MUSIC;boolean active=!id.equals("RPM-025");var expected=id.equals("RPM-027")?List.<PriceRuleView>of():List.of(new PriceRuleView(PREVIOUS,"BG-QN-HOURLY",2,TYPE,"Queen","Giá Queen",List.of(1,2,3,4,5,6,7),LocalDate.of(2026,11,1),null,0,1440,new BigDecimal("96000"),true));when(repo.findPriceRules(type,active)).thenReturn(expected);assertSame(expected,service.priceRules(type,active));verify(repo).findPriceRules(type,active);}
  else{UUID type=id.equals("CPM-045")?null:id.equals("CPM-046")?TYPE:MUSIC;boolean active=!id.equals("CPM-045");var expected=id.equals("CPM-047")?List.<PriceCatalogItem>of():List.of(new PriceCatalogItem(PREVIOUS,"COMBO","CIN_C1_QN",TYPE,"Queen","Combo Queen","Gói Queen",120,0,1440,new BigDecimal("236000"),true,null,2,1));when(repo.findPrices("COMBO",type,active)).thenReturn(expected);assertSame(expected,service.prices("COMBO",type,active));verify(repo).findPrices("COMBO",type,active);}
  verifyNoMoreInteractions(repo);
 }
 @ParameterizedTest(name="{0}") @ValueSource(strings={"RTM-024","RTM-026"})
 void deletesRoomTypeWithReferenceProtection(String id){
  UUID key=id.equals("RTM-024")?UUID.fromString("72fe9018-a475-33e7-97c2-0a0f081840b8"):TYPE;var repo=mock(RoomCatalogRepository.class);var service=new RoomCatalogService(repo);when(repo.lockRoomType(key)).thenReturn(true);
  if(id.equals("RTM-026")){doThrow(new DataIntegrityViolationException("referenced")).when(repo).deleteRoomType(key);var fail=assertThrows(ResponseStatusException.class,()->service.deleteRoomType(key));assertEquals(409,fail.getStatusCode().value());assertEquals("Không thể thực hiện cách xóa này vì sẽ làm mất hoặc thay đổi dữ liệu liên quan. Lịch sử nghiệp vụ và các bản ghi liên quan phải được giữ nguyên.",fail.getReason());}else service.deleteRoomType(key);
  var order=inOrder(repo);order.verify(repo).lockRoomType(key);order.verify(repo).roomTypeInUse(key);order.verify(repo).deleteRoomType(key);verifyNoMoreInteractions(repo);
 }
 @ParameterizedTest(name="RPM-046 referenced={0}") @ValueSource(booleans={false,true})
 void deletesPriceRuleUnlessReferenced(boolean referenced){var repo=mock(RoomCatalogRepository.class);var service=new RoomCatalogService(repo);UUID key=UUID.fromString("cbad5216-844d-3ebe-a2b7-ed33232eb85d");if(referenced)when(repo.deleteSharedPriceRule(key)).thenThrow(new DataIntegrityViolationException("invoice"));else when(repo.deleteSharedPriceRule(key)).thenReturn(1);if(referenced){var fail=assertThrows(ResponseStatusException.class,()->service.deletePriceRule(key));assertEquals(409,fail.getStatusCode().value());assertEquals("Không thể xóa quy tắc giá vì đã được dùng trong hóa đơn.",fail.getReason());}else service.deletePriceRule(key);verify(repo).deleteSharedPriceRule(key);verifyNoMoreInteractions(repo);}
 @org.junit.jupiter.api.Test void preventsDuplicateRetry(){
  var repo=mock(RoomCatalogRepository.class);var service=new RoomCatalogService(repo);var used=new AtomicBoolean();when(repo.activePriceRuleCodeExists("QN-RETRY")).thenAnswer(c->used.get());when(repo.findRoomType(TYPE)).thenReturn(List.of(new RoomTypeView(TYPE,"RT-QN","Queen","CINEMA",4,"Ghế đôi",true)));when(repo.nextPriceRuleVersion("QN-RETRY")).thenReturn(1);
  var command=new PriceRuleCommand("QN-RETRY","Giá giờ ngày thường phòng Queen Hoa Bằng",TYPE,List.of(1,2,3,4,5,6,7),LocalDate.of(2026,11,1),null,0,1440,new BigDecimal("96000"));
  doAnswer(c->{used.set(true);return null;}).when(repo).insertPriceRule(any(),eq("QN-RETRY"),eq(1),eq(TYPE),eq(command.name()),eq(command.validFrom()),isNull(),eq(0),eq(1440),eq(command.weekdays()),eq(command.hourlyPrice()));
  when(repo.findPriceRule(any())).thenAnswer(c->List.of(new PriceRuleView(c.getArgument(0),"QN-RETRY",1,TYPE,"Queen",command.name(),command.weekdays(),command.validFrom(),null,0,1440,command.hourlyPrice(),true)));
  assertEquals("QN-RETRY",service.createPriceRule(command).code());var fail=assertThrows(ResponseStatusException.class,()->service.createPriceRule(command));assertEquals(409,fail.getStatusCode().value());assertEquals("Mã quy tắc giá “QN-RETRY” đã tồn tại trong hệ thống. Vui lòng nhập mã khác.",fail.getReason());
  verify(repo).insertPriceRule(any(),eq("QN-RETRY"),eq(1),eq(TYPE),eq(command.name()),eq(command.validFrom()),isNull(),eq(0),eq(1440),eq(command.weekdays()),eq(command.hourlyPrice()));
 }
}
