// ================= SYSTEM INITIALIZATION =================
function logDebug(msg) {
    console.log("[DEBUG] " + msg);
}

window.onerror = function (msg, url, line) {
    const errorMsg = "JS Error: " + msg + " at " + line;
    logDebug(errorMsg);
    const content = document.getElementById("content");
    if (content) {
        content.innerHTML = `<div class="card"><h2 class="fraud">⚠️ System Error</h2><p>${errorMsg}</p></div>`;
    }
};

window.addEventListener("load", function () {
    logDebug("Window Loaded");
    checkAuth();
    setupLogout();
    router();
});

window.addEventListener("hashchange", function () {
    logDebug("Hash Changed to " + location.hash);
    router();
});

function setupLogout() {
    const logoutBtn = document.getElementById('logoutBtn');
    if (logoutBtn) {
        logoutBtn.addEventListener('click', function (e) {
            e.preventDefault();
            localStorage.clear();
            window.location.href = 'login.html';
        });
    }
}

function checkAuth() {
    if (!localStorage.getItem('authToken')) {
        if (!location.pathname.includes('login.html')) {
            window.location.href = 'login.html';
        }
    }
    const username = localStorage.getItem('username') || 'User';
    const display = document.getElementById('usernameDisplay');
    if (display) display.textContent = username;
}

function router() {
    const route = location.hash || "#dashboard";
    const content = document.getElementById("content");
    if (!content) return;

    if (route === "#dashboard") showDashboard();
    else if (route === "#add") showAdd();
    else if (route === "#all") loadAllTransactionsTable();
    else if (route === "#analytics") showAnalytics();
    else if (route === "#patterns") showFraudPatterns();
    else if (route === "#risk") showRiskAnalysis();
    else showDashboard();
}

// ================= DASHBOARD =================
function showDashboard() {
    const content = document.getElementById("content");
    content.innerHTML = `<div class="card"><p>⏳ Loading dashboard metrics...</p></div>`;

    Promise.all([
        fetch("/api/txn/analytics/dashboard").then(r => r.ok ? r.json() : {}).catch(() => ({})),
        fetch("/api/txn/model/statistics").then(r => r.ok ? r.json() : {}).catch(() => ({})),
        fetch("/api/txn/risk-levels").then(r => r.ok ? r.json() : {}).catch(() => ({}))
    ]).then(([dashboard, stats, riskLevels]) => {
        const total = stats.totalTransactions || 0;
        const fraud = stats.fraudTransactions || 0;
        const safe = stats.safeTransactions || 0;
        const pending = stats.pendingReview || 0;
        const fraudPct = total ? ((fraud / total) * 100).toFixed(1) : 0;
        const avgScore = stats.averageFraudScore ? stats.averageFraudScore.toFixed(1) : 0;

        content.innerHTML = `
            <div class="card">
                <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px;">
                    <h2 style="margin: 0;">📊 Transaction Overview</h2>
                    <button onclick="showDashboard()" style="width: auto; background: #3b82f6; padding: 8px 16px;">🔄 Refresh</button>
                </div>

                <div class="cards">
                    <div class="card stat">
                        <h1>${total}</h1>
                        <p>Total Transactions</p>
                    </div>
                    <div class="card stat safe">
                        <h1 class="safe">${safe}</h1>
                        <p>✅ Safe</p>
                    </div>
                    <div class="card stat fraud">
                        <h1 class="fraud">${fraud}</h1>
                        <p>🚨 Fraud (${fraudPct}%)</p>
                    </div>
                    <div class="card stat pending">
                        <h1 class="pending">${pending}</h1>
                        <p>⚠️ Suspicious</p>
                    </div>
                </div>

                <div class="cards">
                    <div class="card stat">
                        <h2>${avgScore}</h2>
                        <p>Avg Fraud Score</p>
                    </div>
                    <div class="card stat">
                        <h2>${stats.highRiskTransactions || 0}</h2>
                        <p>🔴 High Risk</p>
                    </div>
                    <div class="card stat">
                        <h2>${stats.mediumRiskTransactions || 0}</h2>
                        <p>🟡 Medium Risk</p>
                    </div>
                    <div class="card stat">
                        <h2>${stats.lowRiskTransactions || 0}</h2>
                        <p>🟢 Low Risk</p>
                    </div>
                </div>

                <div style="display: flex; gap: 20px; margin-top: 20px;">
                    <div style="flex: 1; text-align: center;">
                        <h3>Risk Level Distribution</h3>
                        <canvas id="riskChart" width="300" height="300"></canvas>
                    </div>
                    <div style="flex: 1; text-align: center;">
                        <h3>Transaction Status</h3>
                        <canvas id="statusChart" width="300" height="300"></canvas>
                    </div>
                </div>

                <h3 style="margin-top: 30px;">🚨 Recent Fraud Alerts</h3>
                <div class="fraud-list">
                    ${(dashboard.recentFraud || []).slice(0, 5).map(f => `
                        <div class="fraud-item">
                            <strong>${f.transaction_id || f.TRANSACTION_ID}</strong> | 
                            Score: <strong class="fraud">${f.fraud_score || f.FRAUD_SCORE || 0}</strong> | 
                            ${f.fraud_reason || f.FRAUD_REASON || 'No reason specified'}
                        </div>
                    `).join("")}
                    ${!(dashboard.recentFraud && dashboard.recentFraud.length) ? '<p>No recent fraud alerts.</p>' : ''}
                </div>
            </div>
        `;

        drawRiskChart(riskLevels || {});
        drawStatusChart(safe, fraud, pending);
    }).catch(err => {
        logDebug("Dashboard error: " + err.message);
        content.innerHTML = `<div class="card"><h2 class="fraud">Error</h2><p>${err.message}</p></div>`;
    });
}

function drawRiskChart(riskLevels) {
    const canvas = document.getElementById("riskChart");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const c = riskLevels.critical || 0;
    const h = riskLevels.high || 0;
    const m = riskLevels.medium || 0;
    const l = riskLevels.low || 0;
    const total = c + h + m + l || 1;

    ctx.clearRect(0, 0, 300, 300);
    let startAngle = 0;
    const colors = ["#dc2626", "#ef4444", "#f59e0b", "#22c55e"];
    const data = [c, h, m, l];

    data.forEach((val, i) => {
        const angle = (val / total) * 2 * Math.PI;
        ctx.beginPath();
        ctx.moveTo(150, 150);
        ctx.arc(150, 150, 120, startAngle, startAngle + angle);
        ctx.fillStyle = colors[i];
        ctx.fill();
        startAngle += angle;
    });

    ctx.beginPath();
    ctx.arc(150, 150, 70, 0, 2 * Math.PI);
    ctx.fillStyle = "#ffffff";
    ctx.fill();
}

function drawStatusChart(safe, fraud, pending) {
    const canvas = document.getElementById("statusChart");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const total = (safe + fraud + pending) || 1;

    const sA = (safe / total) * 2 * Math.PI;
    const fA = (fraud / total) * 2 * Math.PI;

    ctx.clearRect(0, 0, 300, 300);

    // Safe
    ctx.beginPath();
    ctx.moveTo(150, 150);
    ctx.arc(150, 150, 120, 0, sA);
    ctx.fillStyle = "#22c55e";
    ctx.fill();

    // Fraud
    ctx.beginPath();
    ctx.moveTo(150, 150);
    ctx.arc(150, 150, 120, sA, sA + fA);
    ctx.fillStyle = "#ef4444";
    ctx.fill();

    // Pending
    ctx.beginPath();
    ctx.moveTo(150, 150);
    ctx.arc(150, 150, 120, sA + fA, 2 * Math.PI);
    ctx.fillStyle = "#f59e0b";
    ctx.fill();

    ctx.beginPath();
    ctx.arc(150, 150, 70, 0, 2 * Math.PI);
    ctx.fillStyle = "#ffffff";
    ctx.fill();
}

// ================= ALL TRANSACTIONS =================
function loadAllTransactionsTable() {
    const content = document.getElementById("content");
    content.innerHTML = `<div class="card"><h2>📋 All Transactions</h2><p>⏳ Loading transactions...</p></div>`;

    fetch("/api/txn/all")
        .then(res => res.ok ? res.json() : [])
        .then(data => renderAllTransactions(data))
        .catch(err => {
            content.innerHTML = `<div class="card"><h2 class="fraud">Error</h2><p>${err.message}</p></div>`;
        });
}

function renderAllTransactions(list) {
    const content = document.getElementById("content");
    let html = `
        <div class="card">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px;">
                <h2 style="margin:0;">📋 All Transactions (${list.length})</h2>
                <button onclick="loadAllTransactionsTable()" style="width:auto; background:#6366f1;">🔄 Refresh</button>
            </div>
            
            <div style="display: flex; gap: 15px; margin-bottom: 20px; background: #f8fafc; padding: 15px; border-radius: 12px;">
                <input id="tableSearch" placeholder="Search ID, Account, Reason..." onkeyup="applyAllFilters()" style="flex:1; padding:10px; border:1px solid #ddd; border-radius:8px;">
                <select id="statusFilter" onchange="applyAllFilters()" style="width:200px; padding:10px; border:1px solid #ddd; border-radius:8px;">
                    <option value="ALL">All Statuses</option>
                    <option value="ADDED">✅ Safe</option>
                    <option value="FAILED">🚨 Fraud</option>
                    <option value="SUSPICIOUS">⚠️ Suspicious</option>
                    <option value="PENDING_REVIEW">🔍 Pending</option>
                </select>
            </div>

            <table id="txnTable" style="margin-top:10px;">
                <thead>
                    <tr>
                        <th style="padding:12px;">ID</th>
                        <th style="padding:12px;">Status</th>
                        <th style="padding:12px;">Score</th>
                        <th style="padding:12px;">Amount</th>
                        <th style="padding:12px;">Account (S/R)</th>
                        <th style="padding:12px;">Reason</th>
                        <th style="padding:12px;">Actions</th>
                    </tr>
                </thead>
                <tbody id="txnTableBody">
    `;

    if (list.length === 0) {
        html += `<tr><td colspan="7" style="padding:40px; color:#64748b;">No transactions records found.</td></tr>`;
    } else {
        list.forEach(t => {
            const status = t.status || t.STATUS || "UNKNOWN";
            const score = t.fraud_score || t.FRAUD_SCORE || 0;
            const isFraud = status === "FAILED";
            const isSuspicious = status === "SUSPICIOUS" || status === "PENDING_REVIEW";
            const cls = isFraud ? "fraud" : (isSuspicious ? "pending" : "safe");
            const scoreClass = score > 75 ? "fraud" : (score >= 50 ? "pending" : "safe");

            const label = status === 'ADDED' ? '✅ SAFE' : (isFraud ? '🚨 FRAUD' : '⚠️ SUSPICIOUS');

            html += `
                <tr class="${cls}" data-status="${status}">
                    <td style="padding:12px;">${t.transaction_id || t.TRANSACTION_ID || "-"}</td>
                    <td style="padding:12px; font-weight:bold;">${label}</td>
                    <td style="padding:12px;" class="${scoreClass}"><strong>${score}</strong></td>
                    <td style="padding:12px;">₹${(t.amount || t.AMOUNT || 0).toLocaleString()}</td>
                    <td style="padding:12px; text-align:left; font-size:11px;">
                        S: ${t.sender_account || t.SENDER_ACCOUNT || "-"}<br>
                        R: ${t.receiver_account || t.RECEIVER_ACCOUNT || "-"}
                    </td>
                    <td style="padding:12px; font-size:12px;">${t.fraud_reason || t.FRAUD_REASON || "-"}</td>
                    <td style="padding:12px;">
                        <button onclick="recheckTxn('${t.transaction_id || t.TRANSACTION_ID}')" style="width:auto; font-size:11px; padding:6px 10px; background:#f59e0b;">🔄 Recheck</button>
                    </td>
                </tr>
            `;
        });
    }

    html += `</tbody></table></div>`;
    content.innerHTML = html;
}

function applyAllFilters() {
    const s = document.getElementById("tableSearch").value.toLowerCase();
    const f = document.getElementById("statusFilter").value;
    const items = document.querySelectorAll("#txnTableBody tr");

    items.forEach(row => {
        const text = row.innerText.toLowerCase();
        const status = row.getAttribute("data-status");
        const matchS = text.includes(s);
        const matchF = f === "ALL" || status === f || (f === "SUSPICIOUS" && status === "PENDING_REVIEW");
        row.style.display = (matchS && matchF) ? "" : "none";
    });
}

// ================= ANALYTICS =================
function showAnalytics() {
    const content = document.getElementById("content");
    content.innerHTML = `<div class="card"><p>⏳ Loading analytics...</p></div>`;

    Promise.all([
        fetch("/api/txn/model/statistics").then(r => r.ok ? r.json() : {}).catch(() => ({})),
        fetch("/api/txn/model/performance").then(r => r.ok ? r.json() : {}).catch(() => ({}))
    ]).then(([stats, performance]) => {
        content.innerHTML = `
            <div class="card">
                <h2>📈 Analytics Dashboard</h2>
                
                <h3>📊 Model Performance</h3>
                <div class="cards">
                    <div class="card stat">
                        <h2>${((performance.precision || 0) * 100).toFixed(1)}%</h2>
                        <p>Precision</p>
                    </div>
                    <div class="card stat">
                        <h2>${((performance.recall || 0) * 100).toFixed(1)}%</h2>
                        <p>Recall</p>
                    </div>
                    <div class="card stat">
                        <h2>${((performance.f1Score || 0) * 100).toFixed(1)}%</h2>
                        <p>F1-Score</p>
                    </div>
                </div>

                <h3>📉 Confusion Matrix</h3>
                <table style="width: 100%; margin: 20px 0;">
                    <tr><th></th><th>Predicted Fraud</th><th>Predicted Safe</th></tr>
                    <tr>
                        <th>Actual Fraud</th>
                        <td class="safe">TP: ${performance.truePositives || 0}</td>
                        <td class="fraud">FN: ${performance.falseNegatives || 0}</td>
                    </tr>
                    <tr>
                        <th>Actual Safe</th>
                        <td class="fraud">FP: ${performance.falsePositives || 0}</td>
                        <td class="safe">TN: ${performance.trueNegatives || 0}</td>
                    </tr>
                </table>

                <h3>📊 Overall Statistics</h3>
                <div class="cards">
                    <div class="card stat">
                        <h2>${stats.totalTransactions || 0}</h2>
                        <p>Total Transactions</p>
                    </div>
                    <div class="card stat">
                        <h2>${(stats.fraudRate || 0).toFixed(2)}%</h2>
                        <p>Fraud Rate</p>
                    </div>
                    <div class="card stat">
                        <h2>${(stats.averageFraudScore || 0).toFixed(1)}</h2>
                        <p>Avg Fraud Score</p>
                    </div>
                </div>
            </div>
        `;
    }).catch(err => {
        content.innerHTML = `<div class="card"><h2 class="fraud">Error</h2><p>${err.message}</p></div>`;
    });
}

// ================= PATTERNS & RISK =================
function showFraudPatterns() {
    const content = document.getElementById("content");
    content.innerHTML = `<div class="card"><p>⏳ Loading patterns...</p></div>`;

    fetch("/api/txn/patterns")
        .then(r => r.ok ? r.json() : [])
        .then(patterns => {
            content.innerHTML = `
                <div class="card">
                    <h2>🔍 Fraud Patterns Detection</h2>
                    ${patterns.map(p => `
                        <div style="margin: 20px 0; padding: 15px; background: #fef3c7; border-radius: 8px; border-left: 4px solid #f59e0b;">
                            <h3>${p.patternName}</h3>
                            <p>${p.description}</p>
                            <p><strong>Occurrences:</strong> ${p.count}</p>
                            ${p.details && p.details.length ? `<ul>${p.details.map(d => `<li>${d}</li>`).join("")}</ul>` : ''}
                        </div>
                    `).join("")}
                    ${patterns.length === 0 ? '<p>No specific fraud patterns detected by the system yet.</p>' : ''}
                </div>
            `;
        }).catch(err => {
            content.innerHTML = `<div class="card"><h2>Patterns</h2><p>${err.message}</p></div>`;
        });
}

function showRiskAnalysis() {
    document.getElementById("content").innerHTML = `
        <div class="card">
            <h2>⚡ Risk Analysis</h2>
            <p>Analyze the risk profile of a specific account.</p>
            <div style="display:flex; gap:10px; margin-top:15px;">
                <input id="riskAccount" placeholder="Enter Account Number (e.g. ACC001)" style="flex:1;">
                <button onclick="analyzeRisk()" style="width: auto;">Analyze</button>
            </div>
            <div id="riskResult" style="margin-top: 20px;"></div>
        </div>
    `;
}

function analyzeRisk() {
    const account = document.getElementById("riskAccount").value;
    if (!account) return alert("Please enter an account number");

    const res = document.getElementById("riskResult");
    res.innerHTML = "<p>Analyzing behavior...</p>";

    Promise.all([
        fetch(`/api/txn/risk-score/${account}`).then(r => r.ok ? r.json() : {}).catch(() => ({})),
        fetch(`/api/txn/behavior/${account}`).then(r => r.ok ? r.json() : {}).catch(() => ({}))
    ]).then(([risk, behavior]) => {
        res.innerHTML = `
            <div style="margin-top: 20px; border-top: 1px solid #ddd; padding-top:20px;">
                <h3>Account: ${account}</h3>
                <div class="cards" style="margin: 15px 0;">
                    <div class="card stat">
                        <h1>${risk.riskScore || 0}</h1>
                        <p>Risk Score</p>
                    </div>
                    <div class="card stat">
                        <h2 style="color: #6366f1;">${risk.riskLevel || 'Unknown'}</h2>
                        <p>Risk Category</p>
                    </div>
                </div>
                
                <h4>Risk Factors</h4>
                <ul>
                    ${risk.riskFactors ? Object.entries(risk.riskFactors).map(([k, v]) => `<li><strong>${k}:</strong> ${v}</li>`).join("") : '<li>No specific factors listed.</li>'}
                </ul>

                <h4>Behavioral Patterns</h4>
                <div style="display:grid; grid-template-columns: 1fr 1fr; gap:10px;">
                    ${Object.entries(behavior.patterns || {}).map(([k, v]) => `
                        <div style="background:#f8fafc; padding:10px; border-radius:6px; font-size:13px;">
                            <strong>${k}:</strong> ${v}
                        </div>
                    `).join("")}
                </div>
            </div>
        `;
    }).catch(err => {
        res.innerHTML = `<p class="fraud">Error: ${err.message}</p>`;
    });
}

// ================= ADD TRANSACTION =================
function showAdd() {
    document.getElementById("content").innerHTML = `
        <div class="card">
            <h2>➕ Add Transaction</h2>
            <div style="display:grid; grid-template-columns: 1fr 1fr; gap:15px;">
                <div>
                    <label>Transaction ID</label>
                    <input id="tin" placeholder="TXN001">
                </div>
                <div>
                    <label>Amount (INR)</label>
                    <input id="tam" type="number" placeholder="25000">
                </div>
                <div>
                    <label>Sender Account</label>
                    <input id="tse" placeholder="ACC123">
                </div>
                <div>
                    <label>Receiver Account</label>
                    <input id="tre" placeholder="ACC456">
                </div>
            </div>
            <button onclick="submitNewTxn()" style="margin-top:20px;">Submit Transaction</button>
            <div id="res" style="margin-top: 20px;"></div>
        </div>
    `;
}

function submitNewTxn() {
    const data = {
        transactionId: document.getElementById("tin").value,
        amount: Number(document.getElementById("tam").value),
        senderAccount: document.getElementById("tse").value,
        receiverAccount: document.getElementById("tre").value,
        currency: "INR"
    };

    const res = document.getElementById("res");
    res.innerHTML = "<p>Processing...</p>";

    fetch("/api/txn/add", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(data)
    })
        .then(r => r.text())
        .then(t => {
            const isF = t.includes("FRAUD");
            const isS = t.includes("SUSPICIOUS");
            const color = isF ? "#fee2e2" : (isS ? "#fef3c7" : "#dcfce7");
            res.innerHTML = `<div style="padding:15px; border-radius:8px; background:${color}; font-weight:bold;">${t}</div>
                        <div style="margin-top:10px;"><button onclick="loadAllTransactionsTable()" style="width:auto;">View Table</button></div>`;
        })
        .catch(e => {
            res.innerHTML = `<p class="fraud">${e.message}</p>`;
        });
}

// ================= HELPERS =================
function recheckTxn(id) {
    fetch("/api/txn/recheck/" + id, { method: "POST" })
        .then(r => r.text())
        .then(t => {
            alert(t);
            location.reload(); // Refresh to show update
        })
        .catch(e => alert(e.message));
}
