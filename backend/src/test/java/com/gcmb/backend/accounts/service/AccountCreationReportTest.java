package com.gcmb.backend.accounts.service;
import com.gcmb.backend.accounts.dto.AccountDtos.*;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
class AccountCreationReportTest {
 static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"),OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b"),HEAD=UUID.fromString("47570000-0000-4000-8000-000000000001"),MANAGER=UUID.fromString("47570000-0000-4000-8000-000000000003"),CREATED=UUID.fromString("47570000-0000-4000-8000-000000000099"),ROLE=UUID.fromString("47570000-0000-4000-8000-000000000050");
 static Stream<Arguments> inputs(){return Stream.of(Arguments.of("UAM-001",new CreateAccount(UUID.fromString("05153e31-68b1-3cab-a45a-eeced1d56bba"),"lanhan.hoabang.001","Manual@1234","lanhan.hoabang.001@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-002",new CreateAccount(UUID.fromString("5c923edf-2279-3588-b767-c3aee0a68ae5"),"lanhan.hoabang.002","Manual@1234","lanhan.hoabang.002@example.com","BRANCH_MANAGER",BRANCH)),
Arguments.of("UAM-003",new CreateAccount(UUID.fromString("01ecfd55-631d-363a-aa8e-08f2d9dd287a"),"lanhan.hoabang.003","Manual@1234","lanhan.hoabang.003@example.com","ACCOUNTANT",null)),
Arguments.of("UAM-004",new CreateAccount(UUID.fromString("eccf46fa-bafc-3b67-9921-c2abbcf41fe5"),"lanhan.hoabang.004","Manual@1234","lanhan.hoabang.004@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-005",new CreateAccount(UUID.fromString("a1ace439-c231-3a5b-ae81-1e166ae5fbe5"),"lanhan.hoabang.005","Manual@1234","lanhan.hoabang.005@example.com","RECEPTIONIST",OTHER)),
Arguments.of("UAM-006",new CreateAccount(UUID.fromString("0a5ce3fe-7e71-3ed5-90f8-3087b74cdb80"),"lanhan.hoabang.006","Manual@1234","lanhan.hoabang.006@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-007",new CreateAccount(UUID.fromString("cf48c1b8-684c-3bfd-bc1b-2c7f22e6bf2f"),"lanhan.hoabang.007","Manual@1234","lanhan.hoabang.007@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-017",new CreateAccount(UUID.fromString("9b3e3f36-2d04-3c6c-ac57-1d7e010e6d1f"),"builanhan","Manual@1234","lanhan.hoabang.017@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-018",new CreateAccount(UUID.fromString("af5a46d7-efa5-32ce-ab00-e1f9884166e9"),"builanhan","Manual@1234","lanhan.hoabang.018@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-023",new CreateAccount(UUID.fromString("42154fab-1dd9-3376-96c8-386888ee7c62"),"lanhan.hoabang.023","Manual@1234","builanhan.letan.hoabang.genzcinema.taikhoannhanvien.ca.toi.thang@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-025",new CreateAccount(UUID.fromString("bf20bd9b-4bc4-31df-aaba-18ad8f76f9ef"),"lanhan.hoabang.025","Manual@1234","builanhan.letan.hoabang.genzcinema.taikhoannhanvien.ca.toi.thang@genzcinema-hoabang-quanly-vanhanh-dichvu-datphong-nhanvien-nam2.genzcinema-hoabang-quanly-vanhanh-dichvu-datphong-nhanvien-nam2.genzcinema-hoabang-quanly-vanhanh-dichvu-datphong-nhanvien-na","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-027",new CreateAccount(UUID.fromString("c74afbe6-ef80-3899-b407-055afca0cfe9"),"lanhan.hoabang.027","Manual@1234","builanhan@genzcinema.vn","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-028",new CreateAccount(UUID.fromString("31a9a15b-b45c-370d-b6e8-8b29de80d950"),"lanhan.hoabang.028","Manual@1234","builanhan@genzcinema.vn","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-032",new CreateAccount(UUID.fromString("22fab9b0-4ba3-3332-a240-b92c1625eb29"),"lanhan.hoabang.032","Aa1!abcd","lanhan.hoabang.032@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-033",new CreateAccount(UUID.fromString("1411937d-a8af-3d7a-a90c-012fd68143cc"),"lanhan.hoabang.033","MatKhauKiemThuNhanVienLeTanHoaBangThangMuoiHaiNam2026@1234567890","lanhan.hoabang.033@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-047",new CreateAccount(UUID.fromString("32ac8c5e-64b1-3144-a9a2-d0b779f020d2"),"lanhan.hoabang.047","Manual@1234","lanhan.hoabang.047@example.com","ACCOUNTANT",BRANCH)),
Arguments.of("UAM-048",new CreateAccount(UUID.fromString("b51b1244-798b-353f-b090-266d8d2e270d"),"lanhan.hoabang.048","Manual@1234","lanhan.hoabang.048@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-049",null),
Arguments.of("UAM-050",new CreateAccount(UUID.fromString("53a3e3d1-79cc-38d0-a98d-53f0082dd64f"),"lanhan.hoabang.050","Manual@1234","lanhan.hoabang.050@example.com","HEAD_OFFICE_MANAGER",null)),
Arguments.of("UAM-051",new CreateAccount(UUID.fromString("a8f87935-588e-417d-9186-af8cf68cbf04"),"lanhan.hoabang.051","Manual@1234","lanhan.hoabang.051@example.com","RECEPTIONIST",BRANCH)),
Arguments.of("UAM-109",new CreateAccount(UUID.fromString("bd8b7761-17e3-3e5e-a719-061077e5431e"),"lanhan.hoabang.109","Manual@1234","lanhan.hoabang.109@example.com","RECEPTIONIST",BRANCH)));}
 @ParameterizedTest(name="{0}") @MethodSource("inputs")
 void createsOrRejectsAccountWithReportInput(String id,CreateAccount input){
  int n=Integer.parseInt(id.substring(4));var repo=mock(AccountRepository.class);var branches=mock(BranchAdministrationService.class);var crypto=spy(new AuthCrypto());var service=new AccountService(repo,crypto,branches);
  boolean manager=Set.of(4,5,50,51).contains(n),denied=Set.of(5,6,50,51).contains(n);
  var actor=new Identity(manager?MANAGER:HEAD,manager?"qlcs.hoabang":n==6?"ketoan":"qlcc",manager?"BRANCH_MANAGER":n==6?"ACCOUNTANT":"HEAD_OFFICE_MANAGER","/dashboard",manager?BRANCH:null,"Hoa Bằng");
  if(n==49){assertEquals("Vui lòng bổ sung thông tin tài khoản.",assertThrows(AuthFailure.class,()->service.create(null,actor)).getMessage());verifyNoInteractions(repo,branches);return;}
  when(repo.manages(MANAGER,BRANCH,true)).thenReturn(true);when(repo.employeeInBranch(input.employeeId(),BRANCH)).thenReturn(n!=51);
  if(denied){assertEquals("Bạn không có quyền tạo đối với tài khoản.",assertThrows(AuthFailure.class,()->service.create(input,actor)).getMessage());verify(repo,never()).insert(any(),any(),any(),any(),any(),any());verifyNoInteractions(branches);return;}
  var linked=new AtomicBoolean();when(repo.lockAvailableEmployee(input.employeeId())).thenAnswer(c->!linked.get());when(repo.roleId(input.role())).thenReturn(ROLE);when(repo.activeBranch(any())).thenReturn(true);when(repo.exists("username",input.username())).thenReturn(n==17||n==18);when(repo.emailReserved(input.email().toLowerCase(Locale.ROOT),input.employeeId(),null)).thenReturn(n==27||n==28);
  String error=n==17||n==18?"Tên đăng nhập này đã được sử dụng. Vui lòng chọn tên khác.":n==27||n==28?"Email này đã được sử dụng cho tài khoản khác. Vui lòng nhập email khác.":n==47?"Vai trò này có phạm vi toàn chuỗi":null;
  if(error!=null){assertEquals(error,assertThrows(AuthFailure.class,()->service.create(input,actor)).getMessage());verify(repo,never()).insert(any(),any(),any(),any(),any(),any());verifyNoInteractions(branches);return;}
  final String[] storedHash={null};doAnswer(c->{assertSame(input,c.getArgument(0));assertEquals(input.username().trim(),c.getArgument(1));assertEquals(input.email().trim().toLowerCase(Locale.ROOT),c.getArgument(2));storedHash[0]=c.getArgument(3);assertNotEquals(input.password(),storedHash[0]);assertTrue(crypto.matches(input.password(),storedHash[0]));assertEquals(ROLE,c.getArgument(4));assertEquals(actor.id(),c.getArgument(5));linked.set(true);return CREATED;}).when(repo).insert(any(),any(),any(),any(),any(),any());
  var expected=new AccountView(CREATED,"Bùi Lan Hân","NV-HB-"+String.format("%03d",n),input.username().trim(),input.email().trim().toLowerCase(Locale.ROOT),input.role(),input.branchId(),input.branchId()==null?"Toàn chuỗi":"Hoa Bằng","ACTIVE");when(repo.find(CREATED)).thenReturn(expected);
  assertSame(expected,service.create(input,actor));assertNotNull(storedHash[0]);verify(repo).insert(any(),any(),any(),any(),any(),any());
  if(n==2)verify(branches).syncAccountManager(CREATED,actor.id());else verifyNoInteractions(branches);
  if(n==7){assertEquals("Chỉ có thể tạo tài khoản cho nhân viên đang hoạt động và chưa có tài khoản. Vui lòng chọn nhân viên khác.",assertThrows(AuthFailure.class,()->service.create(input,actor)).getMessage());verify(repo,times(1)).insert(any(),any(),any(),any(),any(),any());}
 }
}
