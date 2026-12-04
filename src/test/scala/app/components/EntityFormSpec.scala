package app.components

import app.testkit.LaminarAsyncMountSpec
import org.scalajs.dom

import scala.concurrent.Future

class EntityFormSpec extends LaminarAsyncMountSpec {

  private def click(root: dom.html.Element, label: String): Unit =
    toList(root.querySelectorAll("button")).find(_.textContent == label) match {
      case Some(btn) => btn.asInstanceOf[dom.html.Element].click()
      case None => fail(s"""No button with text "$label" found""")
    }

  // A task queued behind the form's own callbacks on the same executor.
  private def afterCallbacks(): Future[Unit] = Future.unit.flatMap(_ => Future.unit)

  private def errorText(root: dom.html.Element): Option[String] =
    Option(root.querySelector(".banner-error")).map(_.textContent)

  it("creates with Save and hands over the result") {
    var created = Option.empty[String]
    val root = renderRoot(
      EntityForm.create[String](
        "New item",
        Nil,
        () => Future.successful("done"),
        value => created = Some(value),
        () => ()
      )
    )

    click(root, "Save")

    afterCallbacks().map { _ =>
      created shouldBe Some("done")
      errorText(root) shouldBe None
    }
  }

  it("shows the failure of a save and doesn't call back") {
    var saved = false
    val root = renderRoot(
      EntityForm.edit[String](
        "Selected item",
        Nil,
        save = () => Future.failed(new IllegalArgumentException("Enter a code.")),
        delete = () => Future.unit,
        onSaved = _ => saved = true,
        onDeleted = () => (),
        onCancel = () => ()
      )
    )

    click(root, "Save")

    afterCallbacks().map { _ =>
      saved shouldBe false
      errorText(root) shouldBe Some("Enter a code.")
    }
  }

  it("deletes with Delete") {
    var deleted = false
    val root = renderRoot(
      EntityForm.edit[String](
        "Selected item",
        Nil,
        save = () => Future.successful("unused"),
        delete = () => Future.unit,
        onSaved = _ => (),
        onDeleted = () => deleted = true,
        onCancel = () => ()
      )
    )

    click(root, "Delete")

    afterCallbacks().map(_ => deleted shouldBe true)
  }
}
