# Production Guardrails and Future Hardening

## Scope

This project is a local training assignment. Its demo accounts, Compose signing
secret, unauthenticated MongoDB, and localhost-oriented setup are not production
controls. Do not deploy the supplied Compose configuration as-is.

The goal of this document is to describe a safe path from the assignment
implementation to a production deployment without expanding the assignment
scope.

## Current behavior and caveats

- Auth and catalog are separate Spring Boot services with separate Mongo
  databases.
- Login verifies BCrypt hashes and issues a 30-minute signed JWT.
- The catalog service validates JWT signature, issuer, expiration, and roles.
- Search and visibility rules are enforced server-side; UI role checks are
  presentation only.
- Browser access tokens are held in memory and cleared on sign-out or API 401.
- The training Compose configuration uses a known local-only JWT secret and
  MongoDB without access control. Seeded demo accounts are for this exercise.
- The current benchmark is sequential and local; it is not a concurrency or
  production-capacity test.
- Integration and browser test results must be reported accurately. Skipped or
  unrun tests are not passing evidence.

## Before any production deployment

### 1. Secrets and demo accounts

- Replace Compose's default JWT secret with a managed secret from the deployment
  platform or a secrets manager.
- Make the production application fail startup if a required secret is missing,
  weak, or equal to a known training/default value.
- Never commit secrets, credentials, JWTs, password hashes, or secret-bearing
  environment files.
- Enable the seeded `viewer` and `admin` accounts only in a local/demo profile.
  Production users should be provisioned through the approved identity system.
- Rotate secrets and document an incident process for suspected exposure.

### 2. JWT signing and validation

The current HMAC setup shares the signing secret between issuer and verifier.
For production, consider asymmetric signing:

1. Auth service signs tokens with a protected private key.
2. Catalog service receives only the corresponding public key(s).
3. Add a key identifier (`kid`) and support controlled key rotation.
4. Validate signature, issuer, expiry, and an intended audience.
5. Keep short token lifetimes; define how key compromise and rotation invalidate
   or age out existing tokens.

Use Spring Security/Nimbus JWT support; do not implement signing or token
cryptography manually. Test valid, malformed, tampered, expired, wrong-issuer,
wrong-audience, and rotated-key tokens through the real security filter chain.

### 3. MongoDB

- Enable MongoDB authentication and TLS for production connections.
- Restrict database network access; do not publish MongoDB ports publicly.
- Give auth and catalog services separate least-privilege database users for
  their own databases.
- Store database credentials in the deployment secret manager.
- Set and test connection-pool limits, timeouts, and health/readiness behavior.
- Back up data and document restore procedures.
- Review indexes against real query plans and write volume. Compound indexes
  improve reads but consume storage and add write-maintenance cost.

### 4. Transport and browser security

- Terminate HTTPS at the approved ingress/reverse proxy and enforce HTTPS.
- Configure CORS to allow only the production UI origins if UI and APIs are on
  different origins. Do not use wildcard origins with credentials.
- Keep server-side authorization authoritative regardless of UI state.
- Apply an appropriate Content Security Policy and standard security headers.
- The current in-memory token approach avoids persistent browser storage, but
  JavaScript can still access the token. Prevent XSS with safe rendering,
  dependency hygiene, and CSP. An HttpOnly-cookie design is an alternative but
  changes the auth architecture and requires deliberate CSRF defenses.

### 5. Abuse prevention and error handling

- Add rate limits for login and other abuse-sensitive endpoints at the
  application or ingress layer.
- Keep unknown-user and incorrect-password responses generic. Avoid logging
  passwords, password hashes, bearer tokens, or full authorization headers.
- Define structured, stable client error responses without leaking stack traces,
  database details, or secrets.
- Consider a dummy BCrypt verification for unknown usernames if timing
  differences become a relevant threat; benchmark its CPU cost and rate-limit
  login attempts.
- Decide and test strict JSON coercion behavior for visibility updates so
  malformed or wrong-type `active` values are rejected consistently.

### 6. Observability and operations

- Add metrics for request latency/status, authentication failures, database
  pool health, and Mongo query behavior.
- Do not use usernames, tokens, or raw user queries as metric labels.
- Use readiness checks for dependencies and a separate liveness check for
  process health.
- Define alerts and operational ownership; avoid logging sensitive request
  bodies.
- Set resource limits and test graceful shutdown, deployment restart, and
  database outage behavior.

## Performance guardrails

- Retain exact count only while required by the product/API contract; it scans
  the matching index range even when the page itself reads few rows.
- Offset pagination becomes more expensive on deep pages. The current API
  bounds page numbers; consider cursor/keyset pagination only as a deliberate
  API change.
- Run explain plans and representative benchmarks against the actual data
  distribution. Re-run after index, schema, or database changes.
- The existing 60-request benchmark is sequential. Use a separate controlled
  concurrency/load test before making capacity claims.
- Record machine/runtime/database versions, seed size, warm-up, run count,
  latency percentiles, errors, and query plan. Never fabricate results.

## CI and release gates

Before a release, automate:

- Maven unit and HTTP/security integration tests.
- Mongo-backed tests against an isolated disposable database.
- Frontend production build and Playwright journeys.
- Static analysis and dependency/vulnerability scanning.
- A check that no secrets, tokens, generated build outputs, or unintended data
  are included in the repository.
- Review of test skips; a skipped suite must be reported as skipped, not passed.

## Out of scope for this assignment

TLS deployment, managed identity, production secret rotation, MongoDB access
control, rate limiting, production monitoring, and concurrent capacity testing
are future production work. Do not weaken the assignment's acceptance criteria
to simulate these controls.