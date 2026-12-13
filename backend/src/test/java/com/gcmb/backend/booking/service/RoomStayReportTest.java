package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static java.math.BigDecimal.ZERO;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos.*;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.*;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

class RoomStayReportTest {
    static final UUID USER=id(1),BRANCH=id(10),BOOKING=id(20),ROOM=id(30),TARGET=id(31),TYPE=id(40),NEXT_TYPE=id(41),ALLOCATION=id(50),NEXT_ALLOCATION=id(51),COMBO=id(60),NEXT_COMBO=id(61),CHARGE=id(70),RULE=id(80),METER=id(90),ITEM=id(100);
    static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    static final Identity ACTOR=new Identity(USER,"builanhan","RECEPTIONIST","/letan",BRANCH,"Hoa Bằng");
    static final String REASON="Khách đề nghị chuyển sang phòng yên tĩnh hơn để xem phim cùng gia đình. ";
    static final String CHANGE_KEY="HB-1201-DOI-PHONG-01", EXTEND_KEY="HB-1201-GIA-HAN-01";
    @ParameterizedTest(name="RSM-{0} | đổi phòng, gia hạn, đồng hồ và quà combo")
    @ValueSource(ints={11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,27,28,29,30,31,32,33,34,35,36,37,38,39,40,41,42,43,44,81,82})
    void preservesStayStatePricingAndCommands(int n) {
        var f=new Fixture(n);
        if(n==11){options(f);return;}
        if(n<=25){changeRoom(f,n);return;}
        if(n<=36){extend(f,n);return;}
        if(n<=44){meter(f,n);return;}
        checkInGifts(f,n);
    }

    @Test
    @DisplayName("RSM-013 | giảm combo 96.000 xuống 62.000 VND/giờ, làm tròn khoản giảm lên nghìn đồng")
    void roundsRoomChangeReductionUpAt62000PerHour() {
        var f=new Fixture(13);
        when(f.repo.combos(NEXT_TYPE,BRANCH)).thenReturn(List.of(combo(NEXT_COMBO,NEXT_TYPE,180,bd("186000"),0,1440)));
        Instant changedAt=Instant.parse("2026-12-10T12:00:01Z");
        var input=new RoomChangeRequest(TARGET,"CUSTOMER","Khách đề nghị phòng yên tĩnh hơn",CHANGE_KEY);
        RoomChangeResult result;
        try(var clock=mockStatic(Instant.class,CALLS_REAL_METHODS)){
            clock.when(Instant::now).thenReturn(changedAt);
            result=f.service.changeRoom(ACTOR,BOOKING,input);
        }
        verify(f.repo).finishOccupiedAllocation(ALLOCATION,changedAt,"CUSTOMER",input.reason());
        verify(f.repo).insertChangedAllocation(BRANCH,BOOKING,TARGET,changedAt,f.end,USER,"CUSTOMER",input.reason());
        verify(f.repo).occupyAllocation(NEXT_ALLOCATION,changedAt);
        verify(f.repo).supersedeCharge(CHARGE);
        var event = ArgumentCaptor.forClass(Map.class);
        verify(f.repo).event(eq(BOOKING), eq(USER), eq("BOOKING_ROOM_CHANGED"), eq(input.reason()), event.capture());
        assertThat(event.getValue()).containsEntry("idempotencyKey", CHANGE_KEY).containsEntry("changeCause", "CUSTOMER");
        var used=ArgumentCaptor.forClass(ChargeLine.class);
        var next=ArgumentCaptor.forClass(ChargeLine.class);
        verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),used.capture());
        verify(f.repo).insertCharge(eq(BOOKING),eq(NEXT_ALLOCATION),next.capture());
        long remaining=Duration.between(changedAt,f.end).getSeconds();
        assertThat(remaining).isEqualTo(7199);
        BigDecimal reduction=bd("68000");
        BigDecimal expected=bd("220000");
        assertAll("BR-217: làm tròn trị tuyệt đối khoản giảm lên nghìn đồng",
            ()->assertThat(result.adjustmentAmount()).isEqualByComparingTo(reduction.negate()),
            ()->assertThat(result.updatedAmount()).isEqualByComparingTo(expected),
            ()->assertThat(used.getValue().amount().add(next.getValue().amount())).isEqualByComparingTo(expected));
    }

    @Test
    void extensionQuote_lastEligibleRoomWouldBeTaken_protectsConfirmedReservation() {
        var f = new Fixture(27);
        var nextStart = f.end.plusSeconds(1800);
        var hold = new RoomHold(nextStart, nextStart.plusSeconds(3600), List.of(ROOM));
        when(f.repo.roomHoldsAffectedByExtension(BRANCH, TYPE, f.end, f.end.plusSeconds(3600))).thenReturn(List.of(hold));

        var failure = assertThrows(BookingFailure.class, () -> f.service.extensionQuote(ACTOR, BOOKING,
            new ExtendStayRequest("HOURLY", null, 1)));
        assertThat(failure.status()).isEqualTo(409);
        assertThat(failure.getMessage()).contains("booking đã xác nhận tiếp theo sẽ không còn phòng");
        noWrites(f);
    }

    @Test
    void extensionQuote_twoReservationsWithAlternativeRooms_allowsAFeasibleAssignment() {
        var f = new Fixture(27);
        var start = f.end.plusSeconds(900);
        var alternative = id(32);
        var holds = List.of(
            new RoomHold(start, start.plusSeconds(4000), List.of(ROOM, TARGET, alternative)),
            new RoomHold(start.plusSeconds(30), start.plusSeconds(1800), List.of(TARGET)));
        when(f.repo.roomHoldsAffectedByExtension(BRANCH, TYPE, f.end, f.end.plusSeconds(3600))).thenReturn(holds);

        var quote = f.service.extensionQuote(ACTOR, BOOKING, new ExtendStayRequest(" hourly ", null, 1));

        assertThat(quote.startsAt()).isEqualTo(f.end);
        assertThat(quote.endsAt()).isEqualTo(f.end.plusSeconds(3600));
        assertThat(quote.quote().expectedAmount()).isEqualByComparingTo("96000");
        noWrites(f);
    }

    @Test
    void extendStay_validComboGifts_linksTheOrderToTheExtensionIdempotencyKey() {
        var f = new Fixture(28);
        when(f.repo.combo(COMBO, BRANCH)).thenReturn(new ComboRow(COMBO, "COMBO-EXT", 1, TYPE, "Combo gia hạn",
            120, bd("236000"), ZERO, bd("96000"), Instant.parse("2026-01-01T00:00:00Z"), null, 2, 1, 0, 1440));
        var drinks = List.of(new ComboGiftItem(ITEM, 2));
        var food = List.of(new ComboGiftItem(id(101), 1));
        var command = new ExtendStayRequest("COMBO", COMBO, null, EXTEND_KEY, drinks, food);
        String expected = "COMBO-GIFT-" + BOOKING + "-" + UUID.nameUUIDFromBytes(
            (BOOKING + ":" + EXTEND_KEY).getBytes(java.nio.charset.StandardCharsets.UTF_8));

        var result = f.service.extendStay(ACTOR, BOOKING, command);

        assertThat(result.endsAt()).isEqualTo(f.end.plusSeconds(7200));
        verify(f.food).createComboGiftOrder(ACTOR, BOOKING, ALLOCATION, drinks, food, expected);
        verify(f.repo).event(eq(BOOKING), eq(USER), eq("BOOKING_EXTENDED"), isNull(),
            argThat(value -> EXTEND_KEY.equals(value.get("idempotencyKey"))));
    }

    @Test
    void checkoutOvertime_stoppedMeter_usesSavedActualSecondsInsteadOfTheLaterCheckoutTime() {
        var f = new Fixture(44);
        var from = f.end;
        var to = f.end.plusSeconds(601);
        when(f.repo.meter(BOOKING)).thenReturn(new MeterRow(METER, ALLOCATION, RULE, from, from,
            from, from.plusSeconds(3600), bd("96000"), "STOPPED", to, 11, bd("16027")));
        var snapshot = f.mapper.writeValueAsString(Map.of("billing", "ACTUAL_SECONDS_BR170", "from", from, "to", to));
        when(f.repo.charges(BOOKING)).thenReturn(List.of(new ChargeRow(CHARGE, ALLOCATION, "OVERTIME", "Giờ lẻ đã chốt",
            bd("1"), bd("96000"), bd("16027"), "ACTIVE", RULE, null, snapshot, from)));

        assertThat(f.service.checkoutOvertime(ACTOR, BOOKING, to.plusSeconds(300))).singleElement().satisfies(line -> {
            assertThat(line.from()).isEqualTo(from);
            assertThat(line.to()).isEqualTo(to);
            assertThat(line.seconds()).isEqualTo(601);
            assertThat(line.amount()).isEqualByComparingTo("16027");
        });
        verify(f.repo, never()).pricingRules(any(), any(), any(), any());
        noWrites(f);
    }

    @Test
    void extendStay_staleAllocationUpdate_skipsChargesAndGiftCreation() {
        var f = new Fixture(27);
        when(f.repo.updateOccupiedAllocationEnd(ALLOCATION, f.end, f.end.plusSeconds(3600))).thenReturn(0);

        var failure = assertThrows(BookingFailure.class, () -> f.service.extendStay(ACTOR, BOOKING,
            new ExtendStayRequest("HOURLY", null, 1)));

        assertThat(failure.status()).isEqualTo(409);
        verify(f.repo, never()).insertCharge(any(), any(), any());
        verifyNoInteractions(f.food);
    }
    static void options(Fixture f){
        when(f.repo.availableRoomsForEdit(eq(BRANCH),any(),eq(f.end),eq(BOOKING))).thenReturn(List.of(room(ROOM,"Q03",4,"AVAILABLE",TYPE),room(TARGET,"Q02",4,"AVAILABLE",NEXT_TYPE),room(id(32),"Q04",1,"AVAILABLE",TYPE)));
        var result=f.service.stayOptions(ACTOR,BOOKING);
        assertThat(result.currentRoomId()).isEqualTo(ROOM);assertThat(result.extensionStartsAt()).isEqualTo(f.end);
        assertThat(result.availableRooms()).extracting(AvailableRoom::id).containsExactly(TARGET);
        assertThat(result.extensionCombos()).extracting(ComboOption::id).containsExactly(COMBO);
        noWrites(f);
    }
    static void changeRoom(Fixture f,int n){
        boolean branchFault=n==14;
        String cause=branchFault?"BRANCH_FAULT":"CUSTOMER";
        String reason=n==21?"   ":n==24?null:n==22?boundary(REASON,1000):n==23?boundary(REASON,1001):"Khách đề nghị phòng yên tĩnh hơn";
        UUID target=n==15?ROOM:TARGET;
        var request=new RoomChangeRequest(target,cause,reason,CHANGE_KEY);
        if(n==25)when(f.repo.hasEventIdempotencyKey(BOOKING,"BOOKING_ROOM_CHANGED",CHANGE_KEY)).thenReturn(true);
        if(n==18)when(f.repo.lockAvailableRoom(TARGET,BRANCH)).thenReturn(room(TARGET,"Q02",1,"AVAILABLE",NEXT_TYPE));
        if(n==19){when(f.repo.lockAvailableRoom(TARGET,BRANCH)).thenReturn(null);when(f.repo.lockRoomForValidation(TARGET,BRANCH)).thenReturn(room(TARGET,"Q02",4,"UNDER_MAINTENANCE",NEXT_TYPE));}
        if(n==20)when(f.repo.hasRoomOverlap(eq(TARGET),any(),eq(f.end),eq(BOOKING))).thenReturn(true);
        if(n==12){
            var q=f.service.roomChangeQuote(ACTOR,BOOKING,TARGET,cause);
            assertThat(q.currentAmount()).isEqualByComparingTo("288000");assertThat(q.projectedAmount()).isGreaterThan(q.currentAmount());
            assertThat(q.projectedAmount()).isEqualByComparingTo(q.usedSegmentAmount().add(q.nextSegmentAmount()));
            assertThat(q.adjustmentAmount()).isEqualByComparingTo(q.projectedAmount().subtract(q.currentAmount()));
            noWrites(f);return;
        }
        Map<Integer,String> errors=Map.of(15,"Vui lòng chọn phòng khác với phòng Q03 đang sử dụng.",16,"Chỉ có thể đổi phòng hoặc gia hạn khi khách đã nhận phòng và chưa trả phòng.",17,"Chỉ có thể đổi phòng hoặc gia hạn khi khách đã nhận phòng và chưa trả phòng.",18,"Phòng Q02 chỉ phù hợp tối đa 1 khách. Vui lòng giảm số khách hoặc chọn phòng có sức chứa lớn hơn.",19,"Phòng Q02 đang bảo trì và chưa thể sử dụng. Vui lòng chọn phòng khác.",20,"Phòng Q02 đã có booking trùng với thời gian sử dụng đã chọn. Vui lòng chọn phòng hoặc thời gian khác.",23,"Lý do đổi phòng chỉ được chứa tối đa 1000 ký tự.",25,"Thao tác này đã được ghi nhận. Không tạo thêm bản ghi; vui lòng kiểm tra kết quả hiện có.");
        if(errors.containsKey(n)){
            var error=assertThrows(BookingFailure.class,()->f.service.changeRoom(ACTOR,BOOKING,request));
            assertThat(error.getMessage()).isEqualTo(errors.get(n));
            noWrites(f);return;
        }
        RoomChangeResult result;
        if(n==13){
            Instant changedAt=f.now.plusSeconds(1);
            try(var clock=mockStatic(Instant.class,CALLS_REAL_METHODS)){
                clock.when(Instant::now).thenReturn(changedAt);
                result=f.service.changeRoom(ACTOR,BOOKING,request);
            }
        } else result=f.service.changeRoom(ACTOR,BOOKING,request);
        String expectedReason=n==21||n==24?null:reason;
        var changedAt=ArgumentCaptor.forClass(Instant.class);
        verify(f.repo).finishOccupiedAllocation(eq(ALLOCATION),changedAt.capture(),eq(cause),eq(expectedReason));
        verify(f.repo).insertChangedAllocation(BRANCH,BOOKING,TARGET,changedAt.getValue(),f.end,USER,cause,expectedReason);
        verify(f.repo).occupyAllocation(NEXT_ALLOCATION,changedAt.getValue());verify(f.repo).supersedeCharge(CHARGE);
        var used=ArgumentCaptor.forClass(ChargeLine.class);var next=ArgumentCaptor.forClass(ChargeLine.class);
        verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),used.capture());verify(f.repo).insertCharge(eq(BOOKING),eq(NEXT_ALLOCATION),next.capture());
        assertThat(used.getValue().amount()).isPositive().isLessThan(bd("288000"));
        assertThat(used.getValue().amount().add(next.getValue().amount())).isEqualByComparingTo(result.updatedAmount());
        if(branchFault){assertThat(result.updatedAmount()).isEqualByComparingTo("288000");assertThat(used.getValue().amount().add(next.getValue().amount())).isEqualByComparingTo("288000");}
        else if(n==13){
            assertThat(changedAt.getValue()).isEqualTo(Instant.parse("2026-12-10T12:00:01Z"));
            long remaining=Duration.between(changedAt.getValue(),f.end).getSeconds();
            assertThat(remaining).isEqualTo(7199);
            assertAll("BR-217: làm tròn trị tuyệt đối khoản giảm lên nghìn đồng",
                ()->assertThat(result.adjustmentAmount()).isEqualByComparingTo("-72000"),
                ()->assertThat(result.updatedAmount()).isEqualByComparingTo("216000"));
        } else assertThat(result.adjustmentAmount()).isPositive();
        var data=ArgumentCaptor.forClass(Map.class);verify(f.repo).event(eq(BOOKING),eq(USER),eq("BOOKING_ROOM_CHANGED"),eq(expectedReason),data.capture());assertThat(data.getValue()).containsEntry("idempotencyKey",CHANGE_KEY).containsEntry("changeCause",cause);
        if(n==22)assertThat(reason).hasSize(1000);
    }
    static void extend(Fixture f,int n){
        boolean combo=Set.of(28,29,30).contains(n);
        var request=new ExtendStayRequest(n==31?null:combo?"COMBO":"HOURLY",combo?COMBO:null,combo?null:1,EXTEND_KEY,List.of(),List.of());
        if(n==36)when(f.repo.hasEventIdempotencyKey(BOOKING,"BOOKING_EXTENDED",EXTEND_KEY)).thenReturn(true);
        if(n==29)when(f.repo.combo(COMBO,BRANCH)).thenReturn(combo(COMBO,NEXT_TYPE,120,bd("236000"),0,1440));
        if(n==30){int minute=f.end.atZone(ZONE).getHour()*60+f.end.atZone(ZONE).getMinute();int from=(minute+60)%1440;when(f.repo.combo(COMBO,BRANCH)).thenReturn(combo(COMBO,TYPE,120,bd("236000"),from,from+1));}
        if(n==34||n==35){when(f.repo.hasRoomOverlap(eq(ROOM),eq(f.end),any(),eq(BOOKING))).thenReturn(true);when(f.repo.nextRoomBookingStart(ROOM,f.end,BOOKING)).thenReturn(n==34?f.end.plusSeconds(1800):f.end);}
        if(n>=29){
            var error=assertThrows(BookingFailure.class,()->{if(n<=31)f.service.extensionQuote(ACTOR,BOOKING,request);else f.service.extendStay(ACTOR,BOOKING,request);});
            if(n==29||n==30)assertThat(error.getMessage()).isEqualTo("Combo Combo 1 · 2 giờ không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.");
            if(n==31)assertThat(error.getMessage()).isEqualTo("Vui lòng bổ sung hình thức gia hạn.");
            if(n==32||n==33)assertThat(error.getMessage()).isEqualTo("Chỉ có thể đổi phòng hoặc gia hạn khi khách đã nhận phòng và chưa trả phòng.");
            if(n==34)assertThat(error.getMessage()).contains("Có thể gia hạn tối đa đến");
            if(n==35)assertThat(error.getMessage()).isEqualTo("Không thể gia hạn vì không còn thời gian trống trước booking tiếp theo của phòng Q03.");
            if(n==36)assertThat(error.getMessage()).contains("Thao tác này đã được ghi nhận");
            noWrites(f);return;
        }
        var result=f.service.extendStay(ACTOR,BOOKING,request);Instant end=f.end.plusSeconds(combo?7200:3600);
        assertThat(result.startsAt()).isEqualTo(f.end);assertThat(result.endsAt()).isEqualTo(end);assertThat(result.quote().expectedAmount()).isEqualByComparingTo(combo?"236000":"96000");
        verify(f.repo).updateInHouseBookingEnd(BOOKING,f.end,end);verify(f.repo).updateOccupiedAllocationEnd(ALLOCATION,f.end,end);
        var line=ArgumentCaptor.forClass(ChargeLine.class);verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),line.capture());assertThat(line.getValue().kind()).isEqualTo(combo?"COMBO":"OVERTIME");assertThat(line.getValue().amount()).isEqualByComparingTo(combo?"236000":"96000");assertThat(line.getValue().pricingSnapshot()).containsEntry("useCase","UC40").containsEntry("extensionStartsAt",f.end.toString()).containsEntry("extensionEndsAt",end.toString());
        verify(f.repo).event(eq(BOOKING),eq(USER),eq("BOOKING_EXTENDED"),isNull(),argThat(m->EXTEND_KEY.equals(m.get("idempotencyKey"))));verifyNoInteractions(f.food);
    }
    static void meter(Fixture f,int n){
        if(n==38)when(f.repo.nextRoomBookingStart(ROOM,f.end,BOOKING)).thenReturn(f.now.plusSeconds(3600));
        if(n==39)when(f.repo.nextRoomBookingStart(ROOM,f.end,BOOKING)).thenReturn(f.now.minusSeconds(60));
        if(n==40||n>=41){when(f.repo.meter(BOOKING)).thenReturn(new MeterRow(METER,ALLOCATION,RULE,f.end,f.end,f.end,f.end.plusSeconds(86400),bd("96000"),n==44?"STOPPED":"RUNNING",n==44?f.end.plusSeconds(600):null,n==44?10:null,n==44?bd("16000"):null));}
        if(n==39){var e=assertThrows(BookingFailure.class,()->f.service.startHourlyMeter(ACTOR,BOOKING));assertThat(e.getMessage()).contains("không còn thời gian trống");noWrites(f);return;}
        if(n==40||n==44){if(n==40)f.service.startHourlyMeter(ACTOR,BOOKING);else f.service.stopHourlyMeter(ACTOR,BOOKING);noWrites(f);return;}
        if(n<=38){f.service.startHourlyMeter(ACTOR,BOOKING);var started=ArgumentCaptor.forClass(Instant.class);var reserved=ArgumentCaptor.forClass(Instant.class);verify(f.repo).startMeter(eq(BOOKING),eq(ALLOCATION),eq(RULE),started.capture(),eq(f.end),eq(f.end),reserved.capture(),eq(bd("96000")),eq(USER));assertThat(reserved.getValue()).isEqualTo(n==38?f.now.plusSeconds(3600):started.getValue().plusSeconds(86400));verify(f.repo).updateOccupiedAllocationEnd(ALLOCATION,f.end,reserved.getValue());return;}
        if(n==43){var lines=f.service.checkoutOvertime(ACTOR,BOOKING,f.end.plusSeconds(3600));assertThat(lines).singleElement().satisfies(l->{assertThat(l.seconds()).isEqualTo(3600);assertThat(l.amount()).isEqualByComparingTo("96000");assertThat(l.from()).isEqualTo(f.end);assertThat(l.to()).isEqualTo(f.end.plusSeconds(3600));});noWrites(f);return;}
        f.service.stopHourlyMeter(ACTOR,BOOKING);
        var at=ArgumentCaptor.forClass(Instant.class);var amount=ArgumentCaptor.forClass(BigDecimal.class);verify(f.repo).stopMeter(eq(METER),at.capture(),anyInt(),amount.capture(),eq(USER));
        if(n==41){assertThat(amount.getValue()).isZero();verify(f.repo,never()).insertCharge(any(),any(),any());}
        else {long seconds=Duration.between(f.end,at.getValue()).getSeconds();var expected=bd("96000").multiply(BigDecimal.valueOf(seconds)).divide(bd("3600"),0,RoundingMode.CEILING);assertThat(amount.getValue()).isEqualByComparingTo(expected);verify(f.repo).insertCharge(eq(BOOKING),eq(ALLOCATION),argThat(l->l.amount().compareTo(expected)==0&&"ACTUAL_SECONDS_BR170".equals(l.pricingSnapshot().get("billing"))));}
    }
    static void checkInGifts(Fixture f,int n){
        when(f.repo.comboGiftRequirements(BOOKING,BRANCH)).thenReturn(new BookingRepository.ComboGiftRequirements(2,0));
        var drinks=List.of(new ComboGiftItem(ITEM,n==81?2:1));var input=new CheckInRequest(ROOM,drinks,List.of());
        if(n==82){var error=assertThrows(BookingFailure.class,()->f.service.checkIn(ACTOR,BOOKING,input));assertThat(error.status()).isEqualTo(400);assertThat(error.getMessage()).contains("2");noWrites(f);verifyNoInteractions(f.food);return;}
        var result=f.service.checkIn(ACTOR,BOOKING,input);
        assertThat(result.booking().status()).isEqualTo("IN_HOUSE");
        assertThat(result.allocations()).singleElement().satisfies(a->assertThat(a.state()).isEqualTo("OCCUPIED"));
        var start=ArgumentCaptor.forClass(Instant.class);var end=ArgumentCaptor.forClass(Instant.class);verify(f.repo).checkInBooking(eq(BOOKING),start.capture(),end.capture());assertThat(Duration.between(start.getValue(),end.getValue())).isEqualTo(Duration.ofHours(2));verify(f.repo).shiftAndOccupyAllocation(ALLOCATION,start.getValue(),start.getValue(),end.getValue());verify(f.food).createComboGiftOrder(ACTOR,BOOKING,ALLOCATION,drinks,List.of());verify(f.repo,never()).receiveDeposit(any(),any(),any(),any(),any(),any());verify(f.repo,never()).insertCharge(any(),any(),any());
    }
    static class Fixture{
        final BookingRepository repo=mock(BookingRepository.class);final FoodOrderService food=mock(FoodOrderService.class);final ObjectMapper mapper=new ObjectMapper();final BookingService service=new BookingService(repo,new BookingPricingService(repo),mapper,food,mock(FinancialPeriodService.class));
        final Instant now,start,end;final AllocationRow allocation;
        Fixture(int n){now=n==13?Instant.parse("2026-12-10T12:00:00Z"):Instant.now();start=n>=81?now.plusSeconds(3600):now.minusSeconds(3600);end=n>=81?start.plusSeconds(7200):n>=37?now.minusSeconds(n==41?120:600):now.plusSeconds(7200);
            String status=Set.of(16,32).contains(n)||n>=81?"CONFIRMED":Set.of(17,33).contains(n)?"COMPLETED":"IN_HOUSE";
            var booking=new BookingRow(BOOKING,BRANCH,TYPE,"BK-HB-1201","Nguyễn Minh An","0901234567",2,"FACEBOOK",start,end,n>=81?null:start,null,status,null,null,40,USER,null,start.minusSeconds(86400));
            allocation=new AllocationRow(ALLOCATION,BOOKING,ROOM,TYPE,n>=81?"Q01":"Q03","Phòng Queen Hoa Bằng","Queen","AVAILABLE",start,end,n>=81?"RESERVED":"OCCUPIED",null,start.minusSeconds(86400));
            when(repo.branchScope(USER)).thenReturn(new BranchScope(BRANCH,"Hoa Bằng",ZONE));when(repo.lockBookingId(BOOKING,BRANCH)).thenReturn(BOOKING);when(repo.booking(BOOKING,BRANCH)).thenReturn(booking);when(repo.currentAllocation(BOOKING)).thenReturn(allocation);when(repo.currentAllocationForUpdate(BOOKING)).thenReturn(allocation);when(repo.allocations(BOOKING)).thenReturn(List.of(allocation));
            when(repo.depositBalance(BOOKING)).thenReturn(ZERO);when(repo.depositReceivedAmount(BOOKING)).thenReturn(ZERO);when(repo.depositForfeitedAmount(BOOKING)).thenReturn(ZERO);when(repo.activeChargeTotal(BOOKING)).thenReturn(bd("288000"));
            var target=room(TARGET,"Q02",4,"AVAILABLE",NEXT_TYPE);when(repo.availableRoom(TARGET,BRANCH)).thenReturn(target);when(repo.lockAvailableRoom(TARGET,BRANCH)).thenReturn(target);when(repo.lockAvailableRoom(ROOM,BRANCH)).thenReturn(room(ROOM,"Q03",4,"AVAILABLE",TYPE));
            var sourceCombo=combo(COMBO,TYPE,n>=27?120:180,bd(n>=27?"236000":"288000"),0,1440);when(repo.combo(COMBO,BRANCH)).thenReturn(sourceCombo);when(repo.combos(TYPE,BRANCH)).thenReturn(List.of(sourceCombo));when(repo.combos(NEXT_TYPE,BRANCH)).thenReturn(List.of(combo(NEXT_COMBO,NEXT_TYPE,180,bd(n==13?"180000":"360000"),0,1440)));
            String snapshot=mapper.writeValueAsString(Map.of("pricingMode","COMBO","name","Combo 3 · 3 giờ","durationMinutes",180,"from",start.toString(),"to",end.toString()));
            when(repo.activeChargesForAllocation(ALLOCATION)).thenReturn(List.of(new ChargeRow(CHARGE,ALLOCATION,"COMBO","Combo phòng Queen 3 giờ",BigDecimal.ONE,bd("288000"),bd("288000"),"ACTIVE",null,COMBO,snapshot,start)));
            when(repo.finishOccupiedAllocation(eq(ALLOCATION),any(),any(),any())).thenReturn(1);when(repo.insertChangedAllocation(eq(BRANCH),eq(BOOKING),eq(TARGET),any(),eq(end),eq(USER),any(),any())).thenReturn(NEXT_ALLOCATION);when(repo.occupyAllocation(eq(NEXT_ALLOCATION),any())).thenReturn(1);when(repo.supersedeCharge(CHARGE)).thenReturn(1);
            when(repo.updateInHouseBookingEnd(eq(BOOKING),eq(end),any())).thenReturn(1);when(repo.updateOccupiedAllocationEnd(eq(ALLOCATION),eq(end),any())).thenReturn(1);
            when(repo.checkInBooking(eq(BOOKING),any(),any())).thenAnswer(i->{Instant checkin=i.getArgument(1),newEnd=i.getArgument(2);when(repo.booking(BOOKING,BRANCH)).thenReturn(new BookingRow(BOOKING,BRANCH,TYPE,"BK-HB-1201","Nguyễn Minh An","0901234567",2,"FACEBOOK",start,newEnd,checkin,null,"IN_HOUSE",null,null,40,USER,null,start.minusSeconds(86400)));return 1;});
            when(repo.shiftAndOccupyAllocation(eq(ALLOCATION),any(),any(),any())).thenAnswer(i->{Instant checkin=i.getArgument(2),newEnd=i.getArgument(3);when(repo.allocations(BOOKING)).thenReturn(List.of(new AllocationRow(ALLOCATION,BOOKING,ROOM,TYPE,"Q01","Phòng Queen Hoa Bằng","Queen","AVAILABLE",checkin,newEnd,"OCCUPIED",null,start.minusSeconds(86400))));return 1;});
            var rule=new PricingRule(RULE,"Giá giờ Queen",BRANCH,LocalDate.of(2026,1,1),null,"ALL",null,0,1440,bd("96000"),bd("96000"),1,10,List.of(1,2,3,4,5,6,7));when(repo.pricingRules(eq(TYPE),eq(BRANCH),any(),any())).thenReturn(List.of(rule));
        }
    }
    static void noWrites(Fixture f){Set<String>writes=Set.of("finishOccupiedAllocation","insertChangedAllocation","occupyAllocation","supersedeCharge","insertCharge","updateInHouseBookingEnd","updateOccupiedAllocationEnd","startMeter","stopMeter","event","checkInBooking","shiftAndOccupyAllocation");assertThat(mockingDetails(f.repo).getInvocations()).noneMatch(i->writes.contains(i.getMethod().getName()));}
    static RoomRow room(UUID id,String code,int capacity,String state,UUID type){return new RoomRow(id,code,"Phòng "+code,capacity,state,type,type.equals(TYPE)?"Queen":"King");}
    static ComboRow combo(UUID id,UUID type,int duration,BigDecimal price,int minuteFrom,int minuteTo){return new ComboRow(id,duration==180?"CIN_C3_QN":"CIN_C1_QN",1,type,duration==180?"Combo 3 · 3 giờ":"Combo 1 · 2 giờ",duration,price,ZERO,bd("96000"),Instant.parse("2026-01-01T00:00:00Z"),null,0,0,minuteFrom,minuteTo);}
    static UUID id(int n){return UUID.fromString(String.format("45800000-0000-4000-8000-%012d",n));}static BigDecimal bd(String v){return new BigDecimal(v);}static String boundary(String s,int n){return s.repeat(n/s.length()+1).substring(0,n);}
}
