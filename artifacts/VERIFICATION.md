# Verification status

- Compile: buggy and solution sources both compile (javac, JDK 21,
  Spring Boot 3.3.5 / Cloud 2023.0.3 jars) — see compile_exit_code=0 in
  direct-buggy.txt / direct-solution.txt.
- Direct-service dual smoke (vehicle + appointment, H2): buggy reproduces
  timezone/enum/overlap/idempotency defects; solution passes all of them.
- CI dual run verified green: GitHub Actions run
  https://github.com/packong/clawhunt-22533-spring-cloud/actions/runs/52297363940
  on commit e88c35d58cae093a58818b6c841c92a85b1e8737 completed/success,
  both jobs green (`baseline-must-fail` and `solution-must-pass`).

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
