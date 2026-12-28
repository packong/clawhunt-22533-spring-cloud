package com.example.vehicle;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {
    private final JdbcTemplate jdbc;
    public VehicleController(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private Map<String,Object> view(Map<String,Object> r) {
        Map<String,Object> b = new LinkedHashMap<>();
        b.put("id", ((Number) r.get("ID")).longValue());
        b.put("plate", r.get("PLATE")); b.put("model", r.get("MODEL"));
        b.put("mileage", ((Number) r.get("MILEAGE")).longValue());
        b.put("fuel", ((Number) r.get("FUEL")).doubleValue());
        b.put("status", r.get("STATUS"));
        return b;
    }
    @GetMapping
    public List<Map<String,Object>> list() {
        return jdbc.queryForList("SELECT * FROM vehicles ORDER BY id").stream().map(this::view).toList();
    }
    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable("id") long id) {
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT * FROM vehicles WHERE id=?", id);
        if (rows.isEmpty()) return ResponseEntity.status(404).body(Map.of("code","VEHICLE_NOT_FOUND","message","vehicle "+id+" not found"));
        return ResponseEntity.ok(view(rows.get(0)));
    }
    @PutMapping("/{id}/reading")
    public ResponseEntity<?> reading(@PathVariable("id") long id, @RequestBody Map<String,Object> req) {
        int n = jdbc.update("UPDATE vehicles SET mileage=?, fuel=?, status=? WHERE id=?",
            ((Number) req.get("mileage")).longValue(),
            ((Number) req.get("fuel")).doubleValue(),
            String.valueOf(req.getOrDefault("status","AVAILABLE")), id);
        if (n == 0) return ResponseEntity.status(404).body(Map.of("code","VEHICLE_NOT_FOUND","message","vehicle "+id+" not found"));
        return get(id);
    }
}
