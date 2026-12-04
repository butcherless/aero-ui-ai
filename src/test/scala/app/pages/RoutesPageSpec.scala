package app.pages

import app.api.Http
import app.testkit.LaminarAsyncMountSpec
import org.scalajs.dom

import scala.concurrent.Future
import scala.concurrent.Promise

/** jsdom has no `fetch`, so every request fails as an unreachable backend: the list shows its sample rows, and a
  * route's airlines can't be loaded.
  */
class RoutesPageSpec extends LaminarAsyncMountSpec {

  private def nextTick(): Future[Unit] = {
    val p = Promise[Unit]()
    dom.window.setTimeout(() => p.success(()), 0)
    p.future
  }

  // Ticks until `done` holds, or the ticks run out (the assertions that follow then report the failure).
  private def settleUntil(done: => Boolean, ticksLeft: Int = 100): Future[Unit] =
    if (done || ticksLeft == 0) Future.unit else nextTick().flatMap(_ => settleUntil(done, ticksLeft - 1))

  private def buttonLabels(root: dom.html.Element): List[String] =
    toList(root.querySelectorAll("button")).map(_.textContent)

  private def selectFirstRoute(root: dom.html.Element): Future[Unit] =
    settleUntil(root.querySelector("tbody tr.entity-row") != null).flatMap { _ =>
      root.querySelector("tbody tr.entity-row").asInstanceOf[dom.html.Element].click()
      settleUntil(root.querySelector(".detail-subsection .banner-error") != null)
    }

  private def airlinesError(root: dom.html.Element): Option[String] =
    Option(root.querySelector(".detail-subsection .banner-error")).map(_.textContent)

  it("offers to add a route and to associate airlines when editable") {
    val root = renderRoot(RoutesPage())

    selectFirstRoute(root).map { _ =>
      buttonLabels(root) should contain allOf ("+ Add", "Associate")
      root.querySelector("tbody tr.selected").textContent should include("MAD")
      airlinesError(root) shouldBe Some(Http.unreachableMessage)
    }
  }

  it("offers neither when read-only, and still says why the airlines are missing") {
    val root = renderRoot(RoutesPage.readOnly())

    selectFirstRoute(root).map { _ =>
      buttonLabels(root) should contain noneOf ("+ Add", "Associate")
      root.querySelector("tbody tr.selected").textContent should include("MAD")
      airlinesError(root) shouldBe Some(Http.unreachableMessage)
    }
  }
}
