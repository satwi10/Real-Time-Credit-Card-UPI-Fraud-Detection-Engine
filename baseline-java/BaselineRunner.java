import java.io.File;
import java.io.FileNotFoundException;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

public class BaselineRunner {

    static double parseDoubleOrZero(String s) {
        if (s == null || s.trim().isEmpty()) {
            return 0.0;
        }
        return Double.parseDouble(s.trim());
    }

    static TransactionRecord parseLine(String line) {
        // -1 keeps empty columns (like blank balances for CARD rows)
        String[] p = line.split(",", -1);
        TransactionRecord t = new TransactionRecord();
        t.txnId = p[0];
        t.channel = p[2];
        t.amount = parseDoubleOrZero(p[5]);
        t.merchantCategory = p[6];
        t.hourOfDay = Integer.parseInt(p[7]);
        t.isNight = Integer.parseInt(p[8]);
        t.txnVelocity1h = Integer.parseInt(p[9]);
        t.smallTxnCount10m = Integer.parseInt(p[10]);
        t.avgAmount30d = parseDoubleOrZero(p[11]);
        t.isNewPayee = Integer.parseInt(p[12]);
        t.isNewDevice = Integer.parseInt(p[13]);
        t.isRemoteApp = Integer.parseInt(p[14]);
        t.isPrepaidCard = Integer.parseInt(p[15]);
        t.locationMismatch = Integer.parseInt(p[16]);
        t.sharedIpFlag = Integer.parseInt(p[17]);
        t.oldBalance = parseDoubleOrZero(p[18]);
        t.recentInboundCredit = Integer.parseInt(p[20]);
        t.isFraud = Integer.parseInt(p[21]);
        t.scenarioTag = p[22];
        return t;
    }

    public static void main(String[] args) throws FileNotFoundException {
        RulesEngineService engine = new RulesEngineService();

        // 1. Test on the 17 sample scenarios
        System.out.println("=== SAMPLE TEST CASES ===");
        try (Scanner sc = new Scanner(new File("data/raw/sample_test_cases.csv"))) {
            if (sc.hasNextLine()) sc.nextLine(); // skip header
            while (sc.hasNextLine()) {
                String line = sc.nextLine().trim();
                if (line.isEmpty()) continue;
                TransactionRecord t = parseLine(line);
                RulesEngineService.RulesResult r = engine.evaluate(t);
                System.out.printf("%s | %-24s | Actual:%d | Score:%3d | %-15s | %s%n",
                        t.txnId, t.scenarioTag, t.isFraud, r.score, r.decision, r.reasons);
            }
        }

        // 2. Measure baseline performance on all 5,000 transactions
        int tp = 0, fp = 0, tn = 0, fn = 0;
        Map<String, Integer> missedByTag = new HashMap<>();
        Map<String, Integer> falseAlarmByTag = new HashMap<>();

        long startNs = System.nanoTime();
        int totalRows = 0;

        try (Scanner sc = new Scanner(new File("data/raw/transactions_synthetic.csv"))) {
            if (sc.hasNextLine()) sc.nextLine(); // skip header
            while (sc.hasNextLine()) {
                String line = sc.nextLine().trim();
                if (line.isEmpty()) continue;
                TransactionRecord t = parseLine(line);
                RulesEngineService.RulesResult r = engine.evaluate(t);
                boolean predictedFraud = !"APPROVE".equals(r.decision);
                totalRows++;

                if (t.isFraud == 1 && predictedFraud) {
                    tp++;
                } else if (t.isFraud == 1 && !predictedFraud) {
                    fn++;
                    missedByTag.put(t.scenarioTag, missedByTag.getOrDefault(t.scenarioTag, 0) + 1);
                } else if (t.isFraud == 0 && predictedFraud) {
                    fp++;
                    falseAlarmByTag.put(t.scenarioTag, falseAlarmByTag.getOrDefault(t.scenarioTag, 0) + 1);
                } else {
                    tn++;
                }
            }
        }

        double totalMs = (System.nanoTime() - startNs) / 1_000_000.0;
        double precision = (tp + fp) == 0 ? 0.0 : (double) tp / (tp + fp);
        double recall = (tp + fn) == 0 ? 0.0 : (double) tp / (tp + fn);

        System.out.println("\n=== BASELINE METRICS (5,000 ROWS) ===");
        System.out.printf("Total rows scored : %d in %.2f ms%n", totalRows, totalMs);
        System.out.printf("Caught Fraud (TP) : %d%n", tp);
        System.out.printf("Missed Fraud (FN) : %d%n", fn);
        System.out.printf("False Alarms (FP) : %d%n", fp);
        System.out.printf("Normal OK    (TN) : %d%n", tn);
        System.out.printf("Precision         : %.2f%% (of flagged payments, how many were really fraud)%n", precision * 100);
        System.out.printf("Recall            : %.2f%% (of all real frauds, how many were caught)%n", recall * 100);
        System.out.println("\nMissed frauds by scenario : " + missedByTag);
        System.out.println("False alarms by scenario  : " + falseAlarmByTag);
    }
}