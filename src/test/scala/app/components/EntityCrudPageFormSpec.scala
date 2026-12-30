package app.components

import app.testkit.PageSpec
import com.raquo.laminar.api.L.*
import org.scalajs.dom

import scala.concurrent.Future
import scala.concurrent.Promise

/** The open form belongs to the user: neither a slow request from an earlier form nor a repeated click may replace it.
  */
class EntityCrudPageFormSpec extends PageSpec {

  private case class Item(id: String, name: String)

  private def buildPage(saved: Future[Item], created: Future[Item], deleted: Future[Unit]): dom.html.Element =
    renderRoot(
      EntityCrudPage[Item](
        EntityListSpec(
          title = "Items",
          searchPlaceholder = "Search…",
          columns = List("Name" -> (_.name)),
          rowKey = _.id,
          matchesSearch = (item, needle) => item.name.toLowerCase.contains(needle),
          sampleData = Nil,
          fetchPage = _ => _ => Future.successful(List(Item("es", "Spain"), Item("fr", "France")))
        ),
        renderCreateForm = (onCreated, onCancel) =>
          EntityForm.create("New", List(FormField.text("Name", Var(""))), () => created, onCreated, onCancel),
        renderEditForm = (item, onSaved, onDeleted, onCancel) =>
          EntityForm.edit(
            item.name,
            List(FormField.text("Name", Var(item.name))),
            () => saved,
            () => deleted,
            onSaved,
            onDeleted,
            onCancel
          )
      )
    )

  private def pending[T]: Future[T] = Promise[T]().future

  private def typedName(root: dom.html.Element): String = formInput(root, "Name").value

  it("keeps the form opened while an earlier save was pending, and still applies the save") {
    val save = Promise[Item]()
    val root = buildPage(save.future, pending, pending)

    for {
      _ <- waitFor("the list")(rowsText(root).contains("Spain"))
      _ = clickRow(root, "Spain")
      _ = click(root, "Save")
      _ = clickRow(root, "France")
      _ = typeInto(formInput(root, "Name"), "Francia")
      _ = save.success(Item("es", "España"))
      _ <- waitFor("the saved row")(rowsText(root).contains("España"))
    } yield typedName(root) shouldBe "Francia"
  }

  it("keeps the form opened while an earlier delete was pending, and still removes the row") {
    val delete = Promise[Unit]()
    val root = buildPage(pending, pending, delete.future)

    for {
      _ <- waitFor("the list")(rowsText(root).contains("Spain"))
      _ = clickRow(root, "Spain")
      _ = click(root, "Delete")
      _ = clickRow(root, "France")
      _ = typeInto(formInput(root, "Name"), "Francia")
      _ = delete.success(())
      _ <- waitFor("the row to go")(!rowsText(root).contains("Spain"))
    } yield typedName(root) shouldBe "Francia"
  }

  it("keeps a second create form when the first one's save finishes") {
    val create = Promise[Item]()
    val root = buildPage(pending, create.future, pending)

    for {
      _ <- waitFor("the list")(rowsText(root).contains("Spain"))
      _ = click(root, "+ Add")
      _ = click(root, "Save")
      _ = click(root, "Cancel")
      _ = click(root, "+ Add")
      _ = typeInto(formInput(root, "Name"), "Portugal")
      _ = create.success(Item("it", "Italy"))
      _ <- waitFor("the created row")(rowsText(root).contains("Italy"))
    } yield typedName(root) shouldBe "Portugal"
  }

  it("keeps what was typed when the row being edited is clicked again") {
    val root = buildPage(pending, pending, pending)

    waitFor("the list")(rowsText(root).contains("Spain")).map { _ =>
      clickRow(root, "Spain")
      typeInto(formInput(root, "Name"), "España")
      clickRow(root, "Spain")
      typedName(root) shouldBe "España"
    }
  }

  it("keeps what was typed when + Add is clicked again") {
    val root = buildPage(pending, pending, pending)

    click(root, "+ Add")
    typeInto(formInput(root, "Name"), "Portugal")
    click(root, "+ Add")

    typedName(root) shouldBe "Portugal"
  }
}
