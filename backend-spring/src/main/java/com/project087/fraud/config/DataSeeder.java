package com.project087.fraud.config;

import com.project087.fraud.entity.FraudPredictionEntity;
import com.project087.fraud.entity.ProcessingJobEntity;
import com.project087.fraud.entity.TransactionEntity;
import com.project087.fraud.entity.UserEntity;
import com.project087.fraud.repository.FraudPredictionRepository;
import com.project087.fraud.repository.ProcessingJobRepository;
import com.project087.fraud.repository.TransactionRepository;
import com.project087.fraud.repository.UserRepository;
import com.project087.fraud.service.AuditService;
import com.project087.fraud.service.RulesEngineService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
@Profile("dev")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final ProcessingJobRepository jobRepository;
    private final FraudPredictionRepository predictionRepository;
    private final RulesEngineService rulesEngineService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      TransactionRepository transactionRepository,
                      ProcessingJobRepository jobRepository,
                      FraudPredictionRepository predictionRepository,
                      RulesEngineService rulesEngineService,
                      AuditService auditService,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.transactionRepository = transactionRepository;
        this.jobRepository = jobRepository;
        this.predictionRepository = predictionRepository;
        this.rulesEngineService = rulesEngineService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) throws Exception {
        if (userRepository.count() > 0) {
            log.info("DataSeeder: users already exist, skipping demo seed.");
            return;
        }

        String userPass = System.getenv("DEMO_USER_PASSWORD");
        String reviewerPass = System.getenv("DEMO_REVIEWER_PASSWORD");
        String adminPass = System.getenv("DEMO_ADMIN_PASSWORD");
        if (isBlank(userPass) || isBlank(reviewerPass) || isBlank(adminPass)) {
            log.warn("DataSeeder: DEMO_*_PASSWORD env vars not set; skipping dev seed to avoid hardcoded passwords.");
            return;
        }

        UserEntity demoUser = createUser("user@project087.local", userPass, "USER");
        createUser("reviewer@project087.local", reviewerPass, "REVIEWER");
        createUser("admin@project087.local", adminPass, "ADMIN");

        Path csvPath = Path.of("data", "raw", "sample_test_cases.csv");
        if (!Files.exists(csvPath)) {
            csvPath = Path.of("..", "data", "raw", "sample_test_cases.csv");
        }
        if (!Files.exists(csvPath)) {
            csvPath = Path.of("/app/data/raw/sample_test_cases.csv");
        }
        if (!Files.exists(csvPath)) {
            log.warn("DataSeeder: sample_test_cases.csv not found; skipping sample transaction seed.");
            return;
        }

        List<String> lines = Files.readAllLines(csvPath);
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty()) continue;
            String[] p = line.split(",", -1);
            String txnId = p[0];
            if (transactionRepository.existsByTxnId(txnId)) continue;

            TransactionEntity t = new TransactionEntity();
            t.setTxnId(txnId);
            t.setSubmittedByUserId(demoUser.getId());
            t.setChannel(p[2]);
            t.setSenderId(p[3]);
            t.setReceiverId(p[4]);
            t.setAmount(new BigDecimal(p[5]));
            t.setMerchantCategory(p[6]);
            t.setHourOfDay(Integer.parseInt(p[7]));
            t.setIsNight(Integer.parseInt(p[8]));
            t.setTxnVelocity1h(Integer.parseInt(p[9]));
            t.setSmallTxnCount10m(Integer.parseInt(p[10]));
            t.setAvgAmount30d(p[11].isBlank() ? BigDecimal.ZERO : new BigDecimal(p[11]));
            t.setIsNewPayee(Integer.parseInt(p[12]));
            t.setIsNewDevice(Integer.parseInt(p[13]));
            t.setIsRemoteApp(Integer.parseInt(p[14]));
            t.setIsPrepaidCard(Integer.parseInt(p[15]));
            t.setLocationMismatch(Integer.parseInt(p[16]));
            t.setSharedIpFlag(Integer.parseInt(p[17]));
            t.setOldBalance(p[18].isBlank() ? null : new BigDecimal(p[18]));
            t.setNewBalance(p[19].isBlank() ? null : new BigDecimal(p[19]));
            t.setRecentInboundCredit(Integer.parseInt(p[20]));
            transactionRepository.save(t);

            RulesEngineService.RulesResult res = rulesEngineService.evaluate(t, Map.of(), Map.of());
            String reqId = "seed-" + txnId.toLowerCase();

            ProcessingJobEntity job = new ProcessingJobEntity();
            job.setTxnId(txnId);
            job.setRequestId(reqId);
            job.setStatus("COMPLETED");
            job.setFinishedAt(Instant.now());
            jobRepository.save(job);

            String auditId = auditService.record(reqId, "system-seeder", "SEED_SCORED", "FRAUD_PREDICTION", txnId,
                    Map.of("decision", res.decision(), "ruleScore", res.score()));

            FraudPredictionEntity pred = new FraudPredictionEntity();
            pred.setTxnId(txnId);
            pred.setRequestId(reqId);
            pred.setAuditId(auditId);
            pred.setScoringMode("RULES_ONLY_BASELINE");
            pred.setRulesVersion(RulesEngineService.RULES_VERSION);
            pred.setRuleScore(res.score());
            pred.setFinalRiskScore(res.score());
            pred.setDecision(res.decision());
            pred.setSeverity("HOLD_HIGH_RISK".equals(res.decision()) ? "HIGH" : ("FLAG_FOR_REVIEW".equals(res.decision()) ? "MEDIUM" : "LOW"));
            pred.setConfidence(0.75);
            pred.setPolicy("HOLD_HIGH_RISK".equals(res.decision()) ? "HOLD_AND_ESCALATE" : ("FLAG_FOR_REVIEW".equals(res.decision()) ? "MANUAL_REVIEW_REQUIRED" : "AUTO_APPROVE_V1"));
            pred.setEvidenceJson(res.reasons());
            pred.setRequiresHumanReview(!"APPROVE".equals(res.decision()));
            pred.setLatencyMs(1L);
            predictionRepository.save(pred);
        }
        log.info("DataSeeder: seeded 3 demo users and sample transactions.");
    }

    private UserEntity createUser(String email, String rawPassword, String role) {
        UserEntity u = new UserEntity();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        return userRepository.save(u);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
