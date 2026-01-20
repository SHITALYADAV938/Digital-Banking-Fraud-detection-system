package com.example.txnapi.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    @Autowired
    private JavaMailSender mailSender;

    public void sendFraudAlert(String to, String transactionId, String reason) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(to);
            message.setSubject("🚨 Fraud Alert: Transaction " + transactionId);
            message.setText("Warning: A fraudulent transaction was detected.\n\n" +
                    "Transaction ID: " + transactionId + "\n" +
                    "Reason: " + reason + "\n\n" +
                    "Please verify this activity immediately.");
            
            logger.info("📧 Sending fraud alert email to {}...", to);
            mailSender.send(message);
            logger.info("✅ Email sent successfully to {}", to);
        } catch (Exception e) {
            logger.error("❌ Failed to send email to {}: {}", to, e.getMessage());
            if (e.getMessage().contains("Authentication failed")) {
                logger.error("💡 TIP: If you are using Gmail, make sure to use an 'App Password' instead of your regular password.");
            }
        }
    }
}
