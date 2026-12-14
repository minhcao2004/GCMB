/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra giao dịch ghi lịch sử khi thay đổi phòng.
 */
package com.gcmb.backend.audit.service;

import com.gcmb.backend.audit.repository.MutationAuditRepository;
import com.gcmb.backend.auth.dto.Identity;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.stream.Stream;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MutationAuditTest {
    static Stream<Arguments> assetMutations() {
        return Stream.of(
            Arguments.of("ALM-016", "ASSET_CATEGORY", "asset_category",
                "423c7364-ae76-c86e-adbd-4778f925c0d1", "UPDATE_ASSET_CATEGORY", "name",
                "Thiết bị âm thanh", "Thiết bị âm thanh phòng chiếu"),
            Arguments.of("ALM-017", "ASSET", "asset",
                "10d27c9e-fedb-aefa-d9f0-3d402df0ece7", "UPDATE_ASSET", "name",
                "Máy chiếu phòng K01", "Máy chiếu laser phòng K01"),
            Arguments.of("ALM-018", "INCIDENT", "asset_incident",
                "3fcaed8e-1936-32d0-ac2b-bfbb5a0c33a7", "UPDATE_INCIDENT", "description",
                "Máy chiếu chập chờn", "Máy chiếu nhấp nháy sau 15 phút sử dụng"),
            Arguments.of("ALM-019", "TRANSFER", "asset_transfer",
                "c06594de-5548-3ee7-a74c-e74a6a19f6bf", "UPDATE_TRANSFER", "reason",
                "Điều phối thiết bị", "Bổ sung máy chiếu dự phòng cho cơ sở Âu Cơ")
        );
    }

    @ParameterizedTest(name = "{0} | {1} | snapshot before and after")
    @MethodSource("assetMutations")
    void recordsAssetMutation(String caseId, String entityType, String table, String identifier,
            String action, String field, String previous, String updated) {
        UUID entityId = UUID.fromString(identifier);
        String before = "{\"" + field + "\":\"" + previous + "\"}";
        String after = "{\"" + field + "\":\"" + updated + "\"}";
        when(repository.lockAndSnapshot(entityType, table, entityId)).thenReturn(before, after);

        UUID result = audit.record(action, entityType, entityId, () -> entityId, null);

        assertEquals(entityId, result);
        var calls = inOrder(repository, manager);
        calls.verify(manager).getTransaction(any(TransactionDefinition.class));
        calls.verify(repository, org.mockito.Mockito.times(2)).lockAndSnapshot(entityType, table, entityId);
        calls.verify(repository).insertEvent(ACTOR_ID, action, entityType, entityId,
            before, after, null, ACTOR_ROLE);
        calls.verify(manager).commit(transaction);
        verifyNoMoreInteractions(repository);
    }

    private static final UUID ROOM_ID = UUID.fromString("cec0740f-5b44-4d13-9c7b-2de627b23b5f");
    private static final UUID ACTOR_ID = UUID.fromString("378fd8e4-d86b-11ef-9cd2-0242ac120002");
    private static final String ACTOR_ROLE = "HEAD_OFFICE_MANAGER";
    private static final String BEFORE = "{\"name\":\"Phòng Queen Hoa Bằng\",\"capacity\":4}";
    private static final String UPDATED = "{\"name\":\"Phòng được cập nhật UT\",\"capacity\":4}";

    @Mock
    private MutationAuditRepository repository;

    @Mock
    private PlatformTransactionManager manager;

    private SimpleTransactionStatus transaction;
    private MutationAudit audit;

    @BeforeEach
    void setUp() {
        transaction = new SimpleTransactionStatus();
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(transaction);
        audit = new MutationAudit(repository, manager);
        Identity actor = new Identity(ACTOR_ID, "qlcc", ACTOR_ROLE, "/", null, null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(actor, null, java.util.List.of()));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("ALM-020 | audits creation using the new room identifier")
    void recordsNewRoom() {
        UUID newRoom = UUID.fromString("4471e673-dd2c-43e2-9e04-8c84860ba3d1");
        String snapshot = "{\"name\":\"Phòng mới UT\",\"mode\":\"CINEMA\",\"capacity\":4}";
        when(repository.lockAndSnapshot("ROOM", "room", newRoom)).thenReturn(snapshot);

        UUID returned = audit.record("CREATE_ROOM", "ROOM", null, () -> newRoom, result -> result);

        assertEquals(newRoom, returned);
        var calls = inOrder(repository, manager);
        calls.verify(manager).getTransaction(any(TransactionDefinition.class));
        calls.verify(repository).lockAndSnapshot("ROOM", "room", newRoom);
        calls.verify(repository).insertEvent(ACTOR_ID, "CREATE_ROOM", "ROOM", newRoom,
                null, snapshot, null, ACTOR_ROLE);
        calls.verify(manager).commit(transaction);
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("ALM-021 | audits a room update with before and after")
    void recordsChangedRoom() {
        when(repository.lockAndSnapshot("ROOM", "room", ROOM_ID)).thenReturn(BEFORE, UPDATED);

        audit.record("UPDATE_ROOM", "ROOM", ROOM_ID, () -> ROOM_ID, null);

        verify(repository).insertEvent(ACTOR_ID, "UPDATE_ROOM", "ROOM", ROOM_ID,
                BEFORE, UPDATED, null, ACTOR_ROLE);
    }

    @Test
    @DisplayName("ALM-022 | unchanged room returns without writing an event")
    void skipsIdenticalSnapshots() {
        when(repository.lockAndSnapshot("ROOM", "room", ROOM_ID)).thenReturn(BEFORE);

        UUID returned = audit.record("UPDATE_ROOM", "ROOM", ROOM_ID, () -> ROOM_ID, null);

        assertEquals(ROOM_ID, returned);
        verify(repository, org.mockito.Mockito.times(2)).lockAndSnapshot("ROOM", "room", ROOM_ID);
        verifyNoMoreInteractions(repository);
        verify(manager).commit(transaction);
    }

    @Test
    @DisplayName("ALM-023 | business failure rolls back without writing an event")
    void rollsBackWhenMutationFails() {
        when(repository.lockAndSnapshot("ROOM", "room", ROOM_ID)).thenReturn(BEFORE);
        IllegalStateException original = new IllegalStateException("Không thể cập nhật phòng Q01");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> audit.record("UPDATE_ROOM", "ROOM", ROOM_ID, () -> { throw original; }, null));

        assertSame(original, failure);
        verify(repository).lockAndSnapshot("ROOM", "room", ROOM_ID);
        verifyNoMoreInteractions(repository);
        verify(manager).rollback(transaction);
    }

    @Test
    @DisplayName("ALM-024 | audits a deletion with the original room snapshot")
    void recordsDeletedRoom() {
        UUID deleted = UUID.fromString("001ebe2b-a268-3257-8340-2c17005f9cc9");
        when(repository.lockAndSnapshot("ROOM", "room", deleted)).thenReturn(BEFORE, (String) null);

        audit.record("DELETE_ROOM", "ROOM", deleted, () -> null, null);

        verify(repository).insertEvent(ACTOR_ID, "DELETE_ROOM", "ROOM", deleted,
                BEFORE, null, null, ACTOR_ROLE);
    }

    @Test
    @DisplayName("ALM-026 | writes metadata and snapshots in the same transaction")
    void recordsRoomChangeWithMetadata() {
        String metadata = "{\"testSource\":\"JUnit\",\"testCaseId\":\"ALM-026\"}";
        when(repository.lockAndSnapshot("ROOM", "room", ROOM_ID)).thenReturn(BEFORE, UPDATED);

        audit.recordWithMetadata("UPDATE_ROOM", "ROOM", ROOM_ID, () -> ROOM_ID, null, metadata);

        var calls = inOrder(repository, manager);
        calls.verify(manager).getTransaction(any(TransactionDefinition.class));
        calls.verify(repository, org.mockito.Mockito.times(2)).lockAndSnapshot("ROOM", "room", ROOM_ID);
        calls.verify(repository).insertEvent(ACTOR_ID, "UPDATE_ROOM", "ROOM", ROOM_ID,
                BEFORE, UPDATED, metadata, ACTOR_ROLE);
        calls.verify(manager).commit(transaction);
        verifyNoMoreInteractions(repository);
    }
}
