package com.example.txnapi.controller;

import com.example.txnapi.model.Transaction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("/api/txn")
public class TransactionController {
    private static final Logger logger =
            LoggerFactory.getLogger(TransactionController.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PostMapping("/add")

    public String addTransaction(@RequestBody Transaction txn) {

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
        }

        // 4️⃣ Save transaction
        String sql = "INSERT INTO transactions " +
                "(transaction_id, amount, currency, sender_account, receiver_account, " +
                "status, is_safe, fraud_reason, ts) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())";

        jdbcTemplate.update(sql,
                txn.getTransactionId(),
                txn.getAmount(),
                txn.getCurrency(),
                txn.getSenderAccount(),
                txn.getReceiverAccount(),
                txn.getStatus(),
                txn.getIsSafe(),
                txn.getFraudReason()
        );

        // 5️⃣ API Response
        if ("FAILED".equals(txn.getStatus())) {
            return "❌ FRAUD ALERT: " + txn.getFraudReason();
        }

        return "✅ Transaction added successfully";
    }


    private void checkTransaction(Transaction txn) {

        // Default values
        txn.setStatus("ADDED");
        txn.setIsSafe("YES");
        txn.setFraudReason(null);

        // RULE 1: Same sender & receiver
        if (txn.getSenderAccount().equals(txn.getReceiverAccount())) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Sender and receiver account are same");
            return;
        }

        // RULE 2: High amount rule
        if (txn.getAmount() > 50000) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("High transaction amount");
            return;
        }

        // RULE 3: Multiple transactions in short time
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
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Multiple transactions from same account in short time");
        }
        if (txn.getAmount() <= 0) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Invalid transaction amount");
            return;
        }

        // RULE 3: High amount rule
        if (txn.getAmount() > 50000) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("High transaction amount");
            return;
        }

        // RULE 4: Invalid currency
        List<String> validCurrencies = List.of("INR", "USD", "EUR");
        if (!validCurrencies.contains(txn.getCurrency())) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("Invalid currency type");
            return;
        }

        // RULE 5: Multiple transactions in short time (1 minute)
//        String sql =
//                "SELECT COUNT(*) FROM transactions " +
//                        "WHERE sender_account = ? " +
//                        "AND ts >= NOW() - INTERVAL 1 MINUTE";
//
//        Integer count = jdbcTemplate.queryForObject(
//                sql,
//                Integer.class,
//                txn.getSenderAccount()
//        );
//
//        if (count != null && count >= 3) {
//            txn.setStatus("FAILED");
//            txn.setIsSafe("NO");
//            txn.setFraudReason("Multiple transactions from same account in short time");
//            return;
//        }

        // RULE 6: Night-time high amount transaction
        int hour = LocalDateTime.now().getHour();
        if (hour >= 0 && hour <= 5 && txn.getAmount() > 20000) {
            txn.setStatus("FAILED");
            txn.setIsSafe("NO");
            txn.setFraudReason("High amount transaction during night hours");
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


}



