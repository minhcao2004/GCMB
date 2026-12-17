package com.gcmb.backend.accounts.service;
import com.gcmb.backend.accounts.dto.AccountDtos.*;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import java.util.*;import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;import static org.mockito.ArgumentMatchers.*;import static org.mockito.Mockito.*;
class AccountReadReportTest{
 static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"),HEAD=UUID.fromString("47570000-0000-4000-8000-000000000001"),MANAGER=UUID.fromString("47570000-0000-4000-8000-000000000003"),TARGET=UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867");
 static Stream<Arguments> queries(){return Stream.of(Arguments.of("UAM-052","","",null,"",0,10),
Arguments.of("UAM-053","","",null,"",0,10),
Arguments.of("UAM-054","dangmanhtai","",null,"",0,10),
Arguments.of("UAM-055","","",null,"",0,10),
Arguments.of("UAM-056","builanhan","",null,"",0,10),
Arguments.of("UAM-057","builanhan@genzcinema.vn","",null,"",0,10),
Arguments.of("UAM-058","Bùi Lan Hân","",null,"",0,10),
Arguments.of("UAM-059","  BUI.LANHAN  ","",null,"",0,10),
Arguments.of("UAM-060","","RECEPTIONIST",null,"",0,10),
Arguments.of("UAM-061","","",BRANCH,"",0,10),
Arguments.of("UAM-062","","BRANCH_MANAGER",BRANCH,"",0,10),
Arguments.of("UAM-063","","",null,"ACTIVE",0,10),
Arguments.of("UAM-063","","",null,"REVOKED",0,10),
Arguments.of("UAM-064","builanhan","RECEPTIONIST",BRANCH,"ACTIVE",0,10),
Arguments.of("UAM-065","nhanvien.chuaduoccaptaikhoan","",null,"",0,10));}
 @ParameterizedTest(name="{0}")@MethodSource("queries")void scopesAndForwardsAccountFilters(String id,String q,String role,UUID branch,String status,int page,int size){
  var repo=mock(AccountRepository.class);var crypto=mock(AuthCrypto.class);var branches=mock(BranchAdministrationService.class);var service=new AccountService(repo,crypto,branches);boolean manager=id.equals("UAM-053")||id.equals("UAM-054");var actor=new Identity(manager?MANAGER:HEAD,manager?"qlcs.hoabang":id.equals("UAM-055")?"ketoan":"qlcc",manager?"BRANCH_MANAGER":id.equals("UAM-055")?"ACCOUNTANT":"HEAD_OFFICE_MANAGER","/dashboard",manager?BRANCH:null,"Hoa Bằng");
  if(id.equals("UAM-055")){assertEquals("Bạn không có quyền xem đối với tài khoản.",assertThrows(AuthFailure.class,()->service.list(q,role,branch,status,page,size,actor)).getMessage());verifyNoInteractions(repo,crypto,branches);return;}
  when(repo.manages(MANAGER,BRANCH,false)).thenReturn(true);UUID expectedBranch=manager?BRANCH:branch;String expectedRole=manager?"RECEPTIONIST":role;boolean empty=id.equals("UAM-054")||id.equals("UAM-065");var expected=new AccountPage(empty?List.of():List.of(new AccountView(TARGET,"Bùi Lan Hân","NV09007","builanhan","builanhan@genzcinema.vn",expectedRole.isBlank()?"RECEPTIONIST":expectedRole,expectedBranch==null?BRANCH:expectedBranch,"Hoa Bằng",status.isBlank()?"ACTIVE":status)),empty?0:1,page,size);
  when(repo.list(q.trim(),expectedRole,expectedBranch,status,page,size)).thenReturn(expected);var result=service.list(q,role,branch,status,page,size,actor);assertSame(expected,result);assertEquals(page,result.page());assertEquals(size,result.size());assertEquals(empty?0:1,result.total());verify(repo).list(q.trim(),expectedRole,expectedBranch,status,page,size);if(manager)verify(repo).manages(MANAGER,BRANCH,false);verifyNoMoreInteractions(repo);verifyNoInteractions(crypto,branches);
 }
 @ParameterizedTest(name="{0}")@ValueSource(strings={"UAM-067","UAM-068","UAM-112"})void choosesScopedOptions(String id){
  boolean manager=id.equals("UAM-068");var repo=mock(AccountRepository.class);var crypto=mock(AuthCrypto.class);var branches=mock(BranchAdministrationService.class);var service=new AccountService(repo,crypto,branches);var actor=new Identity(manager?MANAGER:HEAD,manager?"qlcs.hoabang":"qlcc",manager?"BRANCH_MANAGER":"HEAD_OFFICE_MANAGER","/dashboard",manager?BRANCH:null,"Hoa Bằng");
  var expected=new Options(List.of(new EmployeeOption(TARGET,"Bùi Lan Hân","NV09007","RECEPTIONIST","builanhan@genzcinema.vn",BRANCH,"Hoa Bằng")),List.of(new Option("RECEPTIONIST","Lễ tân")),List.of(new Option(BRANCH.toString(),"Hoa Bằng")));if(manager){when(repo.manages(MANAGER,BRANCH,false)).thenReturn(true);when(repo.branchOptions(BRANCH)).thenReturn(expected);}else when(repo.options()).thenReturn(expected);
  assertSame(expected,service.options(actor));if(manager){verify(repo).manages(MANAGER,BRANCH,false);verify(repo).branchOptions(BRANCH);}else verify(repo).options();verifyNoMoreInteractions(repo);verifyNoInteractions(crypto,branches);
 }
 @org.junit.jupiter.api.Test void returnsAssignedBranchScope(){var repo=mock(AccountRepository.class);var service=new AccountService(repo,mock(AuthCrypto.class),mock(BranchAdministrationService.class));var actor=new Identity(MANAGER,"qlcs.hoabang","BRANCH_MANAGER","/dashboard",BRANCH,"Hoa Bằng");when(repo.manages(MANAGER,BRANCH,false)).thenReturn(true);assertEquals(BRANCH,service.managerScope(actor,false));verify(repo).manages(MANAGER,BRANCH,false);verifyNoMoreInteractions(repo);}
}