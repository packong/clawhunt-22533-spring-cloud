package com.example.handover;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

@RestController
@RequestMapping("/api/handovers")
public class HandoverController {

    private final JdbcTemplate jdbc;
    private final RestClient vehicle;

    public HandoverController(JdbcTemplate jdbc, RestClient.Builder builder) {
        this.jdbc = jdbc;
        this.vehicle = builder.baseUrl("http://vehicle-service").build();
    }

    private Map<String, Object> getVehicle(long vehicleId) {
        return vehicle.get().uri("/api/vehicles/{id}", vehicleId)
                .retrieve().body(new ParameterizedTypeReference<>() {});
    }

    private void putReading(long vehicleId, long mileage, double fuel, String status) {
        vehicle.put().uri("/api/vehicles/{id}/reading", vehicleId)
                .body(Map.of("mileage", mileage, "fuel", fuel, "status", status))
                .retrieve().toBodilessEntity();
    }

    @PostMapping("/checkout")
    public ResponseEntity<?> checkout(@RequestBody Map<String, Object> req) {
        long appointmentId = ((Number) req.get("appointmentId")).longValue();
        long vehicleId = ((Number) req.get("vehicleId")).longValue();
        long mileage = ((Number) req.get("mileage")).longValue();
        double fuel = ((Number) req.get("fuel")).doubleValue();
        if (fuel < 0 || fuel > 100) {
            return ResponseEntity.status(422).body(Map.of(
                    "code", "INVALID_READING", "message", "fuel must be 0-100"));
        }
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(
                    "INSERT INTO handovers(appointment_id,vehicle_id,checkout_mileage,checkout_fuel,status) VALUES (?,?,?,?,'CHECKED_OUT')",
                    new String[] {"ID"});
            ps.setLong(1, appointmentId);
            ps.setLong(2, vehicleId);
            ps.setLong(3, mileage);
            ps.setDouble(4, fuel);
            return ps;
        }, keys);
        putReading(vehicleId, mileage, fuel, "IN_USE");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", keys.getKey().longValue());
        body.put("appointmentId", appointmentId);
        body.put("vehicleId", vehicleId);
        body.put("checkoutMileage", mileage);
        body.put("checkoutFuel", fuel);
        body.put("status", "CHECKED_OUT");
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @PostMapping("/return")
    public ResponseEntity<?> returnVehicle(@RequestBody Map<String, Object> req) {
        long appointmentId = ((Number) req.get("appointmentId")).longValue();
        long mileage = ((Number) req.get("mileage")).longValue();
        double fuel = ((Number) req.get("fuel")).doubleValue();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM handovers WHERE appointment_id=?", appointmentId);
        if (rows.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of(
                    "code", "HANDOVER_NOT_FOUND", "message", "no checkout for appointment " + appointmentId));
        }
        Map<String, Object> h = rows.get(0);
        long vehicleId = ((Number) h.get("VEHICLE_ID")).longValue();
        long checkoutMileage = ((Number) h.get("CHECKOUT_MILEAGE")).longValue();
        if (mileage < checkoutMileage || fuel < 0 || fuel > 100) {
            return ResponseEntity.status(422).body(Map.of(
                    "code", "INVALID_READING",
                    "message", "return mileage must be >= checkout mileage and fuel 0-100"));
        }
        putReading(vehicleId, mileage, fuel, "AVAILABLE");
        jdbc.update("UPDATE handovers SET return_mileage=?, return_fuel=?, status='RETURNED' WHERE appointment_id=?",
                mileage, fuel, appointmentId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appointmentId", appointmentId);
        body.put("vehicleId", vehicleId);
        body.put("returnMileage", mileage);
        body.put("returnFuel", fuel);
        body.put("drivenKm", mileage - checkoutMileage);
        body.put("status", "RETURNED");
        body.put("vehicle", getVehicle(vehicleId));
        return ResponseEntity.ok(body);
    }
}
