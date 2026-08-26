# service-docs — Spec Delta

## ADDED Requirements

### Requirement: The service serves its own OpenAPI specification

Hephaestus SHALL serve a hand-written OpenAPI 3.0 document at `GET /openapi.yaml`
(content type `application/yaml`), describing its HTTP surface, the asynchronous message
contracts it consumes and produces, and its upstream dependencies. The document SHALL be
served from the deployed artifact, so the running build always describes itself.

#### Scenario: The spec is fetchable
- **Given** the service is running
- **When** a client sends `GET /openapi.yaml`
- **Then** the response is `200` with a YAML OpenAPI 3.0 document naming this service

#### Scenario: Edge case — the spec is reachable while not ready
- **Given** readiness has been withdrawn (a missing media tool, or shutdown in progress)
- **When** a client sends `GET /openapi.yaml`
- **Then** it still returns `200` — documentation is not gated on readiness, so it can be
  read precisely when the service is unhealthy

### Requirement: A browsable documentation page

Hephaestus SHALL serve a human-readable API page at `GET /docs` (content type `text/html`)
that renders the served specification.

#### Scenario: The docs page renders the served spec
- **Given** the service is running
- **When** an operator opens `GET /docs` in a browser
- **Then** an HTML page is returned that loads and renders `/openapi.yaml` from this same
  service (not a copy pinned elsewhere)

### Requirement: The specification documents the asynchronous interface

Because Hephaestus is queue-driven, its published specification SHALL document the
message contracts in both directions — the `ProcessMediaJob` it consumes from the ingest
and reprocess lanes, and the `MediaProcessed` / `MediaFailed` it publishes — including
which topic each flows over, and SHALL record the content-addressed derivative layout it
writes to Apollo. HTTP operations alone SHALL NOT be treated as a complete description of
the service.

#### Scenario: An integrator can learn the job contract without reading Scala
- **Given** the served specification
- **When** it is read
- **Then** it describes `ProcessMediaJob`'s fields, the lanes it arrives on, and the
  success and failure results with their topics

#### Scenario: Failure semantics are documented
- **Given** the served specification
- **When** the failure result is read
- **Then** it states that `MediaFailed` carries a `retriable` flag, and that a retriable
  outcome is left unacknowledged for redelivery rather than published as a failure
