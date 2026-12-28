# Acceptance coverage map

Status meanings: **Verified** means run against the stated local environment;
**Implemented, run pending** means code/tests exist but the relevant test was not
executed here; **Partial** means only some expected evidence is verified.

| ID | Requirement | Implementation / test evidence | Status |
|---|---|---|---|
| A1 | Viewer login succeeds; wrong password and unknown user both return 401. | `LoginController`, `LoginControllerTest`, and `LoginHttpIntegrationTest`. Unit tests passed; the HTTP test uses Testcontainers. | Partial — unit behavior passed; HTTP test run pending. |
| A2 | Missing/invalid/expired token returns 401; viewer PATCH is 403; admin hide/unhide is 204; unknown ID is 404. | `SecurityConfig`, `CatalogHttpIntegrationTest` signed-token and visibility cases. | Implemented, run pending — Testcontainers skipped in this runner. |
| A3 | Trimmed `alpha` + TOOLS returns FIX-001/002/003 in deterministic order and excludes hidden FIX-004. | `CatalogService` and `CatalogHttpIntegrationTest.searchesLiteralPrefixesAndReturnsDeterministicServerPages`. | Implemented, run pending — integration test skipped. |
| A4 | `A+B` matches only FIX-005; `.*` is treated literally. | `CatalogHttpIntegrationTest.searchesLiteralPrefixesAndReturnsDeterministicServerPages`. | Implemented, run pending — integration test skipped. |
| A5 | `alpha` + OFFICE returns FIX-007; invalid category returns 400. | `CatalogServiceTest` validation and `CatalogHttpIntegrationTest.appliesDefaultsCategoryValidationAndPaginationValidation`. | Partial — service validation unit test passed; HTTP/Mongo test skipped. |
| A6 | Size-2 pages have expected IDs, total 3/pages 2; out-of-range valid page is empty with total unchanged. | `CatalogHttpIntegrationTest.searchesLiteralPrefixesAndReturnsDeterministicServerPages`. | Implemented, run pending — integration test skipped. |
| A7 | Invalid page/size/query inputs return 400; zero results have total 0/pages 0. | `CatalogServiceTest` covers limits; HTTP/Mongo integration test covers invalid inputs and empty results. | Partial — unit validation passed; broader HTTP test skipped. |
| A8 | 50,007 rows; Mongo filtering, sort, bounded page, and performance evidence; no application-side full-catalog materialization. | Live `listIndexes`/`explain`, `CatalogService`, and benchmark results in `PERFORMANCE.md`. | Verified — data count 50,007; first-page plan examined 20 keys/documents for 20 rows, with no blocking sort. |
| A9 | Login/search/paging, invalid credentials/failure, debounce/latest response, query/category reset. | `frontend/src/App.jsx`; local-stack Playwright journeys in `frontend/e2e/catalog.spec.js`. Frontend production build passed. | Partial — build verified; Playwright run pending. |
| A10 | Admin can hide in UI; viewer has no Hide control; hide affects searches; 401 clears auth; failures visible. | UI role/session handling in `App.jsx`, Playwright admin/viewer and 401 cases, `CatalogHttpIntegrationTest` hide/unhide case. | Partial — implementation and tests exist; Playwright and Testcontainers runs pending. |

## Test execution notes

- `mvn test`: build succeeded; 6 unit tests passed. Eight Testcontainers tests
  were skipped because the Maven runner could not detect a working Docker API.
- `npm run build`: passed.
- `npm run test:e2e`: not run in this session. The suite is configured to start
  or reuse Vite and uses the local API for primary journeys; delayed-response
  and forced-401 cases use Playwright route interception.
- The admin Playwright journey restores FIX-001 visibility in a `finally`
  block; Mongo integration tests use disposable Testcontainers databases.
