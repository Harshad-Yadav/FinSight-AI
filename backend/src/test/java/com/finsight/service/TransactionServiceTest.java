package com.finsight.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionServiceTest {
    @Test
    void fingerprintIsStableAndUserScoped() {
        UUID user=UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UUID account=UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        LocalDate date=LocalDate.of(2026,10,30);
        String first=TransactionService.fingerprint(user,account,date,new BigDecimal("12.50"),"Coffee Shop","ref-1");
        String same=TransactionService.fingerprint(user,account,date,new BigDecimal("12.5000"),"Coffee Shop","ref-1");
        String otherUser=TransactionService.fingerprint(UUID.randomUUID(),account,date,new BigDecimal("12.50"),"Coffee Shop","ref-1");
        assertEquals(first,same);
        assertNotEquals(first,otherUser);
    }
}
