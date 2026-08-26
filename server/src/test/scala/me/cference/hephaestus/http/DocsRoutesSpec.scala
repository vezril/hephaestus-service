package me.cference.hephaestus.http

import org.apache.pekko.http.scaladsl.model.StatusCodes
import org.apache.pekko.http.scaladsl.server.Directives.*
import org.apache.pekko.http.scaladsl.server.Route
import org.apache.pekko.http.scaladsl.testkit.ScalatestRouteTest
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.yaml.snakeyaml.Yaml

import scala.jdk.CollectionConverters.*

/**
 * Route tests for the self-documenting surface (service-docs spec). The spec is served verbatim
 * from classpath resources, so these assertions also guard the shipped document: it must actually
 * parse as YAML, be an OpenAPI 3.0 document naming this service, and carry both the HTTP operations
 * and the async message schemas that are the real interface.
 *
 * Crucially, neither route is gated on readiness — docs must answer while `/health` says `DOWN`.
 */
final class DocsRoutesSpec extends AnyFunSuite with Matchers with ScalatestRouteTest:

  private val routes = DocsRoutes.fromResources().routes

  /** The composition `Main` performs, with readiness withdrawn. */
  private val notReadyRoutes: Route =
    HealthRoutes("1.2.3-test", () => false) ~ routes

  private def parsed(body: String): Map[String, Any] = asMap(new Yaml().load[Object](body))

  private def asMap(value: Any): Map[String, Any] =
    value match
      case m: java.util.Map[?, ?] =>
        m.asInstanceOf[java.util.Map[Any, Any]].asScala.map((k, v) => (String.valueOf(k), v)).toMap
      case other => fail(s"expected a YAML mapping, got: $other")

  test("GET /openapi.yaml serves the spec as application/yaml") {
    Get("/openapi.yaml") ~> routes ~> check {
      status shouldBe StatusCodes.OK
      contentType.mediaType.value shouldBe "application/yaml"
      responseAs[String] should not be empty
    }
  }

  test("the served body parses as YAML and is an OpenAPI 3.0 document naming this service") {
    Get("/openapi.yaml") ~> routes ~> check {
      val doc = parsed(responseAs[String])
      doc("openapi").toString should startWith("3.0")

      val info = asMap(doc("info"))
      info("title").toString should include("Hephaestus")
      info("version").toString should not be empty
    }
  }

  test("the spec documents the HTTP surface and the async message contracts") {
    Get("/openapi.yaml") ~> routes ~> check {
      val doc = parsed(responseAs[String])

      // The HTTP surface of record — a drifted resource fails loudly here.
      val paths = asMap(doc("paths")).keySet
      paths should contain allOf ("/health", "/metrics", "/openapi.yaml", "/docs")

      // /health must document BOTH statuses; the 503 carries the same body shape.
      val healthResponses = asMap(asMap(asMap(doc("paths"))("/health"))("get"))("responses")
      asMap(healthResponses).keySet.map(_.toString) should contain allOf ("200", "503")

      // Hephaestus is queue-driven: the async contracts are the interface that matters.
      val schemas = asMap(asMap(doc("components"))("schemas")).keySet
      schemas should contain allOf (
        "ProcessMediaJob",
        "MediaProcessed",
        "MediaFailed",
        "MediaMetadata",
        "Derivative",
        "ObjectRef",
        "JobError"
      )
    }
  }

  test("GET /docs serves an HTML page loading this service's own spec") {
    Get("/docs") ~> routes ~> check {
      status shouldBe StatusCodes.OK
      contentType.mediaType.value shouldBe "text/html"
      val body = responseAs[String]
      body should include("swagger-ui")
      // Relative, so it resolves to THIS service's /openapi.yaml (direct or behind a path prefix)
      // rather than a copy pinned elsewhere.
      body should include("""url: "openapi.yaml"""")
    }
  }

  test("both docs routes answer 200 while readiness is withdrawn (/health is 503)") {
    Get("/health") ~> notReadyRoutes ~> check {
      status shouldBe StatusCodes.ServiceUnavailable
    }
    Get("/openapi.yaml") ~> notReadyRoutes ~> check {
      status shouldBe StatusCodes.OK
      responseAs[String] should include("openapi: 3.0")
    }
    Get("/docs") ~> notReadyRoutes ~> check {
      status shouldBe StatusCodes.OK
      responseAs[String] should include("swagger-ui")
    }
  }

  test("an unknown path still 404s through the sealed route") {
    Get("/nope") ~> Route.seal(notReadyRoutes) ~> check {
      status shouldBe StatusCodes.NotFound
    }
  }
