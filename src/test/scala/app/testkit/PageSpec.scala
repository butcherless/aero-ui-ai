package app.testkit

import org.scalajs.dom
import org.scalatest.BeforeAndAfterEach

import scala.concurrent.Future
import scala.concurrent.Promise
import scala.scalajs.js

/** Base class for specs that drive a whole page against a `FakeBackend`, the way a user would. */
abstract class PageSpec extends LaminarAsyncMountSpec with BeforeAndAfterEach {

  override protected def afterEach(): Unit = {
    FakeBackend.uninstall()
    super.afterEach()
  }

  protected def delay(ms: Int): Future[Unit] = {
    val p = Promise[Unit]()
    js.timers.setTimeout(ms.toDouble)(p.success(()))
    p.future
  }

  /** Waits for `condition`, failing with `what` after two seconds without it. */
  protected def waitFor(what: String, attemptsLeft: Int = 200)(condition: => Boolean): Future[Unit] =
    if (condition) Future.unit
    else if (attemptsLeft == 0) Future.failed(new AssertionError(s"Timed out waiting for $what"))
    else delay(10).flatMap(_ => waitFor(what, attemptsLeft - 1)(condition))

  protected def click(root: dom.html.Element, label: String): Unit =
    toList(root.querySelectorAll("button")).find(_.textContent == label) match {
      case Some(btn) => btn.asInstanceOf[dom.html.Element].click()
      case None => fail(s"""No button with text "$label" found""")
    }

  protected def clickRow(root: dom.html.Element, text: String): Unit =
    toList(root.querySelectorAll("tbody tr")).find(_.textContent.contains(text)) match {
      case Some(row) => row.asInstanceOf[dom.html.Element].click()
      case None => fail(s"""No row with text "$text" found""")
    }

  protected def rowsText(root: dom.html.Element): String = root.querySelector("tbody").textContent

  /** The toolbar box whose placeholder starts with `placeholder`. */
  protected def toolbarBox(root: dom.html.Element, placeholder: String): dom.html.Input =
    toList(root.querySelectorAll(".entity-toolbar input"))
      .map(_.asInstanceOf[dom.html.Input])
      .find(_.placeholder.startsWith(placeholder))
      .getOrElse(fail(s"""No toolbar box "$placeholder" found"""))

  /** The input of the form field labelled `label`. */
  protected def formInput(root: dom.html.Element, label: String): dom.html.Input =
    toList(root.querySelectorAll(".form-field"))
      .find(_.asInstanceOf[dom.html.Element].querySelector(".form-field-label").textContent == label)
      .map(_.asInstanceOf[dom.html.Element].querySelector("input").asInstanceOf[dom.html.Input])
      .getOrElse(fail(s"""No form field "$label" found"""))

  protected def focus(input: dom.html.Input): Unit = {
    val _ = input.dispatchEvent(new dom.Event("focus"))
  }

  protected def typeInto(input: dom.html.Input, text: String): Unit = {
    input.value = text
    val _ = input.dispatchEvent(new dom.Event("input"))
  }
}
