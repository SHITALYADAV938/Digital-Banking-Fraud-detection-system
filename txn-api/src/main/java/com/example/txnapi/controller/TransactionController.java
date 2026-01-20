package com.example.txnapi.controller;

import com.example.txnapi.model.Transaction;
import com.example.txnapi.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("/api/txn")
public class TransactionController {
    private static final Logger logger =
            LoggerFactory.getLogger(TransactionController.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    @Autowired
    private FraudDetectionService fraudDetectionService;
    
    @Autowired
    private RiskScoringService riskScoringService;
    
    @Autowired
    private BehavioralAnalysisService behavioralAnalysisService;
    
    @Autowired
    private ModelPerformanceService modelPerformanceService;
    
    @Autowired
    private FraudPatternService fraudPatternService;
    
    @Autowired
    private EmailService emailService;

    @Autowired
    private ModelRetrainingService modelRetrainingService;

    @Value("${app.fraud.alert-email}")
    private String alertEmail;
    private Transaction txn;

    @PostMapping("/add")
    public String addTransaction(@RequestBody Transaction txn) {
        this.txn = txn;

        // 1️⃣ Log transaction arrival
        logger.info("Transaction received: {}", txn.getTransactionId());

        // 2️⃣ Check fraud rules
        checkTransaction(txn);

        // 3️⃣ If fraud → ALERT
        if ("FAILED".equals(txn.getStatus())) {

            // LOG ALERT
            logger.warn("🚨 FRAUD ALERT | TxnId={} | Reason={}",
                    txn.getTransactionId(),
                    txn.getFraudReason());

            // DB ALERT
            String alertSql =
                    "INSERT INTO fraud_alerts (transaction_id, alert_message) VALUES (?, ?)";

            jdbcTemplate.update(alertSql,
                    txn.getTransactionId(),
                    txn.getFraudReason());
            
            // RESOLVE RECIPIENT EMAIL (Dynamic based on sender account)
            String recipientEmail = alertEmail; // Default fallback
            try {
                String findUserSql = "SELECT email FROM users WHERE username = ?";
                List<String> emails = jdbcTemplate.queryForList(findUserSql, String.class, txn.getSenderAccount());
                if (!emails.isEmpty() && emails.get(0) != null && !emails.get(0).isEmpty()) {
                    recipientEmail = emails.get(0);
                    logger.info("🎯 Found registered email for account {}: {}", txn.getSenderAccount(), recipientEmail);
                } else {
                    logger.info("ℹ️ No registered email found for account {}. Using default alert email: {}", 
                            txn.getSenderAccount(), alertEmail);
                }
            } catch (Exception e) {
                logger.error("❌ Error looking up user email: {}. Falling back to default.", e.getMessage());
            }

            // SEND EMAIL NOTIFICATION
            logger.info("📢 Attempting to send fraud alert to: {}", recipientEmail);
            emailService.sendFraudAlert(recipientEmail, txn.getTransactionId(), txn.getFraudReason());
        }

        // 4️⃣ Save transaction
        String sql = "INSERT INTO transactions " +
                "(transaction_id, amount, currency, sender_account, receiver_account, " +
                "status, is_safe, fraud_reason, fraud_score, ts) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())";


        jdbcTemplate.update(sql,
                txn.getTransactionId(),
                txn.getAmount(),
                txn.getCurrency(),
                txn.getSenderAccount(),
                txn.getReceiverAccount(),
                txn.getStatus(),
                txn.getIsSafe(),
                txn.getFraudReason(),
                txn.getFraudScore()
        );


        // 5️⃣ API Response
        if ("FAILED".equals(txn.getStatus())) {
            return String.format("❌ FRAUD ALERT: %s (Fraud Score: %d)", 
                    txn.getFraudReason(), txn.getFraudScore());
        }
        
        if ("PENDING_REVIEW".equals(txn.getStatus()) || "SUSPICIOUS".equals(txn.getStatus())) {
            return String.format("⚠️ SUSPICIOUS: %s (Risk Score: %d)", 
                    txn.getFraudReason(), txn.getFraudScore());
        }

        return String.format("✅ Transaction added successfully (Fraud Score: %d)", 
                txn.getFraudScore());
    }


    private void checkTransaction(Transaction txn) {

        // BLOCKING LOGIC: Check excessive fraud attempts in the last 24 hours
        String fraudCountSql = "SELECT COUNT(*) FROM transactions WHERE sender_account = ? AND status = 'FAILED' AND ts >= NOW() - INTERVAL 24 HOUR";
        Integer fraudCount = jdbcTemplate.queryForObject(fraudCountSql, Integer.class, txn.getSenderAccount());

        if (fraudCount != null && fraudCount >= 5) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("ACCOUNT TEMPORARILY BLOCKED: Excessive fraud attempts in the last 24 hours");
            txn.setFraudScore(100);
            return;
        }

        // Default values
        txn.setStatus("ADDED");
        txn.setIsSafe("YES");
        txn.setFraudReason(null);
        int ruleBasedScore = 0;
        int mlScore = 0;

        // ========== RULE-BASED CHECKS ==========
        
        // RULE 1: Same sender & receiver
        if (txn.getSenderAccount().equals(txn.getReceiverAccount())) {
            ruleBasedScore += 50;
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Sender and receiver account are same");
            txn.setFraudScore(ruleBasedScore);
            return;
        }

        // RULE 2: Invalid amount
        if (txn.getAmount() <= 0) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Invalid transaction amount");
            txn.setFraudScore(100);
            return;
        }

        // RULE 3: High amount rule
        if (txn.getAmount() > 50000) {
            ruleBasedScore += 80;
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("High transaction amount (Exceeds limit)");
            txn.setFraudScore(ruleBasedScore);
            return;
        }

        // RULE 4: Invalid currency
        List<String> validCurrencies = List.of("INR", "USD", "EUR");
        if (!validCurrencies.contains(txn.getCurrency())) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Invalid currency type");
            txn.setFraudScore(100);
            return;
        }

        // RULE 5: Multiple transactions in short time
        String sql =
                "SELECT COUNT(*) FROM transactions " +
                        "WHERE sender_account = ? " +
                        "AND ts >= NOW() - INTERVAL 1 MINUTE";

        Integer count = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                txn.getSenderAccount()
        );

        if (count != null && count >= 3) {
            ruleBasedScore += 30;
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Multiple transactions from same account in short time");
            txn.setFraudScore(ruleBasedScore);
            return;
        }

        // RULE 6: Night-time high amount transaction
        int hour = LocalDateTime.now().getHour();
        if (hour >= 0 && hour <= 5 && txn.getAmount() > 20000) {
            ruleBasedScore += 25;
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("High amount transaction during night hours");
            txn.setFraudScore(ruleBasedScore);
            return;
        }

        // ========== ML-BASED FRAUD DETECTION ==========
        try {
            FraudDetectionService.FraudPrediction mlPrediction = 
                    fraudDetectionService.predictFraud(txn);
            
            mlScore = mlPrediction.getFraudScore();
            
            logger.info("ML Prediction - Fraud Score: {}, Probability: {}%", 
                    mlScore, String.format("%.2f", mlPrediction.getFraudProbability() * 100));
            
            // Behavioral Analysis
            boolean isAnomalous = behavioralAnalysisService.isBehaviorAnomalous(
                    txn.getSenderAccount(), txn.getAmount(), txn.getReceiverAccount());
            
            if (isAnomalous) {
                mlScore += 10; // Boost score for behavioral anomalies
                logger.warn("⚠️ BEHAVIORAL ANOMALY detected for account: {}", txn.getSenderAccount());
            }
            
            // Calculate comprehensive risk score
            RiskScoringService.RiskScore riskScore = riskScoringService.calculateRiskScore(txn, mlScore);
            int finalRiskScore = riskScore.getTotalScore();
            
            // Combine rule-based and ML scores (weighted average)
            int combinedScore = (int)(ruleBasedScore * 0.2 + finalRiskScore * 0.8);
            txn.setFraudScore(combinedScore);
            
            // Comprehensive fraud detection logic based on new thresholds
            if (combinedScore > 75) {
                txn.setStatus("FAILED");
                txn.setIsSafe("NO");
                txn.setFraudReason(String.format("High Risk Fraud detected (Score: %d%%, Risk Level: %s)", 
                        combinedScore, riskScore.getRiskLevel().getDescription()));
                logger.warn("🚨 FRAUD DETECTED | TxnId={} | Score={} | Risk Level={}",
                        txn.getTransactionId(), combinedScore, riskScore.getRiskLevel());
                return;
            }
            
            // 50-75: Suspicious transaction
            if (combinedScore >= 50 && combinedScore <= 75) {
                txn.setStatus("SUSPICIOUS");
                txn.setIsSafe("MAYBE");
                txn.setFraudReason(String.format("Suspicious transaction (Score: %d%%, Risk Level: %s)", 
                        combinedScore, riskScore.getRiskLevel().getDescription()));
                logger.info("⚠️ SUSPICIOUS | TxnId={} | Score={} | Risk Level={}", 
                        txn.getTransactionId(), combinedScore, riskScore.getRiskLevel());
                return;
            }
            
            // Low risk: Safe transaction
            txn.setStatus("ADDED");
            txn.setIsSafe("YES");
            txn.setFraudReason(null);
            txn.setFraudScore(combinedScore);
            
        } catch (Exception e) {
            logger.error("Error in ML fraud detection: {}", e.getMessage(), e);
            // Fallback to rule-based only
            txn.setFraudScore(ruleBasedScore);
        }
    }
    @GetMapping("/fraud")
    public List<Map<String, Object>> getFraudTransactions() {

        String sql = "SELECT * FROM transactions WHERE status = 'FAILED'";

        return jdbcTemplate.queryForList(sql);
    }
    @GetMapping("/safe")
    public List<Map<String, Object>> getSafeTransactions() {

        String sql = "SELECT * FROM transactions WHERE status = 'ADDED' AND is_safe = 'YES'";

        return jdbcTemplate.queryForList(sql);
    }
    @GetMapping("/all")
    public List<Map<String, Object>> getAllTransactions() {
        String sql = "SELECT * FROM transactions ORDER BY ts DESC";
        return jdbcTemplate.queryForList(sql);
    }
    @GetMapping("/high-risk")
    public List<Transaction> highRiskTxns() {
        return jdbcTemplate.query(
                "SELECT * FROM transactions WHERE fraud_score > 75",
                (rs, rowNum) -> mapRow(rs)
        );
    }

    private Transaction mapRow(ResultSet rs) throws SQLException {

        Transaction txn = new Transaction();

        txn.setTransactionId(rs.getString("transaction_id"));
        txn.setAmount(rs.getDouble("amount"));
        txn.setCurrency(rs.getString("currency"));
        txn.setSenderAccount(rs.getString("sender_account"));
        txn.setReceiverAccount(rs.getString("receiver_account"));

        txn.setStatus(rs.getString("status"));
        txn.setIsSafe(rs.getString("is_safe"));
        txn.setFraudReason(rs.getString("fraud_reason"));
        txn.setFraudScore(rs.getInt("fraud_score"));

        return txn;
    }


    @GetMapping("/medium-risk")
    public List<Transaction> mediumRiskTxns() {
        return jdbcTemplate.query(
                "SELECT * FROM transactions WHERE fraud_score BETWEEN 50 AND 75",
                (rs, rowNum) -> mapRow(rs)
        );
    }
    @GetMapping("/summary")
    public Map<String, Integer> getSummary() {

        Map<String, Integer> map = new HashMap<>();

        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions", Integer.class);

        Integer fraud = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE status='FAILED'", Integer.class);

        Integer safe = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE status='ADDED'", Integer.class);

        map.put("total", total);
        map.put("fraud", fraud);
        map.put("safe", safe);

        return map;
    }
    @GetMapping("/pending")
    public List<Map<String,Object>> pendingTxns() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM transactions WHERE status='PENDING_REVIEW' OR status='SUSPICIOUS'");
    }
    
    // ========== NEW ENHANCED ENDPOINTS ==========
    
    @GetMapping("/risk-score/{accountNumber}")
    public Map<String, Object> getAccountRiskScore(@PathVariable String accountNumber) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            // Get latest transaction for this account
            String sql = "SELECT * FROM transactions " +
                    "WHERE sender_account = ? " +
                    "ORDER BY ts DESC LIMIT 1";
            
            List<Map<String, Object>> txns = jdbcTemplate.queryForList(sql, accountNumber);
            
            if (!txns.isEmpty()) {
                Map<String, Object> latestTxn = txns.get(0);
                Transaction txn = new Transaction();
                txn.setAmount(((Number) latestTxn.get("amount")).doubleValue());
                txn.setSenderAccount((String) latestTxn.get("sender_account"));
                txn.setReceiverAccount((String) latestTxn.get("receiver_account"));
                
                int mlScore = latestTxn.get("fraud_score") != null ? 
                        ((Number) latestTxn.get("fraud_score")).intValue() : 0;
                
                RiskScoringService.RiskScore riskScore = 
                        riskScoringService.calculateRiskScore(txn, mlScore);
                
                response.put("accountNumber", accountNumber);
                response.put("riskScore", riskScore.getTotalScore());
                response.put("riskLevel", riskScore.getRiskLevel().getDescription());
                response.put("riskFactors", riskScore.getRiskFactors());
            } else {
                response.put("accountNumber", accountNumber);
                response.put("message", "No transactions found for this account");
            }
        } catch (Exception e) {
            logger.error("Error getting risk score: {}", e.getMessage());
            response.put("error", e.getMessage());
        }
        
        return response;
    }
    
    @GetMapping("/behavior/{accountNumber}")
    public BehavioralAnalysisService.BehavioralProfile getAccountBehavior(@PathVariable String accountNumber) {
        return behavioralAnalysisService.analyzeAccountBehavior(accountNumber);
    }
    
    @GetMapping("/model/performance")
    public ModelPerformanceService.ModelMetrics getModelPerformance() {
        return modelPerformanceService.calculateModelPerformance();
    }
    
    @GetMapping("/model/statistics")
    public Map<String, Object> getFraudStatistics() {
        return modelPerformanceService.getFraudStatistics();
    }
    
    @GetMapping("/patterns")
    public List<FraudPatternService.FraudPattern> getFraudPatterns() {
        return fraudPatternService.detectFraudPatterns();
    }
    
    @PostMapping("/batch")
    public Map<String, Object> processBatchTransactions(@RequestBody List<Transaction> transactions) {
        Map<String, Object> result = new HashMap<>();
        int successCount = 0;
        int fraudCount = 0;
        int pendingCount = 0;
        List<String> fraudIds = new ArrayList<>();
        
        for (Transaction txn : transactions) {
            try {
                checkTransaction(txn); // This now uses the new blocking logic
                
                // Save transaction
                String sql = "INSERT INTO transactions " +
                        "(transaction_id, amount, currency, sender_account, receiver_account, " +
                        "status, is_safe, fraud_reason, fraud_score, ts) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())";
                
                jdbcTemplate.update(sql,
                        txn.getTransactionId(),
                        txn.getAmount(),
                        txn.getCurrency(),
                        txn.getSenderAccount(),
                        txn.getReceiverAccount(),
                        txn.getStatus(),
                        txn.getIsSafe(),
                        txn.getFraudReason(),
                        txn.getFraudScore()
                );
                
                if ("FAILED".equals(txn.getStatus())) {
                    fraudCount++;
                    fraudIds.add(txn.getTransactionId());
                    // Email trigger for batch? Maybe too spammy, skipping for batch
                } else if ("PENDING_REVIEW".equals(txn.getStatus())) {
                    pendingCount++;
                } else {
                    successCount++;
                }
            } catch (Exception e) {
                logger.error("Error processing batch transaction {}: {}", 
                        txn.getTransactionId(), e.getMessage());
            }
        }
        
        result.put("total", transactions.size());
        result.put("success", successCount);
        result.put("fraud", fraudCount);
        result.put("pending", pendingCount);
        result.put("fraudTransactionIds", fraudIds);
        
        return result;
    }
    
    @GetMapping("/analytics/dashboard")
    public Map<String, Object> getDashboardAnalytics() {
        Map<String, Object> dashboard = new HashMap<>();
        
        // Overall statistics
        dashboard.put("statistics", modelPerformanceService.getFraudStatistics());
        
        // Model performance
        dashboard.put("modelPerformance", modelPerformanceService.calculateModelPerformance());
        
        // Fraud patterns
        dashboard.put("fraudPatterns", fraudPatternService.detectFraudPatterns());
        
        // Recent fraud transactions
        dashboard.put("recentFraud", jdbcTemplate.queryForList(
                "SELECT * FROM transactions WHERE status = 'FAILED' " +
                        "ORDER BY ts DESC LIMIT 10"));
        
        // High risk accounts
        dashboard.put("highRiskAccounts", jdbcTemplate.queryForList(
                "SELECT sender_account, COUNT(*) as fraud_count, AVG(fraud_score) as avg_score " +
                        "FROM transactions " +
                        "WHERE fraud_score >= 60 " +
                        "GROUP BY sender_account " +
                        "ORDER BY fraud_count DESC " +
                        "LIMIT 10"));
        
        return dashboard;
    }
    
    @GetMapping("/risk-levels")
    public Map<String, Object> getRiskLevelDistribution() {
        Map<String, Object> distribution = new HashMap<>();
        
        distribution.put("critical", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE fraud_score > 85", Integer.class));
        distribution.put("high", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE fraud_score BETWEEN 76 AND 85", Integer.class));
        distribution.put("medium", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE fraud_score BETWEEN 50 AND 75", Integer.class));
        distribution.put("low", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transactions WHERE fraud_score < 50", Integer.class));
        
        return distribution;
    }
    
    @PostMapping("/model/retrain")
    public Map<String, Object> retrainModel() {
        return modelRetrainingService.retrainModel();
    }
    
    @PostMapping("/recheck/{id}")
    public String recheckTransaction(@PathVariable String id) {
        try {
            // 1. Fetch transaction
            String selectSql = "SELECT * FROM transactions WHERE transaction_id = ?";
            List<Transaction> txns = jdbcTemplate.query(selectSql, (rs, rowNum) -> mapRow(rs), id);
            
            if (txns.isEmpty()) {
                return "❌ Transaction not found";
            }
            
            Transaction txn = txns.get(0);
            
            // 2. Re-run analysis
            checkTransaction(txn);
            
            // 3. Update database
            String updateSql = "UPDATE transactions SET status = ?, is_safe = ?, fraud_reason = ?, fraud_score = ?, ts = NOW() WHERE transaction_id = ?";
            jdbcTemplate.update(updateSql,
                    txn.getStatus(),
                    txn.getIsSafe(),
                    txn.getFraudReason(),
                    txn.getFraudScore(),
                    id
            );
            
            // 4. Return result
            if ("FAILED".equals(txn.getStatus())) {
                return String.format("❌ RECHECK RESULT: STILL FRAUD - %s (Score: %d)", 
                        txn.getFraudReason(), txn.getFraudScore());
            }
            
            if ("SUSPICIOUS".equals(txn.getStatus()) || "PENDING_REVIEW".equals(txn.getStatus())) {
                return String.format("⚠️ RECHECK RESULT: SUSPICIOUS - %s (Score: %d)", 
                        txn.getFraudReason(), txn.getFraudScore());
            }

            return String.format("✅ RECHECK RESULT: Transaction is now SAFE (Score: %d)", 
                    txn.getFraudScore());
            
        } catch (Exception e) {
            logger.error("Error rechecking transaction {}: {}", id, e.getMessage());
            return "❌ Error during recheck: " + e.getMessage();
        }
    }






}



