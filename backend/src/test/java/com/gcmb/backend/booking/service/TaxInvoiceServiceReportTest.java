package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Report 5.1: unit contracts; persistence and database defaults require integration tests. */
class TaxInvoiceServiceReportTest {
    private static final UUID BRANCH = UUID.fromString("138564fd-a0c7-3f78-a992-7be54d130217");
    private static final UUID USER = UUID.fromString("8f137263-7e69-3e6b-9770-0a07dbdd4b91");

    @Test void bkm070_listsRequestsInAccountantScope() {
        var f = new Fixture("16079df4-2b0f-33bd-a3a3-8e99cb65eef3", "ACCOUNTANT");
        var requests = List.of(f.request);
        when(f.repo.findRequestsInScope("ACCOUNTANT", BRANCH)).thenReturn(requests);
        assertSame(requests, f.service.list(f.actor));
        verify(f.repo).isActiveAccountInScope(USER, "ACCOUNTANT", BRANCH);
        verify(f.repo).findRequestsInScope("ACCOUNTANT", BRANCH);
        verifyNoMoreInteractions(f.repo);
    }

    @Test void bkm071_readsBookingRequestAndHistory() {
        var f = new Fixture("ddfac616-98fc-3f88-b5c1-705348069499", "RECEPTIONIST");
        f.stubDetail();
        f.assertDetail(f.service.detail(f.actor, f.bookingId));
        f.assertNoWrites();
    }

    @Test void bkm072_rejectsAnotherBranchWithoutReadingItsRequest() {
        var f = new Fixture("549e3094-0c68-3199-97c7-bfc691608463", "RECEPTIONIST");
        f.booking.put("branch_id", UUID.fromString("8b39d1ce-25b7-48af-b619-adb442ef1f66"));
        when(f.repo.findBookingWithBranch(f.bookingId, false)).thenReturn(List.of(f.booking));
        var error = assertThrows(AuthFailure.class, () -> f.service.detail(f.actor, f.bookingId));
        assertEquals(403, error.status());
        assertEquals("Bạn không có quyền thực hiện thao tác đối với yêu cầu hóa đơn thuế.", error.getMessage());
        verify(f.repo, never()).findRequest(any());
        verify(f.repo, never()).findHistory(any());
        f.assertNoWrites();
    }

    @Test void bkm073_recordsPreparingProgressAndAudit() {
        var f = new Fixture("a7ff29d4-89e0-3161-9c9b-6d52860b1482", "ACCOUNTANT");
        f.assertProgress("PREPARING", "", 0L);
    }

    @Test void bkm074_recordsEmailDeliveryAndAudit() {
        var f = new Fixture("957df78c-d05e-3138-8de1-a8e7e142c230", "ACCOUNTANT");
        f.assertProgress("DELIVERED", "EMAIL", 0L);
    }

    @Test void bkm075_recordsInvalidContactDeliveryFailure() {
        var f = new Fixture("404b85fe-3df0-37db-8591-ac635706be7c", "ACCOUNTANT");
        f.assertProgress("DELIVERY_FAILED", "INVALID_CONTACT", 0L);
    }

    @Test void bkm076_rejectsReceptionistProgressUpdates() {
        var f = new Fixture("0828023a-4fcb-361c-9ec1-cd0a665752b5", "RECEPTIONIST");
        f.assertRejected(new TaxInvoiceService.Progress("PREPARING", "", 0L), 403,
            "Bạn không có quyền thực hiện thao tác đối với yêu cầu hóa đơn thuế.");
        verify(f.repo, never()).lockRequestProgress(any());
    }

    @Test void bkm077_rejectsBookingWithoutInvoiceRequest() {
        var f = new Fixture("817fc906-b816-3ee8-94a2-47ea8592b877", "ACCOUNTANT");
        f.stubWritableBooking();
        when(f.repo.lockRequestProgress(f.bookingId)).thenReturn(List.of());
        f.assertRejected(new TaxInvoiceService.Progress("PREPARING", "", 0L), 404,
            "Booking chưa có yêu cầu hóa đơn thuế.");
    }

    @Test void bkm078_requiresProcessingStatus() {
        var f = new Fixture("92987e06-c7c2-3cbb-8e47-b7b409f85955", "ACCOUNTANT");
        f.stubProgress(0L);
        f.assertRejected(new TaxInvoiceService.Progress(null, "", 0L), 400,
            "Vui lòng bổ sung trạng thái xử lý hợp lệ.");
    }

    @Test void bkm079_requiresDeliveryResult() {
        var f = new Fixture("35f4bb14-6607-3140-b7ed-33383678080e", "ACCOUNTANT");
        f.stubProgress(0L);
        var error = assertThrows(AuthFailure.class, () -> f.service.progress(f.actor, f.bookingId,
            new TaxInvoiceService.Progress("DELIVERED", "   ", 0L)));
        assertEquals(400, error.status());
        assertEquals("Vui lòng bổ sung kết quả giao hóa đơn.", error.getMessage());
        f.assertNoWrites();
    }

    @Test void bkm080_rejectsUpdatesAtSuspendedBranch() {
        var f = new Fixture("34b609be-3418-317b-b1dc-6a43f8be7f9a", "ACCOUNTANT");
        f.booking.put("status", "SUSPENDED");
        f.stubWritableBooking();
        f.assertRejected(new TaxInvoiceService.Progress("PREPARING", "", 0L), 403,
            "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.");
        verify(f.repo, never()).lockRequestProgress(any());
    }

    @Test void bkm081_auditsASecondBookingIndependently() {
        var f = new Fixture("1dd5e398-33aa-3a1d-83af-5ff88b8957ee", "ACCOUNTANT");
        var second = new Fixture("957df78c-d05e-3138-8de1-a8e7e142c230", "ACCOUNTANT", f.repo);
        second.booking.put("code", "BK-HB-1202");
        f.request.put("buyerName", "Công ty TNHH Sao Mai Sự Kiện");
        second.request.put("buyerName", "Công ty TNHH Minh An");
        f.stubProgressWrites(0L);
        second.stubProgressWrites(0L);

        var firstResult = f.service.progress(f.actor, f.bookingId,
            new TaxInvoiceService.Progress("PREPARING", "", 0L));
        f.assertDetail(firstResult);
        assertEquals("PREPARING", f.request.get("status"));
        assertEquals("REQUESTED", second.request.get("status"));
        var secondResult = f.service.progress(f.actor, second.bookingId,
            new TaxInvoiceService.Progress("DELIVERED", "EMAIL", 0L));
        assertEquals(second.bookingId, secondResult.get("bookingId"));
        assertEquals("BK-HB-1202", secondResult.get("bookingCode"));
        assertSame(second.request, secondResult.get("request"));
        assertEquals("DELIVERED", second.request.get("status"));
        assertEquals("EMAIL", second.request.get("deliveryResult"));
        assertEquals("PREPARING", f.request.get("status"));
        assertEquals("", f.request.get("deliveryResult"));
        verify(f.repo).updateProgress(f.bookingId, "PREPARING", "", USER);
        verify(f.repo).updateProgress(second.bookingId, "DELIVERED", "EMAIL", USER);
        var subjects = ArgumentCaptor.forClass(UUID.class);
        var snapshots = ArgumentCaptor.forClass(String.class);
        verify(f.repo, times(2)).insertAudit(eq(USER), eq(BRANCH),
            eq("UPDATE_TAX_INVOICE_REQUEST"), subjects.capture(), snapshots.capture());
        assertEquals(List.of(f.bookingId, second.bookingId), subjects.getAllValues());
        var mapper = new ObjectMapper();
        var firstSnapshot = mapper.readTree(snapshots.getAllValues().get(0));
        var secondSnapshot = mapper.readTree(snapshots.getAllValues().get(1));
        assertEquals("PREPARING", firstSnapshot.get("status").asText());
        assertEquals("Công ty TNHH Sao Mai Sự Kiện", firstSnapshot.get("buyerName").asText());
        assertEquals("DELIVERED", secondSnapshot.get("status").asText());
        assertEquals("EMAIL", secondSnapshot.get("deliveryResult").asText());
        assertEquals("Công ty TNHH Minh An", secondSnapshot.get("buyerName").asText());
        verify(f.repo, never()).insertRequest(any(), any(), any(), any(), any(), any(), any());
    }

    @Test void bkm082_acceptsTheCurrentVersionOnLaterUpdate() {
        var f = new Fixture("4cd08d9a-cf7d-3539-817e-1b1d0afb4713", "ACCOUNTANT");
        f.request.put("buyerName", "Công ty TNHH Sao Mai Sự Kiện");
        f.request.put("version", 0L);
        f.stubWritableBooking();
        f.stubDetail();
        when(f.repo.lockRequestProgress(f.bookingId)).thenAnswer(call -> List.of(Map.of(
            "version", f.request.get("version"), "status", f.request.get("status"),
            "delivery_result", f.request.get("deliveryResult"))));
        doAnswer(call -> {
            f.request.put("status", call.getArgument(1));
            f.request.put("deliveryResult", call.getArgument(2));
            f.request.put("version", ((Number) f.request.get("version")).longValue() + 1);
            return null;
        }).when(f.repo).updateProgress(eq(f.bookingId), anyString(), anyString(), eq(USER));
        var mapper = new ObjectMapper();
        doAnswer(call -> {
            var snapshot = mapper.readTree((String) call.getArgument(4));
            f.history.add(Map.of("action", "UPDATE_TAX_INVOICE_REQUEST", "bookingId", f.bookingId,
                "status", snapshot.get("status").asText(), "buyerName", snapshot.get("buyerName").asText()));
            return null;
        }).when(f.repo).insertAudit(eq(USER), eq(BRANCH), eq("UPDATE_TAX_INVOICE_REQUEST"),
            eq(f.bookingId), anyString());

        var preparing = f.service.progress(f.actor, f.bookingId,
            new TaxInvoiceService.Progress("PREPARING", "", 0L));
        f.assertDetail(preparing);
        assertEquals("PREPARING", f.request.get("status"));
        assertEquals(1L, f.request.get("version"));
        assertEquals(2, f.history.size());
        var issued = f.service.progress(f.actor, f.bookingId,
            new TaxInvoiceService.Progress("ISSUED", "", 1L));
        f.assertDetail(issued);
        assertEquals("ISSUED", f.request.get("status"));
        assertEquals(2L, f.request.get("version"));
        assertEquals(3, f.history.size());
        assertEquals(List.of("CREATE_TAX_INVOICE_REQUEST", "UPDATE_TAX_INVOICE_REQUEST", "UPDATE_TAX_INVOICE_REQUEST"),
            f.history.stream().map(event -> event.get("action")).toList());
        assertEquals(List.of("REQUESTED", "PREPARING", "ISSUED"),
            f.history.stream().map(event -> event.get("status")).toList());
        assertTrue(f.history.stream().allMatch(event -> f.bookingId.equals(event.get("bookingId"))));
        var ordered = inOrder(f.repo);
        ordered.verify(f.repo).updateProgress(f.bookingId, "PREPARING", "", USER);
        ordered.verify(f.repo).updateProgress(f.bookingId, "ISSUED", "", USER);
        var snapshots = ArgumentCaptor.forClass(String.class);
        verify(f.repo, times(2)).insertAudit(eq(USER), eq(BRANCH), eq("UPDATE_TAX_INVOICE_REQUEST"),
            eq(f.bookingId), snapshots.capture());
        var first = mapper.readTree(snapshots.getAllValues().get(0));
        var second = mapper.readTree(snapshots.getAllValues().get(1));
        assertEquals("PREPARING", first.get("status").asText());
        assertEquals(1L, first.get("version").asLong());
        assertEquals("ISSUED", second.get("status").asText());
        assertEquals(2L, second.get("version").asLong());
        for (var snapshot : List.of(first, second)) {
            assertEquals("Công ty TNHH Sao Mai Sự Kiện", snapshot.get("buyerName").asText());
            assertEquals("", snapshot.get("deliveryResult").asText());
        }
        verify(f.repo, never()).insertRequest(any(), any(), any(), any(), any(), any(), any());
    }

    @Test void bkm093_createsSaoMaiInvoiceRequestWithReceptionistIdentity() {
        var f = new Fixture("16079df4-2b0f-33bd-a3a3-8e99cb65eef3", "RECEPTIONIST");
        f.stubWritableBooking();
        f.stubDetail();
        when(f.repo.hasSettledBill(f.bookingId)).thenReturn(true);
        when(f.repo.requestExists(f.bookingId)).thenReturn(false);
        var input = new TaxInvoiceService.Request("Công ty TNHH Sao Mai Sự Kiện", "0101234567",
            "12 phố Hoa Bằng, Hà Nội", "ketoan.saomai@example.com", "Xuất hóa đơn cho buổi chiếu riêng");
        f.assertDetail(f.service.create(f.actor, f.bookingId, input));
        verify(f.repo).insertRequest(f.bookingId, "Công ty TNHH Sao Mai Sự Kiện", "0101234567",
            "12 phố Hoa Bằng, Hà Nội", "ketoan.saomai@example.com", "Xuất hóa đơn cho buổi chiếu riêng", USER);
        f.assertAudit("CREATE_TAX_INVOICE_REQUEST", "REQUESTED", "");
        verify(f.repo, never()).updateProgress(any(), any(), any(), any());
    }

    @Test
    void taxLookup_requiresAnActiveBranchAndANewRequestForASettledBooking() {
        var f = new Fixture("478498f4-b672-485a-a18a-b367ef62d101", "RECEPTIONIST");
        f.stubDetail();
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> f.service.requireTaxLookupAccess(f.actor, f.bookingId)).status());
        when(f.repo.hasSettledBill(f.bookingId)).thenReturn(true);
        when(f.repo.requestExists(f.bookingId)).thenReturn(true);
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> f.service.requireTaxLookupAccess(f.actor, f.bookingId)).status());
        when(f.repo.requestExists(f.bookingId)).thenReturn(false);
        assertDoesNotThrow(() -> f.service.requireTaxLookupAccess(f.actor, f.bookingId));
        f.booking.put("status", "SUSPENDED");
        assertEquals(403, assertThrows(AuthFailure.class,
            () -> f.service.requireTaxLookupAccess(f.actor, f.bookingId)).status());
        f.assertNoWrites();
    }

    @Test
    void taxLookup_readOnlyOrWrongRole_neverLoadsBooking() {
        var f = new Fixture("478498f4-b672-485a-a18a-b367ef62d102", "ACCOUNTANT");
        var readOnly = new Identity(USER, "operator", "RECEPTIONIST", "/", BRANCH, "Hoa Bằng", true);
        for (var actor : Arrays.asList(null, f.actor, readOnly)) {
            assertEquals(403, assertThrows(AuthFailure.class,
                () -> f.service.requireTaxLookupAccess(actor, f.bookingId)).status());
        }
        verify(f.repo, never()).findBookingWithBranch(any(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"state\":\"REJECTED\"}", "{\"mode\":\"MOCK\",\"state\":\"SIMULATED\"}"})
    void updateBuyer_editableInvoice_normalizesInputAndAuditsTheNewBuyer(String json) {
        var f = new Fixture("478498f4-b672-485a-a18a-b367ef62d103", "ACCOUNTANT");
        f.stubWritableBooking();
        f.stubDetail();
        var row = new LinkedHashMap<String, Object>(Map.of("version", 3L, "status", "PREPARING"));
        if (!json.isEmpty()) row.put("einvoice", json);
        when(f.repo.lockRequestProgress(f.bookingId)).thenReturn(List.of(row));
        var input = new TaxInvoiceService.BuyerUpdate("  Đơn vị A  ", " 0101234567001 ",
            "  Hải Phòng  ", "BUYER@example.com", 3L);

        f.assertDetail(f.service.updateBuyer(f.actor, f.bookingId, input));

        verify(f.repo).updateBuyer(f.bookingId, "Đơn vị A", "0101234567-001", "Hải Phòng", "buyer@example.com", USER);
        f.assertAudit("UPDATE_TAX_INVOICE_BUYER", "REQUESTED", "");
    }

    @ParameterizedTest
    @CsvSource({"REQUESTED, ISSUED, 3", "DELIVERED, REJECTED, 3", "PREPARING, SENDING, 3", "PREPARING, REJECTED, 2"})
    void updateBuyer_lockedOrStaleInvoice_doesNotWrite(String status, String providerState, long version) {
        var f = new Fixture("478498f4-b672-485a-a18a-b367ef62d104", "ACCOUNTANT");
        f.stubWritableBooking();
        when(f.repo.lockRequestProgress(f.bookingId)).thenReturn(List.of(Map.of(
            "version", 3L, "status", status, "einvoice", "{\"state\":\"" + providerState + "\"}")));

        var input = new TaxInvoiceService.BuyerUpdate("Buyer", "0100000000", "Hải Phòng", "buyer@example.com", version);
        assertEquals(409, assertThrows(AuthFailure.class, () -> f.service.updateBuyer(f.actor, f.bookingId, input)).status());
        verify(f.repo, never()).updateBuyer(any(), anyString(), anyString(), anyString(), anyString(), any());
        f.assertNoWrites();
    }

    @ParameterizedTest
    @CsvSource({
        "0101234567, 0101234567", "0101234567001, 0101234567-001", "0101234567-001, 0101234567-001",
        "012345678901, 012345678901"
    })
    void validateBuyer_validBusinessOrPersonalCode_preservesMeaning(String input, String expected) {
        assertEquals(new TaxInvoiceService.BuyerDetails("Buyer", expected, "Hải Phòng", "buyer@example.com"),
            TaxInvoiceService.validateBuyer(" Buyer ", input, " Hải Phòng ", " BUYER@example.com "));
    }

    @ParameterizedTest
    @CsvSource({"abc, buyer@example.com", "0101234567, broken-mail"})
    void create_invalidBuyerInput_failsBeforePersistence(String taxCode, String email) {
        var f = new Fixture("478498f4-b672-485a-a18a-b367ef62d105", "RECEPTIONIST");
        f.stubWritableBooking();
        when(f.repo.hasSettledBill(f.bookingId)).thenReturn(true);
        var input = new TaxInvoiceService.Request("Buyer", taxCode, "Hải Phòng", email, null);
        assertEquals(400, assertThrows(AuthFailure.class, () -> f.service.create(f.actor, f.bookingId, input)).status());
        f.assertNoWrites();
    }

    @Test
    void markRead_existingRequest_tracksTheAccountantSeparately() {
        var f = new Fixture("478498f4-b672-485a-a18a-b367ef62d106", "ACCOUNTANT");
        when(f.repo.requestExists(f.bookingId)).thenReturn(true);
        f.service.read(f.actor, f.bookingId);
        verify(f.repo).markRead(f.bookingId, USER);
        when(f.repo.requestExists(f.bookingId)).thenReturn(false);
        assertEquals(404, assertThrows(AuthFailure.class, () -> f.service.read(f.actor, f.bookingId)).status());
    }

    private static class Fixture {
        final TaxInvoiceRepository repo;
        final TaxInvoiceService service;
        final UUID bookingId;
        final Identity actor;
        final Map<String, Object> booking = new LinkedHashMap<>();
        final Map<String, Object> request = new LinkedHashMap<>();
        final List<Map<String, Object>> history = new ArrayList<>();

        Fixture(String id, String role) {
            this(id, role, mock(TaxInvoiceRepository.class));
        }

        Fixture(String id, String role, TaxInvoiceRepository repository) {
            repo = repository;
            service = new TaxInvoiceService(repo, new ObjectMapper());
            bookingId = UUID.fromString(id);
            actor = new Identity(USER, role.equals("RECEPTIONIST") ? "builanhan" : "ketoan", role, "/", BRANCH, "Hoa Bằng");
            booking.put("id", bookingId);
            booking.put("code", "BK-HB-1201");
            booking.put("branch_id", BRANCH);
            booking.put("status", "ACTIVE");
            booking.put("name", "Hoa Bằng");
            request.put("status", "REQUESTED");
            request.put("deliveryResult", "");
            history.add(Map.of("action", "CREATE_TAX_INVOICE_REQUEST", "bookingId", bookingId, "status", "REQUESTED"));
            when(repo.isActiveAccountInScope(USER, role, BRANCH)).thenReturn(true);
        }

        void stubWritableBooking() {
            when(repo.findBookingWithBranch(bookingId, true)).thenReturn(List.of(booking));
        }

        void stubDetail() {
            when(repo.findBookingWithBranch(bookingId, false)).thenReturn(List.of(booking));
            when(repo.findRequest(bookingId)).thenReturn(List.of(request));
            when(repo.getRequest(bookingId)).thenReturn(request);
            when(repo.findHistory(bookingId)).thenReturn(history);
        }

        void stubProgress(long version) {
            stubWritableBooking();
            when(repo.lockRequestProgress(bookingId)).thenReturn(List.of(Map.of(
                "version", version, "status", "REQUESTED", "delivery_result", "")));
        }

        void assertProgress(String status, String delivery, long version) {
            stubProgressWrites(version);
            assertDetail(service.progress(actor, bookingId, new TaxInvoiceService.Progress(status, delivery, version)));
            verify(repo).updateProgress(bookingId, status, delivery, USER);
            assertAudit("UPDATE_TAX_INVOICE_REQUEST", status, delivery);
            verify(repo, never()).insertRequest(any(), any(), any(), any(), any(), any(), any());
        }

        void stubProgressWrites(long version) {
            stubProgress(version);
            stubDetail();
            doAnswer(call -> { request.put("status", call.getArgument(1));
                request.put("deliveryResult", call.getArgument(2)); return null;
            }).when(repo).updateProgress(eq(bookingId), anyString(), anyString(), eq(USER));
        }

        void assertRejected(TaxInvoiceService.Progress input, int status, String message) {
            var error = assertThrows(AuthFailure.class, () -> service.progress(actor, bookingId, input));
            assertEquals(status, error.status());
            assertEquals(message, error.getMessage());
            assertNoWrites();
        }

        void assertDetail(Map<String, Object> detail) {
            assertEquals(bookingId, detail.get("bookingId"));
            assertEquals("BK-HB-1201", detail.get("bookingCode"));
            assertSame(request, detail.get("request"));
            assertSame(history, detail.get("history"));
        }

        void assertAudit(String action, String status, String delivery) {
            var json = ArgumentCaptor.forClass(String.class);
            verify(repo).insertAudit(eq(USER), eq(BRANCH), eq(action), eq(bookingId), json.capture());
            // Assert the serialized snapshot without constructing expected JSON through the same serializer.
            var snapshot = new ObjectMapper().readTree(json.getValue());
            assertEquals(status, snapshot.get("status").asText());
            assertEquals(delivery, snapshot.get("deliveryResult").asText());
        }

        void assertNoWrites() {
            verify(repo, never()).updateProgress(any(), any(), any(), any());
            verify(repo, never()).insertRequest(any(), any(), any(), any(), any(), any(), any());
            verify(repo, never()).insertAudit(any(), any(), any(), any(), any());
        }
    }
}
