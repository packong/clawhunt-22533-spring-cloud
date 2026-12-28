# Verification status

- Compile: buggy and solution sources both compile (javac, JDK 21,
  Spring Boot 3.3.5 / Cloud 2023.0.3 jars) — see compile_exit_code=0 in
  direct-buggy.txt / direct-solution.txt.
- Direct-service dual smoke (vehicle + appointment, H2): buggy reproduces
  timezone/enum/overlap/idempotency defects; solution passes all of them.
- Full gateway V01-V08 dual run could NOT be executed in the build sandbox:
  Java outbound TCP is denied there ("Other TCP connections is turned off"),
  so gateway proxying, handover->vehicle calls and Maven Central downloads
  from Java are blocked. Run `bash verifier/run_verifier.sh buggy|solution`
  on a normal JDK 17+ machine for the full V01-V08 fail/pass evidence.

## GitHub Actions dual run (full gateway V01-V08)
`.github/workflows/dual-run.yml` runs two independent jobs on
ubuntu-latest (JDK 17 Temurin, Maven cache, Python 3.12):
- `baseline-must-fail`: `bash verifier/run_verifier.sh buggy` must build
  (build_exit_code=0), become gateway-ready, then FAIL the verifier.
- `solution-must-pass`: `bash verifier/run_verifier.sh solution` must
  PASS all V01-V08 (exit_code=0).
Both jobs upload their full verifier log as a workflow artifact.
Local equivalent on any JDK 17+ machine with Maven:
`bash verifier/run_verifier.sh buggy` (expect non-zero) and
`bash verifier/run_verifier.sh solution` (expect 0).
