package in.bushansirgur.moneymanager.controller;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping({"/status", "/health"})
public class HomeController {

    private final JdbcTemplate jdbc;

    public HomeController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Value("${spring.application.name:moneymanager}")
    private String appName;

    @GetMapping
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> response = new LinkedHashMap<>();
        boolean databaseUp;
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            databaseUp = true;
        } catch (DataAccessException e) {
            databaseUp = false;
        }
        response.put("status", databaseUp ? "UP" : "DOWN");
        response.put("app", appName);
        response.put("timestamp", LocalDateTime.now().toString());
        return ResponseEntity.status(databaseUp ? 200 : 503).body(response);
    }
}