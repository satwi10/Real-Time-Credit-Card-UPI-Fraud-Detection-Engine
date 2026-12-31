package com.project087.fraud.service;

import com.project087.fraud.entity.TransactionEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class RulesEngineService {

    public static final String RULES_VERSION = "rules-v1.0";

    public record RulesResult(int score, String decision, List<String> reasons) {
    }

    public RulesResult evaluate(TransactionEntity t,
                                Map<String, Object> ruleLimits,
                                Map<String, Object> thresholds) {
        double nightAmountMax = ConfigCacheService.asDouble(ruleLimits, "nightAmountMax", 15000.0);
        int velocity1hMax = ConfigCacheService.asInt(ruleLimits, "velocity1hMax", 5);
        double avgMultiplier = ConfigCacheService.asDouble(ruleLimits, "avgMultiplier", 5.0);
        double avgMinAmount = ConfigCacheService.asDouble(ruleLimits, "avgMinAmount", 5000.0);
        double upiDrainRatio = ConfigCacheService.asDouble(ruleLimits, "upiDrainRatio", 0.85);
        int smallTxn10mMax = ConfigCacheService.asInt(ruleLimits, "smallTxn10mMax", 3);
        double smallTxnAmountMax = ConfigCacheService.asDouble(ruleLimits, "smallTxnAmountMax", 100.0);
        double locationMismatchMinAmount = ConfigCacheService.asDouble(ruleLimits, "locationMismatchMinAmount", 3000.0);
        double riskyCategoryMinAmount = ConfigCacheService.asDouble(ruleLimits, "riskyCategoryMinAmount", 5000.0);

        int flagMin = ConfigCacheService.asInt(thresholds, "flagMin", 35);
        int holdMin = ConfigCacheService.asInt(thresholds, "holdMin", 75);

        double amount = t.getAmount() != null ? t.getAmount().doubleValue() : 0.0;
        double avg30d = t.getAvgAmount30d() != null ? t.getAvgAmount30d().doubleValue() : 0.0;
        double oldBalance = t.getOldBalance() != null ? t.getOldBalance().doubleValue() : 0.0;

        int score = 0;
        List<String> reasons = new ArrayList<>();

        // Rule 1: High amount late at night (12 AM - 5:59 AM)
        if (t.getIsNight() == 1 && amount > nightAmountMax) {
            score += 40;
            reasons.add("HIGH_NIGHT_AMOUNT");
        }

        // Rule 2: Too many payments in 1 hour (velocity burst)
        if (t.getTxnVelocity1h() >= velocity1hMax) {
            score += 35;
            reasons.add("HIGH_VELOCITY_1H");
        }

        // Rule 3: Sudden jump compared to user's 30-day average (cold-start safe)
        if (avg30d > 0 && amount > avg30d * avgMultiplier && amount > avgMinAmount) {
            score += 30;
            reasons.add("AMOUNT_SPIKE_VS_AVG");
        }

        // Rule 4: UPI payment draining 85% or more of available balance
        if ("UPI".equalsIgnoreCase(t.getChannel()) && oldBalance > 0 && (amount / oldBalance) >= upiDrainRatio) {
            score += 45;
            reasons.add("UPI_BALANCE_DRAIN");
        }

        // Rule 5: Card-testing probe (many tiny payments in 10 minutes)
        if (t.getSmallTxnCount10m() >= smallTxn10mMax && amount <= smallTxnAmountMax) {
            score += 50;
            reasons.add("CARD_TESTING_PROBE");
        }

        // Rule 6: Remote screen-sharing app + unfamiliar device
        if (t.getIsRemoteApp() == 1 && t.getIsNewDevice() == 1) {
            score += 50;
            reasons.add("REMOTE_APP_NEW_DEVICE");
        }

        // Rule 7: Country mismatch / impossible travel on a larger payment
        if (t.getLocationMismatch() == 1 && amount > locationMismatchMinAmount) {
            score += 35;
            reasons.add("LOCATION_MISMATCH_HIGH");
        }

        // Rule 8: High-value payment to risky/unknown category for a new payee
        boolean riskyCategory = "CRYPTO".equalsIgnoreCase(t.getMerchantCategory())
                || "UNKNOWN_QR".equalsIgnoreCase(t.getMerchantCategory());
        if (riskyCategory && t.getIsNewPayee() == 1 && amount > riskyCategoryMinAmount) {
            score += 35;
            reasons.add("RISKY_CATEGORY_NEW_PAYEE");
        }

        if (score > 100) {
            score = 100;
        }

        String decision;
        if (score < flagMin) {
            decision = "APPROVE";
        } else if (score < holdMin) {
            decision = "FLAG_FOR_REVIEW";
        } else {
            decision = "HOLD_HIGH_RISK";
        }

        return new RulesResult(score, decision, reasons);
    }
}
