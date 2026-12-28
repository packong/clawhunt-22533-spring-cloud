# 4S test-drive benchmark (Spring Cloud, cross-client)

Five processes: gateway :18080, appointment-service :18081,
vehicle-service :18082, handover-service :18083, audit-service :18084.
JDK 17, Spring Boot 3.3.5, Spring Cloud 2023.0.3, H2 in-memory,
static simple discovery — no external services. Price: US$52 fixed.

## Build and run

```bash
mvn -DskipTests package
java -jar appointment-service/target/appointment-service-1.0.0.jar
java -jar vehicle-service/target/vehicle-service-1.0.0.jar
java -jar handover-service/target/handover-service-1.0.0.jar
java -jar audit-service/target/audit-service-1.0.0.jar
java -jar gateway/target/gateway-1.0.0.jar
curl -s -H 'Authorization: Bearer desktop-token' -H 'X-Client-Type: DESKTOP' \
  http://localhost:18080/api/vehicles
```

## Verify (V01-V08, incl. negative samples)

```bash
bash verifier/run_verifier.sh buggy     # initial workspace: FAIL
bash verifier/run_verifier.sh solution  # overlay solution/: PASS
```

CI: `.github/workflows/dual-run.yml` runs both modes on GitHub Actions
(baseline must FAIL, solution must PASS) and uploads the verifier logs.

Raw outputs in `artifacts/`. Contract in `CONTRACT.md`, task in `TASK.md`,
complete reference files in `solution/`, provenance in `SOURCE_AND_LICENCE.md`.
