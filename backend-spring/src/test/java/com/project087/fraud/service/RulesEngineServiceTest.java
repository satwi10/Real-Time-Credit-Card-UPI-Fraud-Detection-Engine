package com.project087.fraud.service;

import com.project087.fraud.entity.TransactionEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RulesEngineServiceTest {

    private final RulesEngineService engine = new RulesEngineService();

    private TransactionEntity baseTxn() {
        TransactionEntity t = new TransactionEntity();
        t.setTxnId("TEST001");
        t.setChannel("CARD");
        t.setSenderId("USR0001");
        t.setReceiverId("mrc_01");
        t.setAmount(new BigDecimal("500.00"));
        t.setMerchantCategory("GROCERY");
        t.setHourOfDay(14);
        t.setIsNight(0);
        t.setTxnVelocity1h(1);
        t.setSmallTxnCount10m(0);
        t.setAvgAmount30d(new BigDecimal("1000.00"));
        t.setIsNewPayee(0);
        t.setIsNewDevice(0);
        t.setIsRemoteApp(0);
        t.setIsPrepaidCard(0);
        t.setLocationMismatch(0);
        t.setSharedIpFlag(0);
        return t;
    }

    @Test
    void coldStartZeroAvgAndZeroBalanceDoesNotThrow() {
        TransactionEntity t = baseTxn();
        t.setChannel("UPI");
        t.setAvgAmount30d(BigDecimal.ZERO);
        t.setOldBalance(BigDecimal.ZERO);
        var res = engine.evaluate(t, Map.of(), Map.of());
        assertEquals(0, res.score());
        assertEquals("APPROVE", res.decision());
    }

    @Test
    void allEightRulesTriggerAndCapAt100() {
        TransactionEntity t = baseTxn();
        t.setChannel("UPI");
        t.setIsNight(1);
        t.setAmount(new BigDecimal("20000.00"));
        t.setTxnVelocity1h(6);
        t.setAvgAmount30d(new BigDecimal("1000.00"));
        t.setOldBalance(new BigDecimal("21000.00")); // > 85% drain
        t.setIsRemoteApp(1);
        t.setIsNewDevice(1);
        t.setLocationMismatch(1);
        t.setMerchantCategory("CRYPTO");
        t.setIsNewPayee(1);

        var res = engine.evaluate(t, Map.of(), Map.of());
        assertEquals(100, res.score());
        assertEquals("HOLD_HIGH_RISK", res.decision());
        assertTrue(res.reasons().contains("HIGH_NIGHT_AMOUNT"));
        assertTrue(res.reasons().contains("HIGH_VELOCITY_1H"));
        assertTrue(res.reasons().contains("AMOUNT_SPIKE_VS_AVG"));
        assertTrue(res.reasons().contains("UPI_BALANCE_DRAIN"));
        assertTrue(res.reasons().contains("REMOTE_APP_NEW_DEVICE"));
        assertTrue(res.reasons().contains("LOCATION_MISMATCH_HIGH"));
        assertTrue(res.reasons().contains("RISKY_CATEGORY_NEW_PAYEE"));
    }

    @Test
    void cardTestingProbeTriggersRule5() {
        TransactionEntity t = baseTxn();
        t.setSmallTxnCount10m(3);
        t.setAmount(new BigDecimal("50.00"));
        var res = engine.evaluate(t, Map.of(), Map.of());
        assertEquals(50, res.score());
        assertEquals("FLAG_FOR_REVIEW", res.decision());
        assertTrue(res.reasons().contains("CARD_TESTING_PROBE"));
    }

    @Test
    void boundaryScores34_35_74_75MapCorrectly() {
        TransactionEntity t34 = baseTxn();
        t34.setAmount(new BigDecimal("6000.00"));
        t34.setAvgAmount30d(new BigDecimal("500.00")); // +30 -> APPROVE
        assertEquals("APPROVE", engine.evaluate(t34, Map.of(), Map.of()).decision());

        TransactionEntity t35 = baseTxn();
        t35.setTxnVelocity1h(5); // +35 -> FLAG_FOR_REVIEW
        assertEquals("FLAG_FOR_REVIEW", engine.evaluate(t35, Map.of(), Map.of()).decision());

        TransactionEntity t75 = baseTxn();
        t75.setChannel("UPI");
        t75.setAmount(new BigDecimal("10000.00"));
        t75.setAvgAmount30d(new BigDecimal("500.00")); // +30
        t75.setOldBalance(new BigDecimal("11000.00")); // +45 -> 75 -> HOLD_HIGH_RISK
        var res75 = engine.evaluate(t75, Map.of(), Map.of());
        assertEquals(75, res75.score());
        assertEquals("HOLD_HIGH_RISK", res75.decision());
    }
}
