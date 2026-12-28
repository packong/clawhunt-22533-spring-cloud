package com.example.audit;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/audit")
public class AuditController {
    static final List<Map<String,Object>> EVENTS = new CopyOnWriteArrayList<>();
    @PostMapping("/events")
    public Map<String,Object> record(@RequestBody Map<String,Object> event) {
        EVENTS.add(event); return Map.of("recorded", true, "total", EVENTS.size());
    }
    @GetMapping("/events")
    public List<Map<String,Object>> list() { return EVENTS; }
}
