package com.example.txnapi.service;

import com.example.txnapi.model.Transaction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class RiskScoringService {
    private static final Logger logger = LoggerFactory.getLogger(RiskScoringService.class);
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    public enum RiskLevel {
        LOW(0, 30, "Low Risk"),
        MEDIUM(31, 60, "Medium Risk"),
        HIGH(61, 85, "High Risk"),
        CRITICAL(86, 100, "Critical Risk");
        
        private final int minScore;
        private final int maxScore;
        private final String description;
        
        RiskLevel(int minScore, int maxScore, String description) {
            this.minScore = minScore;
            this.maxScore = maxScore;
            this.description = description;
        }
        
        public static RiskLevel fromScore(int score) {
            for (RiskLevel level : values()) {
                if (score >= level.minScore && score <= level.maxScore) {
                    return level;
                }
            }
            return CRITICAL;
        }
        
        public String getDescription() {
            return description;
        }
    }
    
    public RiskScore calculateRiskScore(Transaction txn, int mlFraudScore) {
        int totalRiskScore = mlFraudScore;
        Map<String, Integer> riskFactors = new HashMap<>();
        
        // Factor 1: Amount-based risk
        int amountRisk = calculateAmountRisk(txn.getAmount());
        totalRiskScore += amountRisk;
        riskFactors.put("Amount Risk", amountRisk);
        
        // Factor 2: Velocity risk (transaction frequency)
        int velocityRisk = calculateVelocityRisk(txn.getSenderAccount());
        totalRiskScore += velocityRisk;
        riskFactors.put("Velocity Risk", velocityRisk);
        
        // Factor 3: Time-based risk
        int timeRisk = calculateTimeRisk(txn.getAmount());
        totalRiskScore += timeRisk;
        riskFactors.put("Time-based Risk", timeRisk);
        
        // Factor 4: Account history risk
        int historyRisk = calculateHistoryRisk(txn.getSenderAccount(), txn.getReceiverAccount());
        totalRiskScore += historyRisk;
        riskFactors.put("History Risk", historyRisk);
        
        // Factor 5: Amount deviation risk
        int deviationRisk = calculateDeviationRisk(txn.getSenderAccount(), txn.getAmount());
        totalRiskScore += deviationRisk;
        riskFactors.put("Deviation Risk", deviationRisk);
        
        // Cap at 100
        totalRiskScore = Math.min(100, totalRiskScore);
        
        RiskLevel riskLevel = RiskLevel.fromScore(totalRiskScore);
        
        return new RiskScore(totalRiskScore, riskLevel, riskFactors);
    }
    
    private int calculateAmountRisk(double amount) {
        if (amount > 100000) return 15;
        if (amount > 75000) return 10;
        if (amount > 50000) return 5;
        return 0;
    }
    
    private int calculateVelocityRisk(String senderAccount) {
        try {
            // Check transactions in last 1 hour
            String sql = "SELECT COUNT(*) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 1 HOUR";
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, senderAccount);
            
            if (count == null) return 0;
            
            if (count >= 10) return 20;
            if (count >= 7) return 15;
            if (count >= 5) return 10;
            if (count >= 3) return 5;
            return 0;
        } catch (Exception e) {
            logger.error("Error calculating velocity risk: {}", e.getMessage());
            return 0;
        }
    }
    
    private int calculateTimeRisk(double amount) {
        int hour = LocalDateTime.now().getHour();
        
        // Night-time transactions (12 AM - 6 AM)
        if (hour >= 0 && hour < 6) {
            if (amount > 30000) return 15;
            if (amount > 15000) return 10;
            return 5;
        }
        
        // Early morning (6 AM - 9 AM)
        if (hour >= 6 && hour < 9) {
            if (amount > 50000) return 5;
            return 0;
        }
        
        return 0;
    }
    
    private int calculateHistoryRisk(String senderAccount, String receiverAccount) {
        try {
            // Check if receiver account has been flagged before
            String sql = "SELECT COUNT(*) FROM transactions " +
                    "WHERE receiver_account = ? " +
                    "AND status = 'FAILED' " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            Integer fraudCount = jdbcTemplate.queryForObject(sql, Integer.class, receiverAccount);
            
            if (fraudCount != null && fraudCount > 0) {
                return 10;
            }
            
            // Check sender's fraud history
            sql = "SELECT COUNT(*) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND status = 'FAILED' " +
                    "AND ts >= NOW() - INTERVAL 30 DAY";
            Integer senderFraudCount = jdbcTemplate.queryForObject(sql, Integer.class, senderAccount);
            
            if (senderFraudCount != null && senderFraudCount >= 3) {
                return 15;
            }
            
            return 0;
        } catch (Exception e) {
            logger.error("Error calculating history risk: {}", e.getMessage());
            return 0;
        }
    }
    
    private int calculateDeviationRisk(String senderAccount, double amount) {
        try {
            // Calculate average transaction amount for this account
            String sql = "SELECT AVG(amount) FROM transactions " +
                    "WHERE sender_account = ? " +
                    "AND ts >= NOW() - INTERVAL 30 DAY " +
                    "AND status = 'ADDED'";
            Double avgAmount = jdbcTemplate.queryForObject(sql, Double.class, senderAccount);
            
            if (avgAmount == null || avgAmount == 0) {
                return 0; // No history, can't calculate deviation
            }
            
            // Calculate deviation percentage
            double deviation = Math.abs(amount - avgAmount) / avgAmount;
            
            if (deviation > 5.0) return 15; // 500%+ deviation
            if (deviation > 3.0) return 10;  // 300%+ deviation
            if (deviation > 2.0) return 5;   // 200%+ deviation
            
            return 0;
        } catch (Exception e) {
            logger.error("Error calculating deviation risk: {}", e.getMessage());
            return 0;
        }
    }
    
    public static class RiskScore {
        private final int totalScore;
        private final RiskLevel riskLevel;
        private final Map<String, Integer> riskFactors;
        
        public RiskScore(int totalScore, RiskLevel riskLevel, Map<String, Integer> riskFactors) {
            this.totalScore = totalScore;
            this.riskLevel = riskLevel;
            this.riskFactors = riskFactors;
        }
        
        public int getTotalScore() {
            return totalScore;
        }
        
        public RiskLevel getRiskLevel() {
            return riskLevel;
        }
        
        public Map<String, Integer> getRiskFactors() {
            return riskFactors;
        }
    }
}


