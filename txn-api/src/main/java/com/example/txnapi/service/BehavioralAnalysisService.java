package com.example.txnapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class BehavioralAnalysisService {
    private static final Logger logger = LoggerFactory.getLogger(BehavioralAnalysisService.class);
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    public BehavioralProfile analyzeAccountBehavior(String accountNumber) {
        Map<String, Object> patterns = new HashMap<>();
        
        // Pattern 1: Transaction frequency
        patterns.put("avgTransactionsPerDay", getAverageTransactionsPerDay(accountNumber));
        patterns.put("peakHours", getPeakTransactionHours(accountNumber));
        
        // Pattern 2: Amount patterns
        patterns.put("avgAmount", getAverageAmount(accountNumber));
        patterns.put("maxAmount", getMaxAmount(accountNumber));
        patterns.put("minAmount", getMinAmount(accountNumber));
        
        // Pattern 3: Recipient patterns
        patterns.put("uniqueRecipients", getUniqueRecipientsCount(accountNumber));
        patterns.put("mostFrequentRecipient", getMostFrequentRecipient(accountNumber));
        
        // Pattern 4: Time patterns
        patterns.put("nightTransactionCount", getNightTransactionCount(accountNumber));
        patterns.put("weekendTransactionCount", getWeekendTransactionCount(accountNumber));
        
        // Pattern 5: Currency patterns
        patterns.put("currencyDistribution", getCurrencyDistribution(accountNumber));
        
        return new BehavioralProfile(accountNumber, patterns);
    }
    
    public boolean isBehaviorAnomalous(String accountNumber, double amount, String receiverAccount) {
        BehavioralProfile profile = analyzeAccountBehavior(accountNumber);
        
        // Check amount anomaly
        Double avgAmount = (Double) profile.getPatterns().get("avgAmount");
        if (avgAmount != null && avgAmount > 0) {
            double deviation = Math.abs(amount - avgAmount) / avgAmount;
            if (deviation > 3.0) { // 300% deviation
                return true;
            }
        }
        
        // Check time anomaly (night transactions)
        int hour = LocalDateTime.now().getHour();
        Integer nightCount = (Integer) profile.getPatterns().get("nightTransactionCount");
        if (hour >= 0 && hour < 6 && (nightCount == null || nightCount == 0)) {
            return true; // First night transaction
        }
        
        // Check recipient anomaly
        String frequentRecipient = (String) profile.getPatterns().get("mostFrequentRecipient");
        if (frequentRecipient != null && !frequentRecipient.equals(receiverAccount)) {
            // New recipient, check if it's suspicious
            Integer uniqueRecipients = (Integer) profile.getPatterns().get("uniqueRecipients");
            if (uniqueRecipients != null && uniqueRecipients < 3 && amount > 20000) {
                return true; // Large amount to new recipient
            }
        }
        
        return false;
    }
    
    private double getAverageTransactionsPerDay(String accountNumber) {
        try {
            String sql = "SELECT COUNT(*) / GREATEST(DATEDIFF(NOW(), MIN(ts)), 1) " +
                    "FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            Double avg = jdbcTemplate.queryForObject(sql, Double.class, accountNumber);
            return avg != null ? avg : 0.0;
        } catch (Exception e) {
            logger.error("Error calculating avg transactions per day: {}", e.getMessage());
            return 0.0;
        }
    }
    
    private String getPeakTransactionHours(String accountNumber) {
        try {
            String sql = "SELECT HOUR(ts) as hour, COUNT(*) as cnt " +
                    "FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY " +
                    "GROUP BY HOUR(ts) " +
                    "ORDER BY cnt DESC " +
                    "LIMIT 3";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, accountNumber);
            if (results.isEmpty()) return "N/A";
            
            return results.stream()
                    .map(r -> r.get("hour").toString())
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("N/A");
        } catch (Exception e) {
            logger.error("Error getting peak hours: {}", e.getMessage());
            return "N/A";
        }
    }
    
    private Double getAverageAmount(String accountNumber) {
        try {
            String sql = "SELECT AVG(amount) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY " +
                    "AND status = 'ADDED'";
            return jdbcTemplate.queryForObject(sql, Double.class, accountNumber);
        } catch (Exception e) {
            logger.error("Error getting average amount: {}", e.getMessage());
            return 0.0;
        }
    }
    
    private Double getMaxAmount(String accountNumber) {
        try {
            String sql = "SELECT MAX(amount) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            return jdbcTemplate.queryForObject(sql, Double.class, accountNumber);
        } catch (Exception e) {
            return 0.0;
        }
    }
    
    private Double getMinAmount(String accountNumber) {
        try {
            String sql = "SELECT MIN(amount) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            return jdbcTemplate.queryForObject(sql, Double.class, accountNumber);
        } catch (Exception e) {
            return 0.0;
        }
    }
    
    private Integer getUniqueRecipientsCount(String accountNumber) {
        try {
            String sql = "SELECT COUNT(DISTINCT receiver_account) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            return jdbcTemplate.queryForObject(sql, Integer.class, accountNumber);
        } catch (Exception e) {
            return 0;
        }
    }
    
    private String getMostFrequentRecipient(String accountNumber) {
        try {
            String sql = "SELECT receiver_account, COUNT(*) as cnt " +
                    "FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY " +
                    "GROUP BY receiver_account " +
                    "ORDER BY cnt DESC " +
                    "LIMIT 1";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, accountNumber);
            if (results.isEmpty()) return "N/A";
            
            return (String) results.get(0).get("receiver_account");
        } catch (Exception e) {
            return "N/A";
        }
    }
    
    private Integer getNightTransactionCount(String accountNumber) {
        try {
            String sql = "SELECT COUNT(*) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND HOUR(ts) >= 0 AND HOUR(ts) < 6 " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            return jdbcTemplate.queryForObject(sql, Integer.class, accountNumber);
        } catch (Exception e) {
            return 0;
        }
    }
    
    private Integer getWeekendTransactionCount(String accountNumber) {
        try {
            String sql = "SELECT COUNT(*) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND DAYOFWEEK(ts) IN (1, 7) " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            return jdbcTemplate.queryForObject(sql, Integer.class, accountNumber);
        } catch (Exception e) {
            return 0;
        }
    }
    
    private Map<String, Integer> getCurrencyDistribution(String accountNumber) {
        try {
            String sql = "SELECT currency, COUNT(*) as cnt " +
                    "FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY " +
                    "GROUP BY currency";
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, accountNumber);
            Map<String, Integer> distribution = new HashMap<>();
            
            for (Map<String, Object> row : results) {
                distribution.put((String) row.get("currency"), 
                        ((Number) row.get("cnt")).intValue());
            }
            
            return distribution;
        } catch (Exception e) {
            return new HashMap<>();
        }
    }
    
    public static class BehavioralProfile {
        private final String accountNumber;
        private final Map<String, Object> patterns;
        
        public BehavioralProfile(String accountNumber, Map<String, Object> patterns) {
            this.accountNumber = accountNumber;
            this.patterns = patterns;
        }
        
        public String getAccountNumber() {
            return accountNumber;
        }
        
        public Map<String, Object> getPatterns() {
            return patterns;
        }
    }
}

