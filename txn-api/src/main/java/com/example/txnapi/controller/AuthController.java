package com.example.txnapi.controller;

import com.example.txnapi.model.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.PostConstruct;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PostConstruct
    public void init() {
        // Create users table if not exists
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS users (" +
                "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                "username VARCHAR(50) NOT NULL UNIQUE," +
                "password VARCHAR(100) NOT NULL," +
                "email VARCHAR(100)," +
                "role VARCHAR(20) DEFAULT 'USER'," +
                "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                ")");
        
        // Add a demo user if table is empty
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        if (count != null && count == 0) {
            jdbcTemplate.execute("INSERT INTO users (username, password, email, role) VALUES ('admin', 'password', 'admin@example.com', 'ADMIN')");
        }
    }

    @PostMapping("/signup")
    public Map<String, Object> signup(@RequestBody User user) {
        Map<String, Object> response = new HashMap<>();
        try {
            String sql = "INSERT INTO users (username, password, email, role) VALUES (?, ?, ?, ?)";
            jdbcTemplate.update(sql, user.getUsername(), user.getPassword(), user.getEmail(), "USER");
            response.put("success", true);
            response.put("message", "User registered successfully");
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "Username already exists or database error");
        }
        return response;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> credentials) {
        String username = credentials.get("username");
        String password = credentials.get("password");
        
        Map<String, Object> response = new HashMap<>();
        
        String sql = "SELECT * FROM users WHERE username = ? AND password = ?";
        List<Map<String, Object>> users = jdbcTemplate.queryForList(sql, username, password);
        
        if (!users.isEmpty()) {
            Map<String, Object> user = users.get(0);
            response.put("success", true);
            response.put("token", UUID.randomUUID().toString()); // Simple token for demo
            response.put("username", user.get("username"));
            response.put("role", user.get("role"));
        } else {
            response.put("success", false);
            response.put("message", "Invalid username or password");
        }
        
        return response;
    }
}
