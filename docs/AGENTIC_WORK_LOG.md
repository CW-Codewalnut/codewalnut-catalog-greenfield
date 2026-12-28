# Agentic engineering evidence

## Plan and acceptance criteria

Work proceeded from the API contract and A1–A10 acceptance checks:

1. Implement backend login, search, visibility, DTO boundaries, and role rules.
2. Verify backend logic with unit tests and actual Mongo query plans.
3. Implement the React experience and request lifecycle; add deterministic browser journeys.
4. Measure before/after performance, record evidence, and list anything not executed.

## Agent interactions and verification

| Task / prompt summary | Agent-assisted implementation | Independent check and evidence |
|---|---|---|
| Implement login and JWT/API DTO boundaries | Added BCrypt login checks, generic unauthorized errors, signed JWT claims, and top-level login records. | Login unit tests passed in `mvn test`; HTTP login tests were added but skipped because Testcontainers could not access Docker in this runner. |
| Implement Mongo prefix search and improve page plan | Used a literal normalized range, server-side count/pagination, deterministic sort, and compound indexes ending in `_id`. | Before: `SORT`, 15,686 documents examined for 20 rows. After restart: `LIMIT -> FETCH -> IXSCAN`, 20 keys/documents examined. Index list and 50,007 document count checked live. |
| Add UI request lifecycle and journeys | Added sign-in, role-aware controls, debounced search, pagination, abort/stale guards, and Playwright journeys. | `npm run build` passed. Playwright journeys were authored to use the local API for primary journeys, but the Playwright run was not completed; behavior is not yet E2E-verified. |
| Record performance and trade-offs | Updated performance evidence and design/acceptance documentation from observed results. | 60-request before/after benchmark ran against the same local dataset/query. Results are in `docs/PERFORMANCE.md`. |

No private chat transcripts or credentials are included here.

## Decision / trade-off log

| Decision | Alternative | Why | Risk / mitigation |
|---|---|---|---|
| Keep auth and catalog services separate, with separate Mongo databases. | Combine into one service/database. | Preserves the supplied service boundaries and minimizes unrelated architecture. | Shared signing secret is local training configuration only; real deployments need rotation and secret management. |
| Use Spring Security JWT support and BCrypt. | Custom token/password cryptography or session auth. | Standard library implementation matches the stateless bearer contract. | Verify actual filter behavior with HTTP integration tests; those tests are present but still need a Docker-capable run. |
| Use normalized name-key range search and exact count. | Raw regex, client-side filtering, or approximate count. | Literal matching avoids regex semantics and lets Mongo filter/page; exact count is required by contract. | Exact count scans matching index keys; this is measured and documented. |
| Append `_id` to each compound index. | Keep indexes without the tie-break field. | Explain showed the old indexes required a blocking sort; candidate and deployed plans support the complete order and stop at the limit. | Extra index storage/write cost; benchmark and plan evidence recorded. |
| Keep token in memory and debounce requests 300 ms. | Persistent browser storage or request per keystroke. | Matches the spec and limits stale/rapid search requests. | Refresh requires re-login; E2E execution is still pending. |

## Test and performance evidence

- `mvn test`: build succeeded; 6 unit tests passed and 8 Testcontainers HTTP/Mongo tests were skipped because Testcontainers could not detect a working Docker API in this runner.
- `npm run build`: passed with Vite 6.3.5.
- Playwright: journeys are present in `frontend/e2e/catalog.spec.js`; the requested run was not completed.
- After index deployment, catalog health returned HTTP 200. Live Mongo showed 50,007 products and the expected `_id_`, `active_nameKey_id`, and `active_category_nameKey_id` indexes.
- API benchmark, before: p50 29.90 ms, p95 40.31 ms, max 47.99 ms.
- API benchmark, after: p50 15.07 ms, p95 25.14 ms, max 28.17 ms; 60 requests, 5 warm-ups, same query and dataset.
- Post-change page explain: 20 keys and documents examined for 20 returned; no blocking sort. Exact-count explain: 15,687 keys and zero documents examined.

## Remaining verification

- Run `npm run test:e2e` from `frontend/` with the local Compose stack and Chromium available.
- Run `mvn test` with Testcontainers connected to Docker to execute the HTTP/security and real-Mongo cases rather than skip them.
- Do a final manual walkthrough and review the complete diff before submission.
