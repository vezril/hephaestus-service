package me.cference.hephaestus.http

import org.apache.pekko.http.scaladsl.model.{
  ContentType,
  ContentTypes,
  HttpCharsets,
  HttpEntity,
  MediaType,
  StatusCodes
}
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.server.Route

import scala.io.Source
import scala.util.Using

/**
 * The self-documenting API surface (service-docs spec): `GET /openapi.yaml` serves the
 * hand-authored OpenAPI 3 document from classpath resources (the single source of truth — it ships
 * inside the artifact, so the running build always describes itself), and `GET /docs` serves a
 * minimal Swagger UI page rendering it. Mirrors artemis-service's precedent.
 *
 * Neither route is gated on readiness: documentation is most useful exactly when `/health` reports
 * `DOWN`, so both answer `200` regardless of probe state.
 *
 * The UI page loads swagger-ui from the unpkg CDN — a deliberate trade-off: the spec itself is
 * fully self-hosted (curl-able, importable offline), while the interactive viewer needs the
 * VIEWER's browser to reach the CDN once (cached thereafter); the pod needs no egress. Vendoring
 * the ~1.5MB UI bundle into the image is not worth it for a LAN console.
 *
 * The spec is read once at wiring time (it is a build-time resource — a missing resource fails
 * fast).
 */
final class DocsRoutes(spec: String):

  /**
   * `application/yaml` (RFC 9512), not `text/yaml`: the registered type for a YAML document.
   */
  private val yamlType: ContentType.WithFixedCharset =
    MediaType.applicationWithFixedCharset("yaml", HttpCharsets.`UTF-8`).toContentType

  def routes: Route =
    concat(
      (path("openapi.yaml") & get) {
        complete(HttpEntity(yamlType, spec))
      },
      (path("docs") & get) {
        complete(
          StatusCodes.OK,
          HttpEntity(ContentTypes.`text/html(UTF-8)`, DocsRoutes.SwaggerHtml)
        )
      }
    )

object DocsRoutes:

  /** Load the spec from classpath resources; a missing resource is a fail-fast at wiring time. */
  def fromResources(): DocsRoutes =
    val spec = Using.resource(Source.fromResource("openapi.yaml"))(_.mkString)
    new DocsRoutes(spec)

  /**
   * A minimal Swagger UI host page. The spec URL is RELATIVE, so it always resolves against THIS
   * service — `/docs` → `/openapi.yaml` when served direct, and `<prefix>/docs` →
   * `<prefix>/openapi.yaml` behind a reverse-proxy path prefix (as a UI BFF would mount it).
   */
  private[http] val SwaggerHtml: String =
    """<!DOCTYPE html>
      |<html lang="en">
      |<head>
      |  <meta charset="utf-8"/>
      |  <meta name="viewport" content="width=device-width, initial-scale=1"/>
      |  <title>Hephaestus API docs</title>
      |  <link rel="stylesheet" href="https://unpkg.com/swagger-ui-dist@5/swagger-ui.css"/>
      |</head>
      |<body>
      |<div id="swagger-ui"></div>
      |<script src="https://unpkg.com/swagger-ui-dist@5/swagger-ui-bundle.js"></script>
      |<script>
      |  window.ui = SwaggerUIBundle({
      |    url: "openapi.yaml",
      |    dom_id: "#swagger-ui",
      |    deepLinking: true,
      |    defaultModelsExpandDepth: 1
      |  });
      |</script>
      |</body>
      |</html>
      |""".stripMargin
