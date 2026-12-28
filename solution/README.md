# Reference solution — root causes and fixes

Complete changed files in this tree (same paths as workspace):
`gateway/.../GatewayConfig.java`,
`appointment-service/.../AppointmentController.java`,
`handover-service/.../HandoverController.java`.

1. **Timezone** — buggy code parsed `OffsetDateTime.toLocalDateTime()`,
   discarding the offset, so cross-timezone windows compared wrongly.
   Fix: store/compare `Instant`, respond in UTC (`Z`).
2. **Enum** — `clientType` was stored raw; `mobile` stayed lowercase and
   `TABLET` was accepted. Fix: parse a `ClientType` enum case-insensitively,
   store canonical uppercase, reject unknown values with 422.
3. **Overlap miss** — only an identical start time clashed. Fix: interval
   overlap `start < otherEnd && otherStart < end` against every CONFIRMED
   booking of the vehicle (adjacent windows still allowed).
4. **No idempotency** — offline mobile retries created duplicates.
   Fix: look up `Idempotency-Key` first; a retry returns the original
   appointment with 200 and creates nothing. Concurrency: `create` is
   `synchronized` (single instance serializes creates), a blank key is
   normalized to `null`, `idempotency_key` has a `UNIQUE` constraint, and
   on `DuplicateKeyException` the existing appointment is re-queried by key
   and returned with 200 and the same id.
5. **Rollback returned 200** — return updated the vehicle before validating,
   then masked the failure as 200 `ROLLED_BACK` with polluted mileage.
   Fix: validate mileage/fuel before any mutation; invalid returns are 422
   and the vehicle readback is unchanged.
6. **Gateway did not verify tokens** — every `/api/**` route was open.
   Fix: a `GlobalFilter` requires `Bearer desktop-token`/`mobile-token`
   matching `X-Client-Type`, otherwise 401 `UNAUTHORIZED` JSON.
