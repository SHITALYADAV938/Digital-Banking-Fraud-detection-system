# Banking Fraud Detection System - API Documentation

## Overview
A comprehensive Java-based banking fraud detection system with ML models, risk scoring, behavioral analysis, and real-time monitoring.

## Base URL
```
http://localhost:8080/api/txn
```

---

## Core Transaction Endpoints

### 1. Add Transaction
**POST** `/add`

Add a new transaction and get fraud detection analysis.

**Request Body:**
```json
{
  "transactionId": "TXN123456",
  "amount": 25000.00,
  "currency": "INR",
  "senderAccount": "ACC001",
  "receiverAccount": "ACC002"
}
```

**Response:**
- Success: `✅ Transaction added successfully (Fraud Score: 25)`
- Fraud: `❌ FRAUD ALERT: ML Model detected fraud (Score: 75%, Risk Level: High Risk)`
- Pending: `⚠️ PENDING REVIEW: Medium risk transaction (Score: 45%, Risk Level: Medium Risk)`

---

### 2. Batch Transaction Processing
**POST** `/batch`

Process multiple transactions in a single request.

**Request Body:**
```json
[
  {
    "transactionId": "TXN001",
    "amount": 10000,
    "currency": "INR",
    "senderAccount": "ACC001",
    "receiverAccount": "ACC002"
  },
  {
    "transactionId": "TXN002",
    "amount": 50000,
    "currency": "INR",
    "senderAccount": "ACC003",
    "receiverAccount": "ACC004"
  }
]
```

**Response:**
```json
{
  "total": 2,
  "success": 1,
  "fraud": 1,
  "pending": 0,
  "fraudTransactionIds": ["TXN002"]
}
```

---

## Fraud Detection Endpoints

### 3. Get Fraud Transactions
**GET** `/fraud`

Returns all transactions flagged as fraud.

**Response:**
```json
[
  {
    "transaction_id": "TXN123",
    "amount": 75000,
    "status": "FAILED",
    "fraud_score": 85,
    "fraud_reason": "ML Model detected fraud"
  }
]
```

---

### 4. Get Safe Transactions
**GET** `/safe`

Returns all safe transactions.

---

### 5. Get Pending Review Transactions
**GET** `/pending`

Returns transactions flagged for manual review.

---

### 6. Get High Risk Transactions
**GET** `/high-risk`

Returns transactions with fraud score >= 60.

---

### 7. Get Medium Risk Transactions
**GET** `/medium-risk`

Returns transactions with fraud score between 30-59.

---

## Risk Scoring & Analysis

### 8. Get Account Risk Score
**GET** `/risk-score/{accountNumber}`

Get comprehensive risk analysis for an account.

**Example:** `GET /api/txn/risk-score/ACC001`

**Response:**
```json
{
  "accountNumber": "ACC001",
  "riskScore": 65,
  "riskLevel": "High Risk",
  "riskFactors": {
    "Amount Risk": 5,
    "Velocity Risk": 15,
    "Time-based Risk": 10,
    "History Risk": 10,
    "Deviation Risk": 15
  }
}
```

---

### 9. Get Risk Level Distribution
**GET** `/risk-levels`

Get distribution of transactions across risk levels.

**Response:**
```json
{
  "critical": 5,
  "high": 12,
  "medium": 28,
  "low": 155
}
```

---

## Behavioral Analysis

### 10. Get Account Behavior Profile
**GET** `/behavior/{accountNumber}`

Analyze transaction patterns and behavior for an account.

**Example:** `GET /api/txn/behavior/ACC001`

**Response:**
```json
{
  "accountNumber": "ACC001",
  "patterns": {
    "avgTransactionsPerDay": 2.5,
    "peakHours": "14, 15, 16",
    "avgAmount": 15000.0,
    "maxAmount": 50000.0,
    "minAmount": 1000.0,
    "uniqueRecipients": 5,
    "mostFrequentRecipient": "ACC002",
    "nightTransactionCount": 0,
    "weekendTransactionCount": 3,
    "currencyDistribution": {
      "INR": 45,
      "USD": 2
    }
  }
}
```

---

## Model Performance & Analytics

### 11. Get Model Performance Metrics
**GET** `/model/performance`

Get ML model performance metrics (precision, recall, F1-score).

**Response:**
```json
{
  "truePositives": 45,
  "falsePositives": 8,
  "falseNegatives": 5,
  "trueNegatives": 342,
  "precision": 0.849,
  "recall": 0.900,
  "f1Score": 0.874
}
```

---

### 12. Get Fraud Statistics
**GET** `/model/statistics`

Get comprehensive fraud detection statistics.

**Response:**
```json
{
  "totalTransactions": 400,
  "fraudTransactions": 50,
  "safeTransactions": 342,
  "pendingReview": 8,
  "averageFraudScore": 35.5,
  "fraudRate": 12.5,
  "highRiskTransactions": 45,
  "mediumRiskTransactions": 28,
  "lowRiskTransactions": 327
}
```

---

### 13. Get Model Information
**GET** `/model/info`

Get information about the ML model.

**Response:**
```json
{
  "modelType": "Random Forest",
  "totalTransactions": 400,
  "fraudTransactions": 50,
  "trainingSamples": 350,
  "lastRetrained": "On application startup",
  "features": [
    "Amount",
    "Hour of Day",
    "Same Account",
    "Recent Transaction Count",
    "Average Recent Amount",
    "Currency Code"
  ]
}
```

---

### 14. Retrain Model
**POST** `/model/retrain`

Manually trigger model retraining with latest data.

**Response:**
```json
{
  "status": "success",
  "message": "Model retrained successfully",
  "trainingSamples": 350,
  "retrainedAt": "2026-01-01T22:00:00"
}
```

---

## Fraud Pattern Detection

### 15. Get Fraud Patterns
**GET** `/patterns`

Detect and return various fraud patterns.

**Response:**
```json
[
  {
    "patternName": "Rapid-Fire Transactions",
    "description": "Multiple transactions from same account in short time",
    "count": 3,
    "details": [
      "ACC001 (8 transactions)",
      "ACC002 (6 transactions)",
      "ACC003 (5 transactions)"
    ]
  },
  {
    "patternName": "Round Number Amounts",
    "description": "Suspicious round number transaction amounts",
    "count": 5,
    "details": [
      "TXN001 - ACC001 - ₹50000",
      "TXN002 - ACC002 - ₹100000"
    ]
  },
  {
    "patternName": "Suspicious Receivers",
    "description": "Receivers with multiple fraud attempts",
    "count": 2,
    "details": [
      "ACC999 - 5 fraud attempts, Total: ₹250000"
    ]
  }
]
```

---

## Analytics Dashboard

### 16. Get Dashboard Analytics
**GET** `/analytics/dashboard`

Get comprehensive dashboard data including statistics, performance, patterns, and recent fraud.

**Response:**
```json
{
  "statistics": { /* fraud statistics */ },
  "modelPerformance": { /* model metrics */ },
  "fraudPatterns": [ /* detected patterns */ ],
  "recentFraud": [ /* recent fraud transactions */ ],
  "highRiskAccounts": [ /* accounts with high risk */ ]
}
```

---

## Transaction Summary

### 17. Get Transaction Summary
**GET** `/summary`

Get summary of all transactions.

**Response:**
```json
{
  "total": 400,
  "fraud": 50,
  "safe": 342
}
```

---

## Features

### ML-Based Fraud Detection
- **Random Forest Classifier** with 100 trees
- Real-time fraud probability scoring
- Feature extraction from transaction data
- Automatic model training on historical data

### Risk Scoring System
- **Multi-factor risk analysis:**
  - Amount-based risk
  - Transaction velocity risk
  - Time-based risk (night transactions)
  - Account history risk
  - Amount deviation risk
- **Risk Levels:** Low (0-30), Medium (31-60), High (61-85), Critical (86-100)

### Behavioral Analysis
- Account behavior profiling
- Anomaly detection based on historical patterns
- Transaction frequency analysis
- Recipient pattern analysis
- Time pattern analysis

### Fraud Pattern Detection
- Rapid-fire transaction detection
- Round number amount detection
- Suspicious receiver identification
- Increasing amount pattern detection

### Model Management
- Model performance metrics (Precision, Recall, F1-Score)
- Model retraining capability
- Model versioning information
- Feature importance tracking

### Batch Processing
- Process multiple transactions efficiently
- Bulk fraud detection
- Batch result aggregation

---

## Risk Factors Explained

1. **Amount Risk:** Based on transaction amount thresholds
2. **Velocity Risk:** Number of transactions in short time period
3. **Time-based Risk:** Unusual transaction times (night hours)
4. **History Risk:** Past fraud history of accounts
5. **Deviation Risk:** Deviation from account's average transaction amount

---

## Status Codes

- **ADDED:** Transaction approved and safe
- **FAILED:** Transaction flagged as fraud
- **PENDING_REVIEW:** Medium risk, requires manual review

---

## Error Handling

All endpoints return appropriate HTTP status codes:
- `200 OK` - Success
- `400 Bad Request` - Invalid input
- `500 Internal Server Error` - Server error

---

## Notes

- The ML model automatically trains on startup using historical data
- Model can be manually retrained via `/model/retrain` endpoint
- Fraud scores range from 0-100
- Risk levels are automatically calculated based on fraud scores
- All timestamps are in server timezone


