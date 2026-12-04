package app.components

import app.api.Http
import app.testkit.LaminarAsyncMountSpec
import org.scalajs.dom

import scala.concurrent.Future
import scala.concurrent.Promise
import scala.util.Failure
import scala.util.Success

/** Covers the exact-code quick-lookup widget in `TopBar` — untouched by `TopBarSpec`, which only exercises the
  * logo/avatar/username/disconnect. jsdom has no `fetch` global (confirmed by the `Http.rawRequest` synchronous-throw
  * fix this suite's `HttpSpec`/prior debugging already relies on), so any lookup here deterministically fails as an
  * unreachable backend. How a response becomes a result is checked directly on `LookupResult.of`. Async because the
  * failure only lands after the underlying Future chain settles, which takes several macrotask hops on
  * MacrotaskExecutor; `settleUntil` waits for it tick by tick instead of guessing a fixed number of ticks.
  */
class TopBarQuickLookupSpec extends LaminarAsyncMountSpec {

  private def nextTick(): Future[Unit] = {
    val p = Promise[Unit]()
    dom.window.setTimeout(() => p.success(()), 0)
    p.future
  }

  private val MaxTicks = 100

  // Ticks until `done` holds, or MaxTicks pass (the assertions that follow then report the failure).
  private def settleUntil(done: => Boolean, ticksLeft: Int = MaxTicks): Future[Unit] =
    if (done || ticksLeft == 0) Future.unit else nextTick().flatMap(_ => settleUntil(done, ticksLeft - 1))

  private def settle(): Future[Unit] = settleUntil(false, ticksLeft = 10)

  private def lookupResult(root: dom.html.Element): dom.Element = root.querySelector(".quick-lookup-result")

  it("tells apart a match, a code that doesn't exist and a lookup that failed") {
    val cases = List(
      Success("ES — Spain") -> TopBar.LookupResult.Found("ES — Spain"),
      Failure(Http.ApiError(404, "Country not found: ES")) -> TopBar.LookupResult.NoMatch("ES"),
      Failure(Http.ApiError(500, "Boom")) -> TopBar.LookupResult.Failed("Boom"),
      Failure(new RuntimeException("network down")) -> TopBar.LookupResult.Failed(Http.unreachableMessage)
    )
    cases.foreach {
      case (response, expected) =>
        withClue(response)(TopBar.LookupResult.of("ES", response) shouldBe expected)
    }
    succeed
  }

  it("says the backend is unreachable, not that there is no match, when the request can't be made") {
    val root = renderRoot(TopBar())
    val input = root.querySelector(".quick-lookup-input").asInstanceOf[dom.html.Input]
    input.value = "ES"
    input.dispatchEvent(new dom.Event("input"))

    val goButton = toList(root.querySelectorAll(".quick-lookup-row button")).head.asInstanceOf[dom.html.Element]
    goButton.click()

    settleUntil(lookupResult(root) != null).map { _ =>
      val result = root.querySelector(".quick-lookup-result")
      result should not be null
      result.textContent shouldBe Http.unreachableMessage
      result.getAttribute("class") should include("quick-lookup-error")
    }
  }

  it("clears the previous result when the lookup kind is changed") {
    val root = renderRoot(TopBar())
    val input = root.querySelector(".quick-lookup-input").asInstanceOf[dom.html.Input]
    input.value = "ES"
    input.dispatchEvent(new dom.Event("input"))
    toList(root.querySelectorAll(".quick-lookup-row button")).head.asInstanceOf[dom.html.Element].click()

    settleUntil(lookupResult(root) != null).map { _ =>
      root.querySelector(".quick-lookup-result") should not be null

      val select = root.querySelector(".quick-lookup-select").asInstanceOf[dom.html.Select]
      select.value = "airport"
      select.dispatchEvent(new dom.Event("change"))

      root.querySelector(".quick-lookup-result") shouldBe null
    }
  }

  it("offers country, airport and airline, country first") {
    val root = renderRoot(TopBar())
    val options = toList(root.querySelectorAll(".quick-lookup-select option"))
    options.map(_.getAttribute("value")) shouldBe List("country", "airport", "airline")
    options.map(_.textContent) shouldBe List("Country", "Airport", "Airline")
  }

  it("does not run a lookup when the code is left empty") {
    val root = renderRoot(TopBar())

    toList(root.querySelectorAll(".quick-lookup-row button")).head.asInstanceOf[dom.html.Element].click()

    settle().map { _ =>
      root.querySelector(".quick-lookup-result") shouldBe null
    }
  }
}
