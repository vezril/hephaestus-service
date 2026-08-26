# Change: add-service-docs

> A self-documenting API surface: `GET /openapi.yaml` and a browsable `GET /docs`
> (Swagger UI), mirroring artemis-service.

## Why

Hephaestus has no published interface description. Anyone integrating with it — or
debugging it at 3am — has to read Scala to learn what it consumes, what it emits, and
what its HTTP surface answers. artemis-service already solved this for the
constellation (`GET /openapi.yaml` + `GET /docs`); this brings Hephaestus in line.

**The honest scope matters here.** Hephaestus is a *worker*, not a REST service: its
HTTP surface is exactly two endpoints (`/health`, `/metrics`). Documenting only those
would be technically complete and practically useless, because the interface that
actually matters is **asynchronous** — the job it consumes and the results it emits.
So the spec documents both:

- the **HTTP surface** as real OpenAPI operations, and
- the **message contracts** (`ProcessMediaJob` in, `MediaProcessed`/`MediaFailed` out)
  as browsable component schemas plus prose, since OpenAPI has no native way to express
  a queue-driven interface.

It also records the **outbound** dependencies (Apollo gRPC, HermesMQ REST) and the
content-addressed storage layout, because "what this service does to your data" is part
of its contract even though no HTTP call expresses it.

## What Changes

- **service-docs** (new): the service serves its own hand-written OpenAPI 3.0 spec at
  `GET /openapi.yaml` and a Swagger UI page at `GET /docs`. The spec covers the HTTP
  surface, the async message contracts in both directions, the upstream dependencies,
  and the derivative storage layout. Readiness is unaffected — docs routes answer
  regardless of probe state, so they remain reachable while the worker is `DOWN`.

## Impact

- Affected specs: `service-docs` is **ADDED**.
- Affected code: new `server/src/main/resources/openapi.yaml`; new
  `http/DocsRoutes.scala`; route composition in `Main`/`HttpServer`; route tests.
- Swagger UI is loaded from the unpkg CDN (artemis's precedent). The **viewer's browser**
  fetches it, not the pod — so the cluster needs no internet egress, but a viewer without
  internet sees an unstyled page. The raw spec at `/openapi.yaml` is always self-contained.
- Out of scope: generating the spec from code (hand-written is deliberate — the async
  contracts have no HTTP handlers to generate from); AsyncAPI; proxying `/docs` through
  the hephaestus-ui BFF (a follow-up if wanted, as artemis does).
