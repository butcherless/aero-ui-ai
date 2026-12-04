package app.components

import com.raquo.laminar.api.L.*

import scala.concurrent.ExecutionContext
import scala.concurrent.Future

/** The shell of every create and edit form: heading, fields, error banner and buttons, with the saving and error state
  * of its actions. A form supplies its fields and what to call; to reject its input without calling anything, `save`
  * returns a failed Future carrying the message to show.
  */
object EntityForm {

  def create[T](
      heading: String,
      fields: List[HtmlElement],
      save: () => Future[T],
      onCreated: T => Unit,
      onCancel: () => Unit
  )(using ExecutionContext): HtmlElement = {
    val savingVar = Var(false)
    val errVar = Var(Option.empty[String])
    def submit(): Unit = AsyncAction.run(savingVar, errVar)(save())(onCreated)

    form(heading, fields, errVar, FormActions.saveCancel(savingVar.signal, submit, onCancel))
  }

  /** @param errVar
    *   pass it to show an error from outside the form's own actions, such as a failed prefill.
    */
  def edit[T](
      heading: String,
      fields: List[HtmlElement],
      save: () => Future[T],
      delete: () => Future[Unit],
      onSaved: T => Unit,
      onDeleted: () => Unit,
      onCancel: () => Unit,
      errVar: Var[Option[String]] = Var(Option.empty[String])
  )(using ExecutionContext): HtmlElement = {
    val savingVar = Var(false)
    def submit(): Unit = AsyncAction.run(savingVar, errVar)(save())(onSaved)
    def remove(): Unit = AsyncAction.run(savingVar, errVar)(delete())(_ => onDeleted())

    form(heading, fields, errVar, FormActions.saveDeleteCancel(savingVar.signal, submit, remove, onCancel))
  }

  private def form(
      heading: String,
      fields: List[HtmlElement],
      errVar: Var[Option[String]],
      actions: HtmlElement
  ): HtmlElement =
    div(cls := "detail-form", div(cls := "detail-heading", heading), fields, FormField.errorBanner(errVar), actions)
}
