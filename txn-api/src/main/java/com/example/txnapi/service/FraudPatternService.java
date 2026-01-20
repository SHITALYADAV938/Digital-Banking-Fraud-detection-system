package com.example.txnapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

@Service
public class FraudPatternService {
    private static final Logger logger = LoggerFactory.getLogger(FraudPatternService.class);
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    public List<FraudPattern> detectFraudPatterns() {
        List<FraudPattern> patterns = new ArrayList<>();
        
        // Pattern 1: Rapid-fire transactions
        patterns.add(detectRapidFirePattern());
        
        // Pattern 2: Round number amounts
        patterns.add(detectRoundNumberPattern());
        
        // Pattern 3: Same receiver multiple times
        patterns.add(detectSameReceiverPattern());
        
        // Pattern 4: Increasing amounts
        patterns.add(detectIncreasingAmountPattern());
        
        // Pattern 5: Geographic anomalies (if we had location data)
        // patterns.add(detectGeographicAnomaly());
        
        return patterns;
    }
    
    private FraudPattern detectRapidFirePattern() {
        try {
            String sql = "SELECT sender_account, COUNT(*) as cnt " +
                    "FROM transactions " +
                    "WHERE ts >= NOW() - INTERVAL 1 HOUR " +
                    "GROUP BY sender_account " +
                    "HAVING cnt >= 5 " +
                    "ORDER BY cnt DESC " +
                    "LIMIT 10";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql);
            List<String> accounts = new ArrayList<>();
            
            for (Map<String, Object> row : results) {
                accounts.add((String) row.get("sender_account") + 
                        " (" + row.get("cnt") + " transactions)");
            }
            
            return new FraudPattern(
                    "Rapid-Fire Transactions",
                    "Multiple transactions from same account in short time",
                    accounts.size(),
                    accounts
            );
        } catch (Exception e) {
            logger.error("Error detecting rapid-fire pattern: {}", e.getMessage());
            return new FraudPattern("Rapid-Fire Transactions", "Error", 0, new ArrayList<>());
        }
    }
    
    private FraudPattern detectRoundNumberPattern() {
        try {
            String sql = "SELECT transaction_id, amount, sender_account " +
                    "FROM transactions " +
                    "WHERE status = 'FAILED' " +
                    "AND ts >= NOW() - INTERVAL 24 HOUR " +
                    "AND (amount % 10000 = 0 OR amount % 5000 = 0) " +
                    "ORDER BY amount DESC " +
                    "LIMIT 10";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql);
            List<String> transactions = new ArrayList<>();
            
            for (Map<String, Object> row : results) {
                transactions.add(row.get("transaction_id") + 
                        " - " + row.get("sender_account") + 
                        " - ₹" + row.get("amount"));
            }
            
            return new FraudPattern(
                    "Round Number Amounts",
                    "Suspicious round number transaction amounts",
                    transactions.size(),
                    transactions
            );
        } catch (Exception e) {
            logger.error("Error detecting round number pattern: {}", e.getMessage());
            return new FraudPattern("Round Number Amounts", "Error", 0, new ArrayList<>());
        }
    }
    
    private FraudPattern detectSameReceiverPattern() {
        try {
            String sql = "SELECT receiver_account, COUNT(*) as cnt, SUM(amount) as total " +
                    "FROM transactions " +
                    "WHERE status = 'FAILED' " +
                    "AND ts >= NOW() - INTERVAL 7 DAY " +
                    "GROUP BY receiver_account " +
                    "HAVING cnt >= 3 " +
                    "ORDER BY cnt DESC " +
                    "LIMIT 10";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql);
            List<String> receivers = new ArrayList<>();
            
            for (Map<String, Object> row : results) {
                receivers.add(row.get("receiver_account") + 
                        " - " + row.get("cnt") + " fraud attempts, " +
                        "Total: ₹" + row.get("total"));
            }
            
            return new FraudPattern(
                    "Suspicious Receivers",
                    "Receivers with multiple fraud attempts",
                    receivers.size(),
                    receivers
            );
        } catch (Exception e) {
            logger.error("Error detecting same receiver pattern: {}", e.getMessage());
            return new FraudPattern("Suspicious Receivers", "Error", 0, new ArrayList<>());
        }
    }
    
    private FraudPattern detectIncreasingAmountPattern() {
        try {
            String sql = "SELECT t1.sender_account, COUNT(*) as cnt " +
                    "FROM transactions t1 " +
                    "JOIN transactions t2 ON t1.sender_account = t2.sender_account " +
                    "WHERE t1.ts >= NOW() - INTERVAL 1 HOUR " +
                    "AND t2.ts >= NOW() - INTERVAL 1 HOUR " +
                    "AND t1.ts > t2.ts " +
                    "AND t1.amount > t2.amount " +
                    "AND t1.status = 'FAILED' " +
                    "GROUP BY t1.sender_account " +
                    "HAVING cnt >= 3 " +
                    "LIMIT 10";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql);
            List<String> accounts = new ArrayList<>();
            
            for (Map<String, Object> row : results) {
                accounts.add((String) row.get("sender_account") + 
                        " - " + row.get("cnt") + " increasing amounts");
            }
            
            return new FraudPattern(
                    "Increasing Amount Pattern",
                    "Accounts with progressively increasing transaction amounts",
                    accounts.size(),
                    accounts
            );
        } catch (Exception e) {
            logger.error("Error detecting increasing amount pattern: {}", e.getMessage());
            return new FraudPattern("Increasing Amount Pattern", "Error", 0, new ArrayList<>());
        }
    }
    
    public static class FraudPattern {
        private final String patternName;
        private final String description;
        private final int count;
        private final List<String> details;
        
        public FraudPattern(String patternName, String description, int count, List<String> details) {
            this.patternName = patternName;
            this.description = description;
            this.count = count;
            this.details = details;
        }
        
        public String getPatternName() { return patternName; }
        public String getDescription() { return description; }
        public int getCount() { return count; }
        public List<String> getDetails() { return details; }
    }
}


