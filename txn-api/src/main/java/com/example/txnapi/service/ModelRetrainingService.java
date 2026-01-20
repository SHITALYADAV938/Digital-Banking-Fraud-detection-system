package com.example.txnapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class ModelRetrainingService {
    private static final Logger logger = LoggerFactory.getLogger(ModelRetrainingService.class);
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    @Autowired
    private FraudDetectionService fraudDetectionService;
    
    public Map<String, Object> retrainModel() {
        Map<String, Object> result = new HashMap<>();
        
        try {
            logger.info("🔄 Starting model retraining...");
            
            // Get training data statistics
            Integer totalSamples = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE ts >= NOW() - INTERVAL 30 DAY",
                    Integer.class
            );
            
            if (totalSamples == null || totalSamples < 50) {
                result.put("status", "insufficient_data");
                result.put("message", "Need at least 50 transactions for retraining. Current: " + 
                        (totalSamples != null ? totalSamples : 0));
                return result;
            }
            
            // Reinitialize the model (this will retrain with latest data)
            fraudDetectionService.initializeModel();
            
            result.put("status", "success");
            result.put("message", "Model retrained successfully");
            result.put("trainingSamples", totalSamples);
            result.put("retrainedAt", LocalDateTime.now().toString());
            
            logger.info("✅ Model retraining completed with {} samples", totalSamples);
            
        } catch (Exception e) {
            logger.error("❌ Error retraining model: {}", e.getMessage(), e);
            result.put("status", "error");
            result.put("message", e.getMessage());
        }
        
        return result;
    }
    
    public Map<String, Object> getModelInfo() {
        Map<String, Object> info = new HashMap<>();
        
        try {
            Integer totalTransactions = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions", Integer.class);
            
            Integer fraudTransactions = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE status = 'FAILED'", Integer.class);
            
            Integer trainingSamples = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transactions WHERE ts >= NOW() - INTERVAL 30 DAY",
                    Integer.class);
            
            info.put("modelType", "Random Forest");
            info.put("totalTransactions", totalTransactions != null ? totalTransactions : 0);
            info.put("fraudTransactions", fraudTransactions != null ? fraudTransactions : 0);
            info.put("trainingSamples", trainingSamples != null ? trainingSamples : 0);
            info.put("lastRetrained", "On application startup");
            info.put("features", new String[]{
                    "Amount", "Hour of Day", "Same Account", 
                    "Recent Transaction Count", "Average Recent Amount", "Currency Code"
            });
            
        } catch (Exception e) {
            logger.error("Error getting model info: {}", e.getMessage());
        }
        
        return info;
    }
}


