package app.api

import app.models.CountryDto
import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

class HttpSpec extends AnyFunSpec with Matchers {

  describe("Http.query") {
    it("returns an empty string when all params are absent or empty") {
      Http.query("name" -> None, "page" -> Some("")) shouldBe ""
    }

    it("builds a query string from present, non-empty params") {
      Http.query("name" -> Some("Madrid"), "page" -> Some("1")) shouldBe "?name=Madrid&page=1"
    }

    it("drops absent params but keeps present ones") {
      Http.query("name" -> None, "page" -> Some("2")) shouldBe "?page=2"
    }

    it("URL-encodes special characters") {
      Http.query("q" -> Some("São Paulo")) shouldBe "?q=S%C3%A3o%20Paulo"
    }
  }

  describe("Http.path") {
    it("encodes each segment, so a typed code can't change the request") {
      val cases = List(
        "EC-MIG" -> "/base/EC-MIG",
        "A/B" -> "/base/A%2FB",
        "ES?x=1" -> "/base/ES%3Fx%3D1",
        "ES#top" -> "/base/ES%23top",
        "." -> "/base/%252E",
        ".." -> "/base/%252E%252E"
      )
      cases.foreach {
        case (segment, expected) =>
          withClue(segment)(Http.path("/base", segment) shouldBe expected)
      }
    }

    it("joins several segments in order") {
      Http.path("/api/v1/routes", "MAD", "TFN", "airlines") shouldBe "/api/v1/routes/MAD/TFN/airlines"
    }
  }

  describe("Http.paged") {
    it("appends page and the default page size after the other params") {
      Http.paged(2, "name" -> Some("Spain"), "q" -> None) shouldBe
        s"?name=Spain&page=2&pageSize=${Http.defaultPageSize}"
    }
  }

  describe("Http.decode") {
    it("fails with a DecodingError on a body that doesn't match the type") {
      List("""{"unexpected": true}""", "<html>", "").foreach { body =>
        val result = Http.decode[CountryDto](body).value
        withClue(body)(result.flatMap(_.failed.toOption) match {
          case Some(_: Http.DecodingError) => succeed
          case other => fail(s"Expected a DecodingError, got $other")
        })
      }
    }
  }

  describe("Http.failureOf") {
    it("takes a gateway error as an unreachable backend, with sample data") {
      List(502, 503, 504).foreach { status =>
        val failure = Http.failureOf(status, "")
        withClue(status) {
          failure shouldBe Http.Unreachable(status)
          failure.getMessage shouldBe Http.unreachableMessage
          Http.loadFailure(failure) shouldBe Http.LoadFailure(Http.backendUnreachableMessage, useSampleData = true)
        }
      }
    }

    it("takes any other status as the backend's answer, with its message when it sends one") {
      val cases = List(
        (404, """{"message": "Country not found: AA"}""", "Country not found: AA"),
        (400, "Invalid value for: path parameter code", "Invalid value for: path parameter code"),
        (500, "", "Error HTTP 500")
      )
      cases.foreach {
        case (status, body, message) =>
          withClue(status)(Http.failureOf(status, body) shouldBe Http.ApiError(status, message))
      }
    }
  }

  describe("Http.loadFailure") {
    it("surfaces the backend's own message verbatim for an ApiError, and skips the sample-data fallback") {
      val failure = Http.loadFailure(Http.ApiError(404, "Country not found: AA"))
      failure.message shouldBe "Country not found: AA"
      failure.useSampleData shouldBe false
    }

    it("reports a response it can't read as such, without sample data") {
      val failure = Http.loadFailure(Http.DecodingError(new RuntimeException("missing key")))
      failure.message shouldBe "The backend sent a response this app can't read."
      failure.useSampleData shouldBe false
    }

    it("falls back to the generic unreachable message and sample data for a true network failure") {
      val failure = Http.loadFailure(new RuntimeException("network down"))
      failure.message shouldBe Http.backendUnreachableMessage
      failure.useSampleData shouldBe true
    }
  }
}
