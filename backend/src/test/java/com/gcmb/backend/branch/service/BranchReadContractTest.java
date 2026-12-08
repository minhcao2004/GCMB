/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra hợp đồng truy vấn cơ sở và xử lý mã không tồn tại.
 */
package com.gcmb.backend.branch.service;

import com.gcmb.backend.branch.repository.BranchRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BranchReadContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private final BranchRepository repository=mock(BranchRepository.class);
    private final BranchAdministrationService service=new BranchAdministrationService(repository);
    private final Map<String,Object> branch=Map.of("id",BRANCH,"code","HN_HOA_BANG","branchName","Hoa Bằng","status","ACTIVE");

    static Stream<Arguments> reads() {
        return Stream.of(
            Arguments.of("BRM-036","list"),Arguments.of("BRM-037","get"),
            Arguments.of("BRM-039","staff"),Arguments.of("BRM-040","history"),
            Arguments.of("BRM-041","managers"),Arguments.of("BRM-050","blockers"));
    }

    @ParameterizedTest(name="{0} | read {1}")
    @MethodSource("reads")
    void returnsRepositoryProjectionWithoutWriting(String id,String operation) {
        List<Map<String,Object>> projection=List.of(branch,Map.of("id",UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a49"),"code","HCM_AU_CO"));
        switch(operation) {
            case "list" -> {
                when(repository.findAll()).thenReturn(projection);
                assertSame(projection,service.list());
                verify(repository).findAll();
            }
            case "managers" -> {
                when(repository.findManagerCandidates()).thenReturn(projection);
                assertSame(projection,service.managers());
                verify(repository).findManagerCandidates();
            }
            default -> {
                when(repository.findById(BRANCH)).thenReturn(List.of(branch));
                switch(operation) {
                    case "get" -> assertSame(branch,service.get(BRANCH));
                    case "staff" -> {
                        when(repository.findCurrentStaff(BRANCH)).thenReturn(projection);
                        assertSame(projection,service.staff(BRANCH));
                        verify(repository).findCurrentStaff(BRANCH);
                    }
                    case "history" -> {
                        when(repository.findHistory(BRANCH)).thenReturn(projection);
                        assertSame(projection,service.history(BRANCH));
                        verify(repository).findHistory(BRANCH);
                    }
                    case "blockers" -> {
                        when(repository.findOpenWork(BRANCH)).thenReturn(projection);
                        assertSame(projection,service.blockers(BRANCH));
                        verify(repository).findOpenWork(BRANCH);
                    }
                    default -> fail(operation);
                }
                verify(repository).findById(BRANCH);
            }
        }
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("BRM-038 | missing branch")
    void rejectsUnknownBranch() {
        UUID id=UUID.fromString("fc32bfaf-f8ad-3587-ae58-80ebb2915c62");
        when(repository.findById(id)).thenReturn(List.of());
        var error=assertThrows(ResponseStatusException.class,()->service.get(id));
        assertEquals(404,error.getStatusCode().value());
        assertEquals("Không tìm thấy cơ sở.",error.getReason());
        verify(repository).findById(id);
        verifyNoMoreInteractions(repository);
    }
}
