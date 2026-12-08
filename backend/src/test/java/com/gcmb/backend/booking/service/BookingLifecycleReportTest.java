package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos.*;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.*;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

/** Report 5.1: native unit tests; repository commands are verified without claiming SQL/commit coverage. */
class BookingLifecycleReportTest {
    static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"),
        TYPE=UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730"),
        ROOM=UUID.fromString("cec0740f-5b44-4d13-9c7b-2de627b23b5f"),
        BOOKING=UUID.fromString("74efaa8e-5131-3c90-8717-99efe14fb27b"),
        USER=UUID.fromString("00000000-0000-4000-8000-000000000004"),
        NEXT=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b"),
        ALLOCATION=UUID.fromString("543e3371-be0e-32ec-966b-32511bb04170"),
        CHARGE=UUID.fromString("c40c6c67-18c1-3e5b-a604-07ef20e16386"),
        COMBO=UUID.fromString("39ac927b-d8a7-4685-a1e5-818197642048");
    static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    static BigDecimal money(String v){return new BigDecimal(v);}
    static String sized(String text,int length){var value=text.repeat(length/text.length()+1).substring(0,length);return value.charAt(length-1)==' '?value.substring(0,length-1)+"n":value;}
    static final String SUSPENDED="Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.";
    static final String COMBO_ERROR="Combo Combo 1 · 2 giờ không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.";

    static class Fixture {
        final BookingRepository repo=mock(BookingRepository.class);
        final FoodOrderService food=mock(FoodOrderService.class);
        final FinancialPeriodService finance=mock(FinancialPeriodService.class);
        final BookingPricingService pricing=new BookingPricingService(repo);
        final BookingService service=new BookingService(repo,pricing,new ObjectMapper(),food,finance);
        final Identity actor=new Identity(USER,"builanhan","RECEPTIONIST","/",BRANCH,"Hoa Bằng");
        final LocalDate day=LocalDate.now(ZONE).plusDays(1);
        Instant start=day.atTime(18,0).atZone(ZONE).toInstant(), end=start.plusSeconds(7200);
        Fixture(){
            when(repo.branchScope(USER)).thenReturn(new BranchScope(BRANCH,"Hoa Bằng",ZONE));
            when(repo.lockBookingId(BOOKING,BRANCH)).thenReturn(BOOKING);
            when(repo.lockRoomType(TYPE)).thenReturn(new RoomTypeRow(TYPE,"RT-QN","Phòng Queen","CINEMA",4));
            when(repo.roomType(TYPE)).thenReturn(new RoomTypeRow(TYPE,"RT-QN","Phòng Queen","CINEMA",4));
            when(repo.roomTypes()).thenReturn(List.of(new RoomTypeRow(TYPE,"RT-QN","Phòng Queen","CINEMA",4)));
            when(repo.roomTypeName(TYPE)).thenReturn("Phòng Queen");
            when(repo.availableRooms(eq(BRANCH),eq(TYPE),any(),any())).thenReturn(List.of(room(ROOM,4)));
            when(repo.rooms(BRANCH)).thenReturn(List.of(room(ROOM,4)));
            when(repo.availableRoomsForEdit(eq(BRANCH),any(),any(),eq(BOOKING))).thenReturn(List.of(room(ROOM,4)));
            when(repo.lockAvailableRoom(ROOM,BRANCH)).thenReturn(room(ROOM,4));
            when(repo.lockAvailableRoom(NEXT,BRANCH)).thenReturn(room(NEXT,4));
            when(repo.insertAllocation(eq(BRANCH),eq(BOOKING),any(),any(),any(),eq(USER))).thenReturn(ALLOCATION);
            when(repo.pricingRules(eq(TYPE),eq(BRANCH),any(),any())).thenReturn(List.of(new PricingRule(CHARGE,
                "Giá giờ Hoa Bằng",BRANCH,day.minusDays(7),null,"ALL",null,0,1440,money("96000"),money("96000"),1,0,List.of(1,2,3,4,5,6,7))));
            when(repo.combo(COMBO,BRANCH)).thenReturn(combo(TYPE,0,1440));
            when(repo.combos(TYPE,BRANCH)).thenReturn(List.of(combo(TYPE,0,1440)));
            when(repo.insertBooking(eq(BRANCH),eq(TYPE),anyString(),anyString(),anyString(),anyInt(),anyString(),any(),any(),eq(40),eq(USER),nullable(String.class))).thenReturn(BOOKING);
            when(repo.depositBalance(BOOKING)).thenReturn(BigDecimal.ZERO);
            when(repo.depositReceivedAmount(BOOKING)).thenReturn(BigDecimal.ZERO);
            when(repo.depositForfeitedAmount(BOOKING)).thenReturn(BigDecimal.ZERO);
            when(repo.activeChargeTotal(BOOKING)).thenReturn(money("192000"));
            when(repo.comboGiftRequirements(BOOKING,BRANCH)).thenReturn(new BookingRepository.ComboGiftRequirements(0,0));
            row("CONFIRMED"); allocation("RESERVED");
            when(repo.charges(BOOKING)).thenReturn(List.of(charge()));
            when(repo.activeChargesForAllocation(ALLOCATION)).thenReturn(List.of(charge()));
        }
        RoomRow room(UUID id,int capacity){return new RoomRow(id,id.equals(ROOM)?"Q01":"Q02","Phòng Queen",capacity,"AVAILABLE",TYPE,"Phòng Queen");}
        ComboRow combo(UUID type,int from,int to){return new ComboRow(COMBO,"CIN_C1_QN",1,type,"Combo 1 · 2 giờ",120,money("236000"),money("71000"),money("96000"),day.minusDays(7).atStartOfDay(ZONE).toInstant(),null,2,1,from,to);}
        BookingRow row(String status){var row=new BookingRow(BOOKING,BRANCH,TYPE,"BK-"+day.toString().replace("-","")+"-0001","Nguyễn Minh An","0901234567",2,"FACEBOOK",start,end,"IN_HOUSE".equals(status)?start:null,null,status,null,null,40,USER,"Đặt phòng chiếu phim",start.minusSeconds(86400));when(repo.booking(BOOKING,BRANCH)).thenReturn(row);return row;}
        AllocationRow allocation(String state){var a=new AllocationRow(ALLOCATION,BOOKING,ROOM,TYPE,"Q01","Phòng Queen 01","Phòng Queen","AVAILABLE",start,end,state,null,start.minusSeconds(86400));when(repo.currentAllocationForUpdate(BOOKING)).thenReturn(a);when(repo.currentAllocation(BOOKING)).thenReturn(a);when(repo.allocations(BOOKING)).thenReturn(List.of(a));return a;}
        ChargeRow charge(){return new ChargeRow(CHARGE,ALLOCATION,"ROOM","Giá giờ Hoa Bằng",money("2"),money("96000"),money("192000"),"ACTIVE",CHARGE,null,"{\"pricingMode\":\"HOURLY\",\"hourlyPrice\":96000}",start.minusSeconds(86400));}
        CreateBookingRequest create(String name,String phone,int guests,String mode,Instant finish){return new CreateBookingRequest(null,TYPE,start,finish,mode,"COMBO".equals(mode)?COMBO:null,name,phone,"FACEBOOK","Đặt phòng chiếu phim",guests,BigDecimal.ZERO,null,null);}
        UpdateBookingRequest update(UUID room,Instant begin,Instant finish,String mode,UUID combo,String name,String phone,String note){return new UpdateBookingRequest(room,null,begin,finish,mode,combo,name,phone,note);}
        void deposit(){when(repo.lockDeposit(BOOKING)).thenReturn(CHARGE);when(repo.depositBalance(BOOKING)).thenReturn(money("57600"));when(repo.depositReceivedAmount(BOOKING)).thenReturn(money("57600"));when(repo.createDepositRefundRequest(eq(BRANCH),eq(BOOKING),eq(CHARGE),eq(money("57600")),anyString(),anyString(),anyString(),anyString(),eq(USER),isNull())).thenReturn(NEXT);}
        void noWrites(String...extra){var names=new HashSet<>(List.of("insertBooking","updateBooking","insertCharge","createDepositAccount","receiveDeposit","cancelBooking","forfeitDeposit","createDepositRefundRequest","setComboGiftQuantities","event"));names.addAll(List.of(extra));assertThat(mockingDetails(repo).getInvocations()).noneMatch(i->names.contains(i.getMethod().getName()));}
        BookingFailure failure(Runnable action,int status,String message){var e=assertThrows(BookingFailure.class,action::run);assertThat(e.status()).isEqualTo(status);assertThat(e.getMessage()).isEqualTo(message);return e;}
    }

    @Test void bkm001(){options();}
    @Test void bkm029(){options();}
    void options(){var f=new Fixture();var result=f.service.options(f.actor);assertThat(result.branchId()).isEqualTo(BRANCH);assertThat(result.timezone()).isEqualTo("Asia/Ho_Chi_Minh");assertThat(result.roomTypes()).singleElement().satisfies(t->{assertThat(t.code()).isEqualTo("RT-QN");assertThat(t.combos()).extracting(ComboOption::code).containsExactly("CIN_C1_QN");});verify(f.repo).combos(TYPE,BRANCH);f.noWrites("insertAllocation","releaseAllocation");}
    @Test void bkm008(){var f=new Fixture();when(f.repo.combo(COMBO,BRANCH)).thenReturn(f.combo(NEXT,0,1440));f.failure(()->f.pricing.quote(TYPE,BRANCH,ZONE,f.start,f.end,"COMBO",COMBO),400,COMBO_ERROR);f.noWrites();}
    @Test void bkm009(){var f=new Fixture();when(f.repo.combo(COMBO,BRANCH)).thenReturn(f.combo(TYPE,600,660));var start=f.day.atTime(12,0).atZone(ZONE).toInstant();f.failure(()->f.pricing.quote(TYPE,BRANCH,ZONE,start,start.plusSeconds(7200),"COMBO",COMBO),409,COMBO_ERROR);f.noWrites();}

    void created(int minutes,String mode,String name,String phone,int guests){var f=new Fixture();var finish=f.start.plusSeconds(minutes*60L);f.end=finish;f.row("CONFIRMED");when(f.repo.allocations(BOOKING)).thenReturn(List.of());var result=f.service.create(f.actor,f.create(name,phone,guests,mode,finish));verify(f.repo).insertBooking(eq(BRANCH),eq(TYPE),matches("BK-[0-9]{8}-[A-F0-9]{8}"),eq(name),eq(phone),eq(guests),eq("FACEBOOK"),eq(f.start),eq(finish),eq(40),eq(USER),eq("Đặt phòng chiếu phim"));var line=ArgumentCaptor.forClass(ChargeLine.class);verify(f.repo).insertCharge(eq(BOOKING),isNull(),line.capture());assertThat(line.getValue().amount()).isEqualByComparingTo("COMBO".equals(mode)?"236000":String.valueOf(minutes*1600));assertThat(line.getValue().pricingSnapshot()).containsEntry("pricingMode",mode);verify(f.repo).setComboGiftQuantities(BOOKING,"COMBO".equals(mode)?2:0,"COMBO".equals(mode)?1:0);verify(f.repo).createDepositAccount(BOOKING);verify(f.repo,never()).insertAllocation(any(),any(),any(),any(),any(),any());verify(f.repo,never()).receiveDeposit(any(),any(),any(),any(),any(),any());assertThat(result.booking().status()).isEqualTo("CONFIRMED");assertThat(result.booking().roomId()).isNull();}
    @Test void bkm011(){created(90,"HOURLY","Nguyễn Minh An","0901234567",2);}
    @Test void bkm012(){created(120,"HOURLY","Nguyễn Minh An","0901234567",2);}
    @Test void bkm013(){created(120,"COMBO","Nguyễn Minh An","0901234567",2);}
    @Test void bkm030(){created(120,"COMBO","Nguyễn Minh An","0901234567",2);}
    @Test void bkm016(){created(120,"HOURLY","Nguyễn Minh An","0901234567",2);}
    @Test void bkm017(){created(120,"HOURLY","Nguyễn Minh An","+84900003437",2);}
    @Test void bkm019(){created(120,"HOURLY","Nguyễn Minh An","0901234567",1);created(120,"HOURLY","Nguyễn Minh An","0901234567",4);}
    @Test void bkm094(){created(30,"HOURLY","Nguyễn Minh An","0901234567",2);}
    @Test void bkm015(){created(120,"HOURLY",sized("Nguyễn Minh An ",200),"0901234567",2);var f=new Fixture();f.failure(()->f.service.create(f.actor,f.create(sized("Nguyễn Minh An ",201),"0901234567",2,"HOURLY",f.end)),400,"Tên khách chỉ được chứa tối đa 200 ký tự.");f.noWrites();}
    @Test void bkm021(){var f=new Fixture();f.failure(()->f.service.create(f.actor,f.create("Nguyễn Minh An","0901234567",5,"HOURLY",f.end)),400,"Hạng phòng Phòng Queen chỉ phù hợp tối đa 4 khách. Vui lòng giảm số khách hoặc chọn hạng phòng khác.");f.noWrites();}
    @Test void bkm022(){noSuitableRoom();}
    @Test void bkm023(){noSuitableRoom();}
    void noSuitableRoom(){var f=new Fixture();when(f.repo.availableRooms(BRANCH,TYPE,f.start,f.end)).thenReturn(List.of());f.failure(()->f.service.create(f.actor,f.create("Nguyễn Minh An","0901234567",2,"HOURLY",f.end)),409,"Không còn phòng phù hợp thuộc hạng đã chọn trong khung giờ này. Vui lòng đổi thời gian hoặc hạng phòng.");f.noWrites();}
    @Test void bkm026(){var f=new Fixture();var q=f.pricing.quote(TYPE,BRANCH,ZONE,f.start,f.end,"HOURLY",null);assertThat(q.expectedAmount()).isEqualByComparingTo("192000");assertThat(q.charges()).singleElement().satisfies(c->assertThat(c.amount()).isEqualByComparingTo("192000"));f.noWrites();}

    void list(String status,String search,Boolean deposit,boolean empty){var f=new Fixture();f.deposit();var summary=f.service.detail(f.actor,BOOKING).booking();clearInvocations(f.repo);String normalized="ALL".equals(status)?null:status;when(f.repo.countBookings(BRANCH,normalized,f.day,f.day,ZONE,search,deposit)).thenReturn(empty?0L:1L);when(f.repo.findBookings(BRANCH,normalized,f.day,f.day,ZONE,search,deposit,0,10)).thenReturn(empty?List.of():List.of(summary));var page=f.service.list(f.actor,status,f.day,f.day,search,deposit,0,10);assertThat(page.totalElements()).isEqualTo(empty?0:1);assertThat(page.totalPages()).isEqualTo(empty?0:1);assertThat(page.items()).hasSize(empty?0:1);if(!empty)assertThat(page.items().get(0).id()).isEqualTo(BOOKING);if(Boolean.TRUE.equals(deposit))assertThat(page.items().get(0).depositReceivedAmount()).isEqualByComparingTo("57600");verify(f.repo).findBookings(BRANCH,normalized,f.day,f.day,ZONE,search,deposit,0,10);f.noWrites();}
    @Test void bkm031(){list("ALL",null,null,false);}
    @Test void bkm032(){list("CONFIRMED","Nguyễn Minh An",true,false);}
    @Test void bkm033(){list("ALL","Trần Thị Hoa",null,true);}
    @Test void bkm038(){list("ALL",null,null,false);}
    @Test void bkm034(){detail();}
    @Test void bkm037(){detail();}
    void detail(){var f=new Fixture();f.deposit();var d=f.service.detail(f.actor,BOOKING);assertThat(d.booking().status()).isEqualTo("CONFIRMED");assertThat(d.booking().roomId()).isEqualTo(ROOM);assertThat(d.booking().expectedAmount()).isEqualByComparingTo("192000");assertThat(d.allocations()).extracting(AllocationView::state).containsExactly("RESERVED");assertThat(d.charges()).singleElement().satisfies(c->assertThat(c.unitPrice()).isEqualByComparingTo("96000"));assertThat(d.deposit().balance()).isEqualByComparingTo("57600");verify(f.repo,never()).pricingRules(any(),any(),any(),any());f.noWrites();}

    void guestUpdate(String name,String phone,String note){var f=new Fixture();f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,name,phone,note));verify(f.repo).updateBooking(BOOKING,TYPE,name==null?"Nguyễn Minh An":name,phone==null?"0901234567":phone,f.start,f.end,note==null?"Đặt phòng chiếu phim":note);verify(f.repo,never()).releaseAllocation(any(),any());verify(f.repo,never()).insertAllocation(any(),any(),any(),any(),any(),any());verify(f.repo,never()).supersedeCharge(any());verify(f.repo,never()).insertCharge(any(),any(),any());verify(f.repo,never()).pricingRules(any(),any(),any(),any());verify(f.repo,never()).cancelPendingDepositPaymentRequests(any());}
    @Test void bkm039(){guestUpdate("Nguyễn Minh An","0987654321","Khách đổi số liên hệ");}
    @Test void bkm051(){guestUpdate("Nguyễn Minh An",null,null);}
    @Test void bkm040(){var f=new Fixture();f.service.update(f.actor,BOOKING,f.update(NEXT,f.start,f.end,null,null,null,null,null));verify(f.repo).releaseAllocation(ALLOCATION,"Thay đổi lịch đặt");verify(f.repo).hasRoomOverlap(NEXT,f.start,f.end,BOOKING,false);verify(f.repo).insertAllocation(BRANCH,BOOKING,NEXT,f.start,f.end,USER);}
    @Test void bkm041(){for(String status:List.of("CANCELLED","IN_HOUSE")){var f=new Fixture();f.row(status);f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,"Nguyễn Minh An",null,null)),409,"Không thể sửa thông tin đặt phòng vì booking đã bị hủy hoặc khách đã nhận phòng.");f.noWrites("releaseAllocation");}}
    @Test void bkm042(){var f=new Fixture();var start=f.start.minusSeconds(172800);f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,start,start.plusSeconds(7200),null,null,null,null,null)),400,"Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");f.noWrites("releaseAllocation");}
    @Test void bkm043(){for(int offset:List.of(0,-3600)){var f=new Fixture();f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,f.start,f.start.plusSeconds(offset),null,null,null,null,null)),400,"Thời gian kết thúc phải sau thời gian bắt đầu.");f.noWrites("releaseAllocation");}}
    @Test void bkm044(){var f=new Fixture();when(f.repo.lockAvailableRoom(NEXT,BRANCH)).thenReturn(null);when(f.repo.lockRoomForValidation(NEXT,BRANCH)).thenReturn(new RoomRow(NEXT,"Q02","Phòng Queen 02",4,"UNDER_MAINTENANCE",TYPE,"Phòng Queen"));f.failure(()->f.service.update(f.actor,BOOKING,f.update(NEXT,null,null,null,null,null,null,null)),409,"Phòng Q02 đang bảo trì và chưa thể sử dụng. Vui lòng chọn phòng khác.");f.noWrites("releaseAllocation");}
    @Test void bkm045(){var f=new Fixture();when(f.repo.hasRoomOverlap(NEXT,f.start,f.end,BOOKING,false)).thenReturn(true);f.failure(()->f.service.update(f.actor,BOOKING,f.update(NEXT,null,null,null,null,null,null,null)),409,"Phòng Q02 đã có booking trùng với thời gian sử dụng đã chọn. Vui lòng chọn phòng hoặc thời gian khác.");f.noWrites("insertAllocation");}
    @Test void bkm046(){var f=new Fixture();when(f.repo.lockAvailableRoom(NEXT,BRANCH)).thenReturn(f.room(NEXT,1));f.failure(()->f.service.update(f.actor,BOOKING,f.update(NEXT,null,null,null,null,null,null,null)),400,"Phòng Q02 chỉ phù hợp tối đa 1 khách. Vui lòng giảm số khách hoặc chọn phòng có sức chứa lớn hơn.");f.noWrites("releaseAllocation");}
    @Test void bkm047(){var f=new Fixture();when(f.repo.combo(COMBO,BRANCH)).thenReturn(f.combo(NEXT,0,1440));f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,"COMBO",COMBO,null,null,null)),400,COMBO_ERROR);f.noWrites("releaseAllocation");}
    @Test void bkm048(){guestUpdate(sized("Nguyễn Minh An ",200),null,null);var f=new Fixture();f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,sized("Nguyễn Minh An ",201),null,null)),400,"Tên khách chỉ được chứa tối đa 200 ký tự.");f.noWrites("releaseAllocation");}
    @Test void bkm049(){guestUpdate(null,"+84900003437",null);var f=new Fixture();f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,null,"09A1234567",null)),400,"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu.");f.noWrites("releaseAllocation");}
    @Test void bkm050(){String text="Khách đặt phòng chiếu phim cùng nhóm bạn. ";guestUpdate(null,null,sized(text,2000));var f=new Fixture();f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,null,null,sized(text,2001))),400,"Ghi chú chỉ được chứa tối đa 2000 ký tự.");f.noWrites("releaseAllocation");}
    @Test void bkm052(){var f=new Fixture();when(f.repo.lockBookingId(BOOKING,BRANCH)).thenReturn(null);when(f.repo.bookingExists(BOOKING)).thenReturn(true);f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,"Nguyễn Minh An",null,null)),403,"Bạn không có quyền sửa booking đối với booking.");f.noWrites("releaseAllocation");}
    @Test void bkm053(){var f=new Fixture();doThrow(new BookingFailure(403,"form",SUSPENDED)).when(f.repo).lockBookingId(BOOKING,BRANCH);f.failure(()->f.service.update(f.actor,BOOKING,f.update(null,null,null,null,null,"Nguyễn Minh An",null,null)),403,SUSPENDED);f.noWrites("releaseAllocation");}
    @Test void bkm054(){var f=new Fixture();var finish=f.end.plusSeconds(3600);f.service.update(f.actor,BOOKING,f.update(null,null,finish,null,null,null,null,null));var ordered=inOrder(f.repo);ordered.verify(f.repo).cancelPendingDepositPaymentRequests(BOOKING);ordered.verify(f.repo).updateBooking(BOOKING,TYPE,"Nguyễn Minh An","0901234567",f.start,finish,"Đặt phòng chiếu phim");var line=ArgumentCaptor.forClass(ChargeLine.class);verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),line.capture());assertThat(line.getValue().amount()).isEqualByComparingTo("288000");verify(f.repo,never()).receiveDeposit(any(),any(),any(),any(),any(),any());}
    @Test void bkm055(){var f=new Fixture();f.service.update(f.actor,BOOKING,f.update(null,null,null,"COMBO",COMBO,null,null,null));verify(f.repo).supersedeCharge(CHARGE);verify(f.repo).setComboGiftQuantities(BOOKING,2,1);var line=ArgumentCaptor.forClass(ChargeLine.class);verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),line.capture());assertThat(line.getValue().comboId()).isEqualTo(COMBO);assertThat(line.getValue().amount()).isEqualByComparingTo("236000");assertThat(line.getValue().pricingSnapshot()).containsEntry("durationMinutes",120);}

    CancelBookingRequest cancelRequest(String reason){return new CancelBookingRequest(reason,"NGUYEN MINH AN","0123456789012","Vietcombank");}
    void cancelSuccess(boolean deposit,int minutes,String reason,String outcome){var f=new Fixture();f.start=Instant.now().plusSeconds(minutes*60L);f.end=f.start.plusSeconds(7200);f.row("CONFIRMED");f.allocation("RESERVED");if(deposit)f.deposit();var r=f.service.cancel(f.actor,BOOKING,cancelRequest(reason));assertThat(r.depositOutcome()).isEqualTo(outcome);assertThat(r.depositAmount()).isEqualByComparingTo(deposit?"57600":"0");verify(f.repo).cancelBooking(eq(BOOKING),any(Instant.class),eq(reason));verify(f.repo).releaseAllocation(ALLOCATION,"Booking đã hủy");if("REFUND_ELIGIBLE".equals(outcome)){assertThat(r.refundRequestId()).isEqualTo(NEXT);verify(f.repo).createDepositRefundRequest(BRANCH,BOOKING,CHARGE,money("57600"),reason,"NGUYEN MINH AN","Vietcombank","0123456789012",USER,null);verify(f.repo,never()).forfeitDeposit(any(),any(),any(),any());}else{assertThat(r.refundRequestId()).isNull();verify(f.repo,never()).createDepositRefundRequest(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());if(deposit)verify(f.repo).forfeitDeposit(BOOKING,USER,"Hủy booking trong thời hạn không hoàn cọc","FORFEIT-CANCEL-"+BOOKING);else verify(f.repo,never()).forfeitDeposit(any(),any(),any(),any());}verify(f.repo,never()).receiveDeposit(any(),any(),any(),any(),any(),any());}
    @Test void bkm056(){cancelSuccess(false,120,"Khách đổi kế hoạch","NO_DEPOSIT");}
    @Test void bkm057(){cancelSuccess(true,120,"Khách đổi kế hoạch","REFUND_ELIGIBLE");}
    @Test void bkm058(){cancelSuccess(true,20,"Khách đổi kế hoạch","NON_REFUNDABLE");}
    @Test void bkm064(){cancelSuccess(false,-10,"Khách đổi kế hoạch","NO_DEPOSIT");}
    @Test void bkm065(){cancelSuccess(false,120,"Khách không đến","NO_DEPOSIT");}
    @Test void bkm066(){cancelSuccess(true,120,"Khách không đến","NON_REFUNDABLE");}
    @Test void bkm059(){var f=new Fixture();f.failure(()->f.service.cancel(f.actor,BOOKING,new CancelBookingRequest("   ",null,null,null)),400,"Vui lòng bổ sung lý do hủy.");f.noWrites("releaseAllocation");}
    @Test void bkm060(){cancelSuccess(false,120,sized("Khách đổi lịch chiếu phim cùng nhóm bạn. ",1000),"NO_DEPOSIT");var f=new Fixture();f.failure(()->f.service.cancel(f.actor,BOOKING,cancelRequest(sized("Khách đổi lịch chiếu phim cùng nhóm bạn. ",1001))),400,"Lý do hủy chỉ được chứa tối đa 1000 ký tự.");f.noWrites("releaseAllocation");}
    @Test void bkm061(){for(int i=0;i<3;i++){var f=new Fixture();f.deposit();var r=new CancelBookingRequest("Khách đổi kế hoạch",i==0?"   ":"NGUYEN MINH AN",i==1?"   ":"0123456789012",i==2?"   ":"Vietcombank");String field=List.of("chủ tài khoản","số tài khoản","ngân hàng").get(i);f.failure(()->f.service.cancel(f.actor,BOOKING,r),400,"Vui lòng bổ sung "+field+".");f.noWrites("releaseAllocation");}}
    @Test void bkm062(){for(int length:List.of(200,201)){var f=new Fixture();f.deposit();var r=new CancelBookingRequest("Khách đổi kế hoạch",sized("NGUYEN MINH AN ",length),"0123456789012","Vietcombank");if(length==200){var result=f.service.cancel(f.actor,BOOKING,r);assertThat(result.depositOutcome()).isEqualTo("REFUND_ELIGIBLE");verify(f.repo).createDepositRefundRequest(BRANCH,BOOKING,CHARGE,money("57600"),"Khách đổi kế hoạch",r.beneficiaryName(),"Vietcombank","0123456789012",USER,null);}else{f.failure(()->f.service.cancel(f.actor,BOOKING,r),400,"Chủ tài khoản chỉ được chứa tối đa 200 ký tự.");f.noWrites("releaseAllocation");}}}
    @Test void bkm063(){for(String status:List.of("IN_HOUSE","COMPLETED","CANCELLED")){var f=new Fixture();f.row(status);f.failure(()->f.service.cancel(f.actor,BOOKING,cancelRequest("Khách đổi kế hoạch")),409,"CANCELLED".equals(status)?"Booking hiện tại không thể hủy":"Không thể hủy booking này vì khách đã nhận phòng hoặc lượt sử dụng đã kết thúc.");f.noWrites("releaseAllocation");}}
    @Test void bkm067(){var f=new Fixture();when(f.repo.lockBookingId(BOOKING,BRANCH)).thenReturn(null);when(f.repo.bookingExists(BOOKING)).thenReturn(true);f.failure(()->f.service.cancel(f.actor,BOOKING,cancelRequest("Khách đổi kế hoạch")),403,"Bạn không có quyền hủy booking đối với booking.");f.noWrites("releaseAllocation");}
    @Test void bkm068(){var f=new Fixture();doThrow(new BookingFailure(403,"form",SUSPENDED)).when(f.repo).lockBookingId(BOOKING,BRANCH);f.failure(()->f.service.cancel(f.actor,BOOKING,cancelRequest("Khách đổi kế hoạch")),403,SUSPENDED);f.noWrites("releaseAllocation");}
    @Test void bkm069(){var f=new Fixture();var r=f.service.cancel(f.actor,BOOKING,new CancelBookingRequest("Khách đổi kế hoạch",null,null,null));var ordered=inOrder(f.food,f.repo);ordered.verify(f.food).returnComboGiftStock(f.actor,BOOKING);ordered.verify(f.repo).cancelBooking(eq(BOOKING),any(),eq("Khách đổi kế hoạch"));verify(f.repo).releaseAllocation(ALLOCATION,"Booking đã hủy");assertThat(r.depositOutcome()).isEqualTo("NO_DEPOSIT");}

    @Test void bkm083(){assertThat(BookingPricingService.actualAmount(money("96000"),3600)).isEqualByComparingTo("96000");}
    @Test void bkm084(){var f=new Fixture();assertThat(f.pricing.meteredRate(TYPE,BRANCH,ZONE,f.start).hourlyPrice()).isEqualByComparingTo("96000");f.noWrites();}
    @Test void bkm085(){var f=new Fixture();assertThat(f.pricing.overstay(TYPE,BRANCH,ZONE,f.end,f.end.plusSeconds(300))).isEmpty();assertThat(f.pricing.overstay(TYPE,BRANCH,ZONE,f.end,f.end.plusSeconds(301))).singleElement().satisfies(c->assertThat(c.amount()).isEqualByComparingTo("8027"));f.noWrites();}
    @Test void bkm086(){var f=new Fixture();when(f.repo.availableRoomsForEdit(eq(BRANCH),any(),any(),eq(BOOKING),eq(true))).thenReturn(List.of(f.room(ROOM,4),f.room(NEXT,1),new RoomRow(COMBO,"MB01","Music Box 01",4,"AVAILABLE",NEXT,"Music Box")));assertThat(f.service.checkInRooms(f.actor,BOOKING)).extracting(AvailableRoom::id).containsExactly(ROOM);f.noWrites("insertAllocation");}
    void hourlyCheckout(boolean settle){var f=new Fixture();f.end=f.start.plusSeconds(10800);f.row("IN_HOUSE");f.allocation("OCCUPIED");var original=new ChargeRow(CHARGE,ALLOCATION,"ROOM","Giá giờ Hoa Bằng",money("3"),money("96000"),money("288000"),"ACTIVE",CHARGE,null,"{\"pricingMode\":\"HOURLY\"}",f.start.minusSeconds(86400));when(f.repo.charges(BOOKING)).thenReturn(List.of(original));var at=f.start.plusSeconds(3600);if(settle){f.service.settleCheckoutCharges(f.actor,BOOKING,at,List.of());verify(f.repo).supersedeCharge(CHARGE);var line=ArgumentCaptor.forClass(ChargeLine.class);verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),line.capture());assertThat(line.getValue().amount()).isEqualByComparingTo("96000");assertThat(line.getValue().quantity()).isEqualByComparingTo("1");}else{var line=f.service.checkoutHourlyCharges(f.actor,BOOKING,at);assertThat(line).containsOnlyKeys(CHARGE);assertThat(line.get(CHARGE).amount()).isEqualByComparingTo("96000");f.noWrites();}verify(f.repo,never()).receiveDeposit(any(),any(),any(),any(),any(),any());}
    @Test void bkm087(){hourlyCheckout(false);}
    @Test void bkm092(){hourlyCheckout(true);}
    @Test void bkm088(){var f=new Fixture();when(f.repo.comboGiftRequirements(BOOKING,BRANCH)).thenReturn(new BookingRepository.ComboGiftRequirements(2,1));var r=f.service.comboGiftRequirements(f.actor,BOOKING);assertThat(r.drinkQuantity()).isEqualTo(2);assertThat(r.foodQuantity()).isEqualTo(1);verify(f.repo,never()).combo(any(),any());f.noWrites();}
    @Test void bkm089(){var f=new Fixture();var r=f.service.editOptions(f.actor,BOOKING,f.start,f.end,"HOURLY",null,TYPE);assertThat(r.rooms()).extracting(AvailableRoom::id).containsExactly(ROOM);assertThat(r.quote().expectedAmount()).isEqualByComparingTo("192000");assertThat(r.combos()).extracting(ComboOption::code).containsExactly("CIN_C1_QN");f.noWrites("insertAllocation","releaseAllocation");}
    @Test void bkm090(){
        var f=new Fixture();
        var allocation=f.allocation("RESERVED");
        when(f.repo.currentAllocationForUpdate(BOOKING)).thenReturn(null,allocation);
        when(f.repo.availableRoomsForEdit(eq(BRANCH),any(),any(),eq(BOOKING),eq(true)))
            .thenReturn(List.of(f.room(ROOM,4)));
        when(f.repo.checkInBooking(eq(BOOKING),any(),any())).thenAnswer(call->{
            f.start=call.getArgument(1);f.end=call.getArgument(2);f.row("IN_HOUSE");return 1;
        });
        when(f.repo.shiftAndOccupyAllocation(eq(ALLOCATION),any(),any(),any())).thenAnswer(call->{
            var occupied=new AllocationRow(ALLOCATION,BOOKING,ROOM,TYPE,"Q01","Phòng Queen 01","Phòng Queen",
                "AVAILABLE",call.getArgument(2),call.getArgument(3),"OCCUPIED",null,Instant.now());
            when(f.repo.allocations(BOOKING)).thenReturn(List.of(occupied));return 1;
        });
        when(f.repo.occupyAllocation(eq(ALLOCATION),any())).thenReturn(1);
        var r=f.service.openWalkIn(f.actor,new WalkInRequest(ROOM,"HOURLY",null,120,"Nguyễn Minh An",
            "0901234567","Nhận khách tại quầy",2,List.of(),List.of()));
        var created=ArgumentCaptor.forClass(Instant.class);
        var finish=ArgumentCaptor.forClass(Instant.class);
        verify(f.repo).insertBooking(eq(BRANCH),eq(TYPE),anyString(),eq("Nguyễn Minh An"),eq("0901234567"),eq(2),
            eq("WALK_IN"),created.capture(),finish.capture(),eq(40),eq(USER),eq("Nhận khách tại quầy"));
        assertThat(Duration.between(created.getValue(),finish.getValue())).isEqualTo(Duration.ofMinutes(120));
        verify(f.repo).checkInBooking(eq(BOOKING),any(),any());
        verify(f.repo).shiftAndOccupyAllocation(eq(ALLOCATION),any(),any(),any());
        verify(f.repo,never()).receiveDeposit(any(),any(),any(),any(),any(),any());
        assertThat(r.booking().id()).isEqualTo(BOOKING);
        assertThat(r.booking().status()).isEqualTo("IN_HOUSE");
        assertThat(r.booking().actualCheckin()).isNotNull();
        assertThat(r.allocations()).extracting(AllocationView::state).containsExactly("OCCUPIED");
        assertThat(r.booking().expectedAmount()).isEqualByComparingTo("192000");
    }
    @Test void bkm091(){var f=new Fixture();assertThat(f.service.rooms(f.actor)).extracting(RoomSummary::code).containsExactly("Q01");verify(f.repo).rooms(BRANCH);f.noWrites();}
}
