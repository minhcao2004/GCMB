package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class MeInvoiceServiceTest {
    final UUID id=UUID.randomUUID(), branch=UUID.randomUUID();
    final Identity actor=new Identity(UUID.randomUUID(),"test","ACCOUNTANT","/ke-toan",null,null);
    final ObjectMapper mapper=new ObjectMapper();
    final TaxInvoiceService invoices=mock(TaxInvoiceService.class);
    final TaxInvoiceRepository repository=mock(TaxInvoiceRepository.class);
    final MeInvoiceClient client=mock(MeInvoiceClient.class);
    final AtomicLong version=new AtomicLong(1);
    final AtomicReference<String> state=new AtomicReference<>();
    MeInvoiceService service;

    @BeforeEach void setup() {
        var manager=mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(call->new SimpleTransactionStatus());
        var settings=new MeInvoiceSettings(true,"MOCK","sandbox","","","","",false);
        service=new MeInvoiceService(invoices,repository,settings,new MeInvoicePayload(),client,mapper,manager);
        when(invoices.invoiceScope(eq(actor),eq(id),anyBoolean())).thenReturn(Map.of("branch_id",branch));
        when(repository.lockRequestProgress(id)).thenAnswer(call->{
            var row=new HashMap<String,Object>();row.put("version",version.get());row.put("status","REQUESTED");
            row.put("einvoice",state.get());return List.of(row);
        });
        when(invoices.detail(actor,id)).thenAnswer(call->{
            var request=new HashMap<String,Object>();request.put("version",version.get());
            request.put("buyerName","Khách thử");request.put("eInvoice",state.get()==null?Map.of():mapper.readValue(state.get(),Map.class));
            var lines=List.of(MeInvoicePayloadTest.line("ROOM:a","ROOM",100000));
            var snapshot=new CheckoutVatPolicy(true).calculate(lines,java.math.BigDecimal.ZERO,Map.of(),LocalDate.of(2026,12,2));
            return Map.of("request",request,"bill",Map.of("status","SETTLED","grossAmount",100000,
                "discountAmount",0,"amount",108000,"vatSnapshot",snapshot,"lines",lines));
        });
        doAnswer(call->{state.set(call.getArgument(1));version.incrementAndGet();return null;})
            .when(repository).updateEInvoice(eq(id),anyString(),anyBoolean(),eq(actor.id()));
        when(client.publish(anyMap())).thenReturn(Map.of("TransactionID","MOCK-ref","InvNo","MOCK-number","InvSeries","MOCK-2026"));
    }
    MeInvoicePayload.Command command(String hash,boolean confirmed) {
        return new MeInvoicePayload.Command(1L,"MOCK-2026",LocalDate.of(2026,12,2),Map.of(),confirmed,hash);
    }
    String previewHash() {return service.preview(actor,id,command(null,false)).get("previewHash").toString();}
    @Test void duplicateConfirmedSubmissionDoesNotPublishAgain() {
        String hash=previewHash();var input=command(hash,true);
        service.issue(actor,id,input);service.issue(actor,id,input);
        verify(client,times(1)).publish(anyMap());
        verify(repository,times(2)).updateEInvoice(eq(id),anyString(),eq(false),eq(actor.id()));
        assertEquals("SIMULATED",mapper.readTree(state.get()).path("state").asText());
    }
    @Test void ambiguousOutcomeBlocksAnotherIssueAttempt() {
        when(client.publish(anyMap())).thenThrow(new MeInvoiceClient.Failure(true));
        String hash=previewHash();service.issue(actor,id,command(hash,true));
        assertEquals("UNKNOWN",mapper.readTree(state.get()).path("state").asText());
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command(hash,true)));
        verify(client,times(1)).publish(anyMap());
    }
    @Test void confirmationAndMatchingPreviewAreRequiredBeforeClaiming() {
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command("wrong",false)));
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command("wrong",true)));
        verifyNoInteractions(client);
        verify(repository,never()).updateEInvoice(any(),anyString(),anyBoolean(),any());
    }
    @Test void staleVersionDoesNotPublish() {
        String hash=previewHash();version.set(5);
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command(hash,true)));
        verifyNoInteractions(client);
    }
    @Test void providerResultIsSavedUsingTheAuthorizedClaimEvenIfScopeChangesMidFlight() {
        String hash=previewHash();
        when(client.publish(anyMap())).thenAnswer(call->{
            when(invoices.invoiceScope(actor,id,true)).thenThrow(new AuthFailure(403,"form","Branch suspended"));
            return Map.of("TransactionID","MOCK-ref","InvNo","MOCK-number","InvSeries","MOCK-2026");
        });
        service.issue(actor,id,command(hash,true));
        assertEquals("SIMULATED",mapper.readTree(state.get()).path("state").asText());
    }
}
