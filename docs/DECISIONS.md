# Design decisions

## Architecture and request flow

```text
React + Bootstrap
  ├─ POST /api/auth/login ──> auth-service ──> auth.users
  └─ Bearer JWT /api/products ──> catalog-service ──> catalog.products
                 Vite proxies local /api routes to the two services
```

The auth and catalog Spring Boot modules remain independently runnable and own
separate MongoDB databases. Controllers map HTTP input/output; services enforce
search and visibility behavior. No gateway, shared database, distributed
transaction, or production deployment infrastructure is needed for this lab.

## Authentication and authorization

- Login validates nonblank credentials and checks BCrypt hashes with Spring
  Security's `PasswordEncoder`. Unknown users and incorrect passwords share a
  generic 401 response.
- The server uses Spring Security's JWT encoder (HS256) to issue a short-lived
  token with subject, issuer, expiry, and a roles array. Passwords and hashes
  are not copied into claims or the login response.
- The catalog service is a stateless resource server. Its decoder verifies the
  signature, issuer, and timestamp; its authority converter maps `roles` claims
  to Spring roles. Search accepts VIEWER/ADMIN; visibility PATCH requires ADMIN.
- The signing secret and seeded demo accounts are local training configuration,
  not production credential management.

## API DTOs and data boundary

Mongo documents (`UserAccount` and `Product`) remain persistence models.
Dedicated request/response records keep persistence-only fields such as
`passwordHash`, `nameKey`, and `active` out of public search/login responses.
`CatalogProductView` is separate from the `SearchResponse` pagination envelope;
nesting the view record would be equivalent at runtime but less reusable.

## Search, pagination, and indexes

- Query text is trimmed and normalized with `Locale.ROOT`. Literal prefix
  matching uses a lower/upper range on seeded `nameKey`; raw input is never
  converted to a regex.
- MongoDB applies active/category/query filters, deterministic
  `nameKey`/`_id` sorting, skip, and limit. A separate exact count supplies
  pagination totals. The response is projected to public fields.
- The indexes match both query shapes and the complete sort:
  `{active:1,nameKey:1,_id:1}` and
  `{active:1,category:1,nameKey:1,_id:1}`. Startup creates these and removes
  the two superseded compound indexes.
- Explain results show the page query can stop after its 20-row limit without a
  blocking sort. Exact counts still scan the matching index range. Offset
  pagination remains capped by the API; cursor pagination is deferred because
  it would alter the contract.

## Frontend state and request lifecycle

- The access token stays in React memory; refresh requires signing in again.
- Name input is debounced by 300 ms. Query/category changes reset pagination.
  Active search requests are aborted and request IDs prevent late responses
  from replacing newer data or loading state.
- Pagination is server-side, prices are formatted from integer cents, and
  hide controls render only for the role returned by the server.
- 401 clears the session; 403, network failures, and other non-success responses
  are surfaced to the user. The UI does not fetch the catalog in full.

## Testing approach

- Unit tests cover login decisions, search validation/projection, and pure
  service behavior.
- HTTP/Mongo integration tests use MockMvc with the real security filter chain
  and disposable MongoDB 7.0 Testcontainers. Fixtures are cleared/reseeded per
  test. The tests skip if Testcontainers cannot detect Docker.
- Playwright covers local-stack sign-in/search/filter/paging, invalid
  credentials, role-based hide/restore, debounce/stale response handling, and
  session clearing on 401. The race/401 cases route selected requests to
  deterministic delayed/error responses.

## Known gaps and production considerations

The Docker-backed HTTP/Mongo integration suite and Playwright suite still need
to be run in an environment where the test runner can access Docker and a
Chromium installation. Current benchmark evidence is sequential, not a
concurrency test. A production deployment would additionally need TLS, secret
rotation, MongoDB authentication, an external identity provider, rate limiting,
and production-grade observability; those are outside this assignment's scope.
