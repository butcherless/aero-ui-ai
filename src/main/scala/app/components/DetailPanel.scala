package app.components

import app.components.DetailMode.*
import com.raquo.laminar.api.L.*

/** What an editable list page shows in its detail panel. The open form belongs to the user: asking for it again (a
  * second click on the row, or on "+ Add") keeps it with whatever was typed, and a slow request started from an earlier
  * form can't close or replace it.
  */
final class DetailPanel[T](rowKey: T => String) {
  import DetailPanel.*

  private final case class Shown(mode: DetailMode[T], isCurrent: () => Boolean)

  private val openings = LatestRequest()
  private val shownVar: Var[Shown] = Var(shown(NoSelection))

  private def shown(mode: DetailMode[T]): Shown = Shown(mode, openings.start())
  private def show(mode: DetailMode[T]): Unit = shownVar.set(shown(mode))

  /** The row being edited, which the list highlights. */
  val selectedKey: Signal[Option[String]] = shownVar.signal.map(_.mode.editing.map(rowKey))

  /** Shows `mode`, unless it's what the panel shows already. */
  def open(mode: DetailMode[T]): Unit = {
    val alreadyOpen = (shownVar.now().mode, mode) match {
      case (Editing(current), Editing(item)) => rowKey(current) == rowKey(item)
      case (current, wanted) => current == wanted
    }
    if (!alreadyOpen) show(mode)
  }

  /** The panel's content, built once per opening. `render` also gets the handle its form closes or replaces itself
    * with.
    */
  def content(render: (DetailMode[T], Handle[T]) => Option[HtmlElement]): Signal[Option[HtmlElement]] =
    shownVar.signal.map { case Shown(mode, isCurrent) => render(mode, Handle(next => if (isCurrent()) show(next))) }
}

object DetailPanel {

  /** Acts on the panel only while the form it was given to is still the one shown. */
  final class Handle[T](replace: DetailMode[T] => Unit) {
    def replaceWith(mode: DetailMode[T]): Unit = replace(mode)
    def close(): Unit = replace(NoSelection)
  }
}
