package com.example.txnapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

@Service
public class ModelPerformanceService {
    private static final Logger logger = LoggerFactory.getLogger(ModelPerformanceService.class);
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    public ModelMetrics calculateModelPerformance() {
        try {
            // Get total transactions
            Integer totalTxns = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE ts >= NOW() - INTERVAL 7 DAY",
                    Integer.class
            );
            
            if (totalTxns == null || totalTxns == 0) {
                return new ModelMetrics(0, 0, 0, 0, 0.0, 0.0, 0.0);
            }
            
            // Get true positives (ML predicted fraud, actually fraud)
            Integer truePositives = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions " +
                            "WHERE fraud_score >= 60 AND status = 'FAILED' " +
                            "AND ts >= NOW() - INTERVAL 7 DAY",
                    Integer.class
            );
            
            // Get false positives (ML predicted fraud, actually safe)
            Integer falsePositives = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions " +
                            "WHERE fraud_score >= 60 AND status = 'ADDED' " +
                            "AND ts >= NOW() - INTERVAL 7 DAY",
                    Integer.class
            );
            
            // Get false negatives (ML predicted safe, actually fraud)
            Integer falseNegatives = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions " +
                            "WHERE fraud_score < 60 AND status = 'FAILED' " +
                            "AND ts >= NOW() - INTERVAL 7 DAY",
                    Integer.class
            );
            
            // Get true negatives (ML predicted safe, actually safe)
            Integer trueNegatives = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions " +
                            "WHERE fraud_score < 60 AND status = 'ADDED' " +
                            "AND ts >= NOW() - INTERVAL 7 DAY",
                    Integer.class
            );
            
            int tp = truePositives != null ? truePositives : 0;
            int fp = falsePositives != null ? falsePositives : 0;
            int fn = falseNegatives != null ? falseNegatives : 0;
            int tn = trueNegatives != null ? trueNegatives : 0;
            
            // Calculate metrics
            double precision = (tp + fp) > 0 ? (double) tp / (tp + fp) : 0.0;
            double recall = (tp + fn) > 0 ? (double) tp / (tp + fn) : 0.0;
            double f1Score = (precision + recall) > 0 ? 
                    2 * (precision * recall) / (precision + recall) : 0.0;
            
            return new ModelMetrics(tp, fp, fn, tn, precision, recall, f1Score);
            
        } catch (Exception e) {
            logger.error("Error calculating model performance: {}", e.getMessage(), e);
            return new ModelMetrics(0, 0, 0, 0, 0.0, 0.0, 0.0);
        }
    }
    
    public Map<String, Object> getFraudStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        try {
            // Total transactions
            Integer total = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions", Integer.class);
            stats.put("totalTransactions", total != null ? total : 0);
            
            // Fraud transactions
            Integer fraud = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE status = 'FAILED'", Integer.class);
            stats.put("fraudTransactions", fraud != null ? fraud : 0);
            
            // Safe transactions
            Integer safe = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE status = 'ADDED'", Integer.class);
            stats.put("safeTransactions", safe != null ? safe : 0);
            
            // Pending review
            Integer pending = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE status = 'PENDING_REVIEW'", Integer.class);
            stats.put("pendingReview", pending != null ? pending : 0);
            
            // Average fraud score
            Double avgFraudScore = jdbcTemplate.queryForObject(
                    "SELECT AVG(fraud_score) FROM transactions", Double.class);
            stats.put("averageFraudScore", avgFraudScore != null ? avgFraudScore : 0.0);
            
            // Fraud rate
            if (total != null && total > 0) {
                double fraudRate = (fraud != null ? fraud : 0) * 100.0 / total;
                stats.put("fraudRate", fraudRate);
            } else {
                stats.put("fraudRate", 0.0);
            }
            
            // High risk transactions (score >= 60)
            Integer highRisk = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE fraud_score >= 60", Integer.class);
            stats.put("highRiskTransactions", highRisk != null ? highRisk : 0);
            
            // Medium risk transactions (score 40-59)
            Integer mediumRisk = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE fraud_score BETWEEN 40 AND 59", Integer.class);
            stats.put("mediumRiskTransactions", mediumRisk != null ? mediumRisk : 0);
            
            // Low risk transactions (score < 40)
            Integer lowRisk = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE fraud_score < 40", Integer.class);
            stats.put("lowRiskTransactions", lowRisk != null ? lowRisk : 0);
            
        } catch (Exception e) {
            logger.error("Error getting fraud statistics: {}", e.getMessage(), e);
        }
        
        return stats;
    }
    
    public static class ModelMetrics {
        private final int truePositives;
        private final int falsePositives;
        private final int falseNegatives;
        private final int trueNegatives;
        private final double precision;
        private final double recall;
        private final double f1Score;
        
        public ModelMetrics(int tp, int fp, int fn, int tn, 
                          double precision, double recall, double f1Score) {
            this.truePositives = tp;
            this.falsePositives = fp;
            this.falseNegatives = fn;
            this.trueNegatives = tn;
            this.precision = precision;
            this.recall = recall;
            this.f1Score = f1Score;
        }
        
        public int getTruePositives() { return truePositives; }
        public int getFalsePositives() { return falsePositives; }
        public int getFalseNegatives() { return falseNegatives; }
        public int getTrueNegatives() { return trueNegatives; }
        public double getPrecision() { return precision; }
        public double getRecall() { return recall; }
        public double getF1Score() { return f1Score; }
    }
}


