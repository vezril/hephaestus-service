# Tasks — add-service-docs

Server-only; no `core` changes. The server compiles in CI only (no local read:packages
token), so CI is the execution gate — but the OpenAPI document itself is a static file and
MUST be validated locally before it ships.

Read first: artemis-service's `http/DocsRoutes.scala` and
`server/src/main/resources/openapi.yaml` — the fleet precedent. Mirror its shape.
Ground every documented field in real code, never in memory.

## 1. The specification

- [x] 1.1 Write `server/src/main/resources/openapi.yaml` (OpenAPI 3.0.3). **Every field must
      be verified against the source**, not recalled: `/health` returns
      `{"status","service","version"}` (`200` UP / `503` DOWN, both with a body);
      `/metrics` returns `text/plain; version=0.0.4`.
- [x] 1.2 Document the async interface as component schemas + prose: `ProcessMediaJob`
      (consumed from the ingest and reprocess lanes), `MediaProcessed` and `MediaFailed`
      (published). Take field names from the Lexicon proto
      (`the-lexicon/messages/src/main/protobuf/codex/messages/v1/media.proto`) — these are
      protobuf canonical JSON on the wire, so use the JSON field names it actually emits.
- [x] 1.3 Document upstream dependencies (Apollo gRPC `ObjectApi`, HermesMQ REST pull/ack)
      and the content-addressed layout (`derivatives/<md5[0:2]>/<md5>/<name>`), plus the
      failure semantics: terminal ⇒ `MediaFailed`, retriable ⇒ left unacked, never published.
- [x] 1.4 **Validate the YAML parses and is a well-formed OpenAPI 3.0 document** locally
      (any offline validator; do not merely eyeball it).

## 2. Serving it

- [x] 2.1 **Red**: route tests — `GET /openapi.yaml` returns 200 `application/yaml` and the
      body parses as YAML naming this service; `GET /docs` returns 200 `text/html`
      referencing `/openapi.yaml`; **both answer while readiness is withdrawn**.
- [x] 2.2 **Green**: `http/DocsRoutes.scala` serving the resource and the HTML page
      (swagger-ui from the unpkg CDN, per artemis). The page must load the spec from **this
      service's own path**, not a hardcoded external URL.
- [x] 2.3 Compose the docs routes into the HTTP server alongside health/metrics, ensuring an
      unknown path still 404s and the routes are NOT gated on readiness.

## 3. Verify

- [x] 3.1 `sbt scalafmtCheckAll` + `core/test` locally; full suite green in CI.
- [x] 3.2 Confirm the spec is on the classpath of the built artifact (it must ship in the
      image, not just exist in the repo).
