import java.util.ArrayList;
import java.util.List;

public class RulesEngineService {

    public static class RulesResult {
        public int score;             // 0 to 100
        public String decision;       // APPROVE, FLAG_FOR_REVIEW, HOLD_HIGH_RISK
        public List<String> reasons;  // Why it was flagged

        public RulesResult(int score, String decision, List<String> reasons) {
            this.score = score;
            this.decision = decision;
            this.reasons = reasons;
        }
    }

    public RulesResult evaluate(TransactionRecord t) {
        int score = 0;
        List<String> reasons = new ArrayList<>();

        // Rule 1: High amount late at night (12 AM - 5:59 AM)
        if (t.isNight == 1 && t.amount > 15000) {
            score += 40;
            reasons.add("HIGH_NIGHT_AMOUNT");
        }

        // Rule 2: Too many payments in 1 hour (velocity burst)
        if (t.txnVelocity1h >= 5) {
            score += 35;
            reasons.add("HIGH_VELOCITY_1H");
        }

        // Rule 3: Sudden jump compared to user's 30-day average
        // Check > 0 first so brand-new users (cold start) never crash or divide by zero
        if (t.avgAmount30d > 0 && t.amount > t.avgAmount30d * 5.0 && t.amount > 5000) {
            score += 30;
            reasons.add("AMOUNT_SPIKE_VS_AVG");
        }

        // Rule 4: UPI payment draining 85% or more of available balance
        if ("UPI".equals(t.channel) && t.oldBalance > 0 && (t.amount / t.oldBalance) >= 0.85) {
            score += 45;
            reasons.add("UPI_BALANCE_DRAIN");
        }

        // Rule 5: Card-testing probe (many tiny payments in 10 minutes)
        if (t.smallTxnCount10m >= 3 && t.amount <= 100) {
            score += 50;
            reasons.add("CARD_TESTING_PROBE");
        }

        // Rule 6: Remote screen-sharing app + unfamiliar device
        if (t.isRemoteApp == 1 && t.isNewDevice == 1) {
            score += 50;
            reasons.add("REMOTE_APP_NEW_DEVICE");
        }

        // Rule 7: Country mismatch / impossible travel on a larger payment
        if (t.locationMismatch == 1 && t.amount > 3000) {
            score += 35;
            reasons.add("LOCATION_MISMATCH_HIGH");
        }

        // Rule 8: High-value payment to risky/unknown category for a new payee
        boolean riskyCategory = "CRYPTO".equals(t.merchantCategory)
                || "UNKNOWN_QR".equals(t.merchantCategory);
        if (riskyCategory && t.isNewPayee == 1 && t.amount > 5000) {
            score += 35;
            reasons.add("RISKY_CATEGORY_NEW_PAYEE");
        }

        // Cap score at 100
        if (score > 100) {
            score = 100;
        }

        // Turn score into one of the 3 Stage 1 decision tiers
        String decision;
        if (score < 35) {
            decision = "APPROVE";
        } else if (score < 75) {
            decision = "FLAG_FOR_REVIEW";
        } else {
            decision = "HOLD_HIGH_RISK";
        }

        return new RulesResult(score, decision, reasons);
    }
}