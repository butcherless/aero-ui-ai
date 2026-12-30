package app.testkit

import org.scalajs.dom

import scala.concurrent.ExecutionContext
import scala.concurrent.Future
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*

/** A request the app sent, as `FakeBackend` received it. */
final case class FakeRequest(method: String, url: String, authorization: Option[String], body: Option[String])

/** Answers the app's requests in place of the `fetch` that jsdom lacks, and records them. `respond` returns the status
  * and body; a pending Future keeps the request in flight until the test completes it.
  */
final class FakeBackend private (respond: FakeRequest => Future[(Int, String)])(using ExecutionContext) {

  private var received = List.empty[FakeRequest]

  /** Every request so far, oldest first. */
  def requests: List[FakeRequest] = received

  private val fetch: js.Function2[String, dom.RequestInit, js.Promise[js.Any]] = (url, init) => {
    val headers = init.headers.asInstanceOf[js.Dictionary[String]]
    val request = FakeRequest(
      init.method.asInstanceOf[String],
      url,
      headers.get("Authorization"),
      init.body.asInstanceOf[js.UndefOr[String]].toOption
    )
    received = received :+ request
    respond(request).map { case (status, text) => response(status, text) }.toJSPromise
  }

  private def response(status: Int, body: String): js.Any = {
    val text: js.Function0[js.Promise[String]] = () => js.Promise.resolve[String](body)
    js.Dynamic.literal(status = status, text = text)
  }
}

object FakeBackend {

  private def window: js.Dynamic = dom.window.asInstanceOf[js.Dynamic]

  /** Replaces the backend until `uninstall`. */
  def install(respond: FakeRequest => Future[(Int, String)])(using ExecutionContext): FakeBackend = {
    val backend = new FakeBackend(respond)
    window.updateDynamic("fetch")(backend.fetch)
    backend
  }

  /** Back to jsdom's own state, where every request fails as an unreachable backend. */
  def uninstall(): Unit = js.special.delete(window, "fetch")
}
