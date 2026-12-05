package com.gcmb.backend.booking.service;

import java.math.BigDecimal;
import java.util.*;

/** Integer VND amounts, matching the existing numeric(18,0) bill currency. */
final class InvoiceAmountWords {
    private static final String[] DIGITS={"không","một","hai","ba","bốn","năm","sáu","bảy","tám","chín"};
    private static final String[] GROUPS={"","nghìn","triệu","tỷ","nghìn tỷ","triệu tỷ"};
    static String vnd(BigDecimal amount) {
        long value=amount.longValueExact();
        if(value<0 || value>=1_000_000_000_000_000_000L) throw MeInvoicePayload.fail("Số tiền vượt phạm vi hóa đơn VND.");
        if(value==0) return "Không đồng chẵn.";
        List<Integer> blocks=new ArrayList<>();
        while(value>0){blocks.add((int)(value%1000));value/=1000;}
        List<String> words=new ArrayList<>();
        for(int i=blocks.size()-1;i>=0;i--) if(blocks.get(i)>0) {
            words.add(block(blocks.get(i),!words.isEmpty()));
            if(!GROUPS[i].isEmpty()) words.add(GROUPS[i]);
        }
        String result=String.join(" ",words)+" đồng chẵn.";
        return Character.toUpperCase(result.charAt(0))+result.substring(1);
    }
    private static String block(int value,boolean pad) {
        var words=new ArrayList<String>();int hundred=value/100,tens=value%100/10,one=value%10;
        if(hundred>0 || pad){words.add(DIGITS[hundred]);words.add("trăm");}
        if(tens>1){words.add(DIGITS[tens]);words.add("mươi");}
        else if(tens==1) words.add("mười");
        else if(one>0 && (hundred>0||pad)) words.add("lẻ");
        if(one>0) words.add(one==5&&tens>0?"lăm":one==1&&tens>1?"mốt":DIGITS[one]);
        return String.join(" ",words);
    }
}
