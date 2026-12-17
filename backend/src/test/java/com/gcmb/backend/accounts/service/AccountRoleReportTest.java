package com.gcmb.backend.accounts.service;
import com.gcmb.backend.accounts.dto.AccountDtos.*;
import com.gcmb.backend.accounts.dto.AccountAccessDtos.*;
import com.gcmb.backend.accounts.repository.*;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.exception.AuthFailure;
import java.util.*;import java.util.concurrent.atomic.AtomicReference;import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;import static org.mockito.ArgumentMatchers.*;import static org.mockito.Mockito.*;
class AccountRoleReportTest{
 static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"),OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b"),HEAD=UUID.fromString("47570000-0000-4000-8000-000000000001"),TARGET=UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),MANAGER=UUID.fromString("47570000-0000-4000-8000-000000000003"),ROLE=UUID.fromString("47570000-0000-4000-8000-000000000050");
 static Stream<Arguments> commands(){return Stream.of(Arguments.of("UAM-069",new SetRole("ACCOUNTANT",null,null)),
Arguments.of("UAM-070",new SetRole("RECEPTIONIST",BRANCH,null)),
Arguments.of("UAM-071",new SetRole("BRANCH_MANAGER",BRANCH,null)),
Arguments.of("UAM-072",new SetRole("BRANCH_MANAGER",BRANCH,List.of(BRANCH,OTHER))),
Arguments.of("UAM-073",new SetRole("BRANCH_MANAGER",BRANCH,List.of(BRANCH))),
Arguments.of("UAM-074",new SetRole(null,null,null)),
Arguments.of("UAM-075",new SetRole("UNKNOWN_ROLE",null,null)),
Arguments.of("UAM-076",new SetRole("ACCOUNTANT",BRANCH,null)),
Arguments.of("UAM-077",new SetRole("RECEPTIONIST",null,null)),
Arguments.of("UAM-078",new SetRole("RECEPTIONIST",BRANCH,null)),
Arguments.of("UAM-079",new SetRole("BRANCH_MANAGER",BRANCH,List.of(BRANCH,OTHER))),
Arguments.of("UAM-080",new SetRole("RECEPTIONIST",BRANCH,null)),


Arguments.of("UAM-083",new SetRole("ACCOUNTANT",null,null)));}
 @ParameterizedTest(name="{0}")@MethodSource("commands")void assignsRoleAndRevokesOldScope(String id,SetRole input){
  int n=Integer.parseInt(id.substring(4));UUID key=n==83?MANAGER:TARGET;String oldRole=n==70?"ACCOUNTANT":n==73||n==83?"BRANCH_MANAGER":"RECEPTIONIST";
  var repo=mock(AccountRepository.class);var access=mock(AccountAccessRepository.class);var branches=mock(BranchAdministrationService.class);var service=new AccountAccessService(repo,access,branches);
  var before=new AccountView(key,"Bùi Lan Hân","NV09007",n==83?"qlcs.hoabang":"builanhan","builanhan@genzcinema.vn",oldRole,n==70?null:BRANCH,n==70?"Toàn chuỗi":"Hoa Bằng","ACTIVE",n==73?List.of(BRANCH,OTHER):n==83?List.of(BRANCH):List.of());
  var stored=new AtomicReference<>(before);when(access.lockManagement(HEAD)).thenReturn(true);when(access.lockAccount(key)).thenReturn(true);when(repo.find(key)).thenAnswer(c->stored.get());when(repo.roleId(any())).thenAnswer(c->c.getArgument(0)==null||c.getArgument(0).equals("UNKNOWN_ROLE")?null:ROLE);when(repo.activeBranch(BRANCH)).thenReturn(n!=78);when(repo.activeBranch(OTHER)).thenReturn(n!=79);when(repo.branchName(BRANCH)).thenReturn("GenZ Cinema Hoa Bằng");when(repo.branchName(OTHER)).thenReturn("GenZ Cinema Âu Cơ");
  String message=n==74||n==75?"Vui lòng chọn vai trò hợp lệ":n==76?"Vai trò này có phạm vi toàn chuỗi":n==77?"Vui lòng bổ sung Cơ sở.":n==78?"Cơ sở GenZ Cinema Hoa Bằng hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công.":n==79?"Cơ sở GenZ Cinema Âu Cơ hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công.":null;
  if(message!=null){var fail=assertThrows(AuthFailure.class,()->service.setRole(key,input,HEAD));assertEquals(message,fail.getMessage());assertEquals(400,fail.status());verify(access,never()).setRole(any(),any(),any());verify(access,never()).revokeTokens(any());verify(access,never()).audit(any(),any(),any(),any(),any());verifyNoInteractions(branches);assertSame(before,stored.get());return;}
  UUID primary=input.branchIds()==null?input.branchId():input.branchIds().get(0);
  doAnswer(c->{stored.set(new AccountView(key,before.employeeName(),before.employeeCode(),before.username(),before.email(),input.role(),primary,primary==null?"Toàn chuỗi":"Hoa Bằng","ACTIVE",List.of()));return null;}).when(access).setRole(key,ROLE,primary);
  doAnswer(c->{var current=stored.get();stored.set(new AccountView(key,current.employeeName(),current.employeeCode(),current.username(),current.email(),current.role(),current.branchId(),current.branchName(),current.status(),input.branchIds()));return null;}).when(branches).replaceAccountManagers(eq(key),anyList(),eq(HEAD));
  var after=service.setRole(key,input,HEAD);
  if(n==80){assertSame(before,after);verify(access,never()).setRole(any(),any(),any());verify(access,never()).revokeTokens(any());verifyNoInteractions(branches);return;}
  assertEquals(key,after.id());assertEquals(input.role(),after.role());assertEquals(primary,after.branchId());assertEquals(before.employeeName(),after.employeeName());assertEquals(before.email(),after.email());assertEquals("ACTIVE",after.status());
  verify(access).setRole(key,ROLE,primary);if(input.branchIds()==null)verify(branches).syncAccountManager(key,HEAD);else {verify(branches).replaceAccountManagers(key,input.branchIds(),HEAD);assertEquals(input.branchIds(),after.managedBranchIds());}
  verify(access).revokeTokens(key);verify(access).audit(HEAD,"SET_ACCOUNT_ROLE",before,after,null);
  var order=inOrder(access,branches);order.verify(access).setRole(key,ROLE,primary);if(input.branchIds()==null)order.verify(branches).syncAccountManager(key,HEAD);else order.verify(branches).replaceAccountManagers(key,input.branchIds(),HEAD);order.verify(access).revokeTokens(key);order.verify(access).audit(HEAD,"SET_ACCOUNT_ROLE",before,after,null);
 }
 @ParameterizedTest(name="{0}")@ValueSource(strings={"UAM-084","UAM-085"})void readsOnlyValidRolePermissions(String id){
  var repo=mock(AccountRepository.class);var access=mock(AccountAccessRepository.class);var branches=mock(BranchAdministrationService.class);var service=new AccountAccessService(repo,access,branches);String role=id.equals("UAM-084")?"RECEPTIONIST":"UNKNOWN_ROLE";
  if(id.equals("UAM-085")){assertEquals("Vai trò không hợp lệ",assertThrows(AuthFailure.class,()->service.permissions(role)).getMessage());verifyNoInteractions(access,branches);}else{when(repo.roleId(role)).thenReturn(ROLE);var expected=List.of(new PermissionView("BOOKING_VIEW","Xem booking","BRANCH"));when(access.permissions(role)).thenReturn(expected);assertSame(expected,service.permissions(role));verify(access).permissions(role);verifyNoMoreInteractions(access);verifyNoInteractions(branches);}
 }
}