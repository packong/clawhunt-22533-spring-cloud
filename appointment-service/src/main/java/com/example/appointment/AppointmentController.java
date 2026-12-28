package com.example.appointment;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final JdbcTemplate jdbc;
    private final RestClient audit;

    public AppointmentController(JdbcTemplate jdbc, RestClient.Builder builder) {
        this.jdbc = jdbc;
        this.audit = builder.baseUrl("http://audit-service").build();
    }

    private Map<String, Object> view(Map<String, Object> r) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("id", ((Number) r.get("ID")).longValue());
        b.put("vehicleId", ((Number) r.get("VEHICLE_ID")).longValue());
        b.put("customerName", r.get("CUSTOMER_NAME"));
        b.put("clientType", r.get("CLIENT_TYPE"));
        b.put("start", r.get("START_AT"));
        b.put("end", r.get("END_AT"));
        b.put("status", r.get("STATUS"));
        return b;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(value = "vehicleId", required = false) Long vehicleId) {
        List<Map<String, Object>> rows = vehicleId == null
                ? jdbc.queryForList("SELECT * FROM appointments ORDER BY id")
                : jdbc.queryForList("SELECT * FROM appointments WHERE vehicle_id=? ORDER BY id", vehicleId);
        return rows.stream().map(this::view).toList();
    }

    @PostMapping
    public ResponseEntity<?> create(
            @RequestBody Map<String, Object> req,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        long vehicleId = ((Number) req.get("vehicleId")).longValue();
        String customer = String.valueOf(req.get("customerName"));
        String clientType = String.valueOf(req.get("clientType"));
        LocalDateTime start = OffsetDateTime.parse(String.valueOf(req.get("start"))).toLocalDateTime();
        LocalDateTime end = OffsetDateTime.parse(String.valueOf(req.get("end"))).toLocalDateTime();
        if (!end.isAfter(start)) {
            return ResponseEntity.status(422).body(Map.of(
                    "code", "INVALID_WINDOW", "message", "end must be after start"));
        }
        Integer clash = jdbc.queryForObject(
                "SELECT COUNT(*) FROM appointments WHERE vehicle_id=? AND status='CONFIRMED' AND start_at=?",
                Integer.class, vehicleId, start.toString());
        if (clash != null && clash > 0) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "code", "TIME_CONFLICT", "message", "vehicle already booked at this time"));
        }
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(
                    "INSERT INTO appointments(vehicle_id,customer_name,client_type,start_at,end_at,idempotency_key,status) VALUES (?,?,?,?,?,?,'CONFIRMED')",
                    new String[] {"ID"});
            ps.setLong(1, vehicleId);
            ps.setString(2, customer);
            ps.setString(3, clientType);
            ps.setString(4, start.toString());
            ps.setString(5, end.toString());
            ps.setString(6, idempotencyKey);
            return ps;
        }, keys);
        long id = keys.getKey().longValue();
        try {
            audit.post().uri("/api/audit/events")
                    .body(Map.of("type", "APPOINTMENT_CREATED", "ref", id))
                    .retrieve().toBodilessEntity();
        } catch (Exception ignored) {
            // audit is best-effort
        }
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM appointments WHERE id=?", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(view(row));
    }
}
