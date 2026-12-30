package app.api

import app.testkit.FakeBackend
import app.testkit.PageSpec

import scala.concurrent.Future
import scala.concurrent.Promise

class HttpAuthSpec extends PageSpec {

  private final class FakeAuth(var token: Option[String]) extends Http.Auth {
    var unauthorizedCalls = 0
    def onUnauthorized(): Unit = unauthorizedCalls += 1
  }

  override protected def afterEach(): Unit = {
    Http.install(Http.Auth.anonymous)
    super.afterEach()
  }

  it("ends the session on a 401 for the current token") {
    val auth = FakeAuth(Some("current"))
    Http.install(auth)
    val backend = FakeBackend.install(_ => Future.successful(401 -> ""))

    Http.get("/api/v1/countries").failed.map { ex =>
      ex shouldBe Http.ApiError(401, "Error HTTP 401")
      backend.requests.map(_.authorization) shouldBe List(Some("Bearer current"))
      auth.unauthorizedCalls shouldBe 1
    }
  }

  it("leaves a newer session alone when a request sent with an older token gets its 401") {
    val auth = FakeAuth(Some("old"))
    Http.install(auth)
    val answer = Promise[(Int, String)]()
    val _ = FakeBackend.install(_ => answer.future)

    val request = Http.get("/api/v1/countries")
    auth.token = Some("new")
    answer.success(401 -> "")

    request.failed.map { ex =>
      ex shouldBe Http.ApiError(401, "Error HTTP 401")
      auth.unauthorizedCalls shouldBe 0
    }
  }
}
