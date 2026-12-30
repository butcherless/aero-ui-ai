package app.pages

import app.api.Http
import app.api.Http.given
import app.api.RoutesApi
import app.components.DetailMode.*
import app.components.DetailPanel
import app.components.EntityForm
import app.components.EntityTable
import app.components.FormActions
import app.components.FormField
import app.components.FormValues.*
import app.components.LatestRequest
import app.components.MasterDetailShell
import app.components.PagedLoader
import app.models.AirlineDto
import app.models.CreateRouteRequest
import app.models.RouteDto
import com.raquo.laminar.api.L.*
import org.scalajs.dom

import scala.concurrent.Future
import scala.util.Failure
import scala.util.Success

/** Routes have no get-by-key/update/delete endpoints for the route entity itself, so this page is hand-rolled rather
  * than built on `EntityCrudPage`: real pagination over `RoutesApi.list`, with two independent, combinable
  * origin/destination filters — unlike Airports' mutually-exclusive name/country filters, the routes endpoint supports
  * both at once — plus managing airline<->route associations in the detail panel.
  */
object RoutesPage {

  private val sampleData = List(
    RouteDto("MAD", "TFN", 1740),
    RouteDto("MAD", "BCN", 483)
  )

  private def rowKey(r: RouteDto): String = s"${r.originIata}-${r.destinationIata}"

  private val InvalidIataMessage = "Enter a 3-letter IATA code (e.g. MAD), or leave blank."
  private val OriginPlaceholder = "Origin (IATA, e.g. MAD)…"
  private val DestinationPlaceholder = "Destination (IATA, e.g. TFN)…"

  // The origin/destination browse-and-search state is identical for the editable and read-only variants — they only
  // differ in what the detail panel lets you do with a selected route, not in how the list itself is searched/paged.
  private type Filters = (Option[String], Option[String])

  private final case class BrowseState(
      loader: PagedLoader[Filters, RouteDto],
      originVar: Var[String],
      destinationVar: Var[String],
      search: () => Unit
  )

  private def validated(raw: String): Either[String, Option[String]] = {
    val trimmed = raw.trim.toUpperCase
    if (trimmed.isEmpty) Right(None)
    else if (trimmed.length == 3) Right(Some(trimmed))
    else Left(InvalidIataMessage)
  }

  private def buildBrowseState(): BrowseState = {
    val loader = PagedLoader[Filters, RouteDto](
      (page, filters) => RoutesApi.list(filters._1, filters._2, page),
      sampleData,
      initialQuery = (None, None)
    )
    val originVar = Var("")
    val destinationVar = Var("")

    def search(): Unit =
      (validated(originVar.now()), validated(destinationVar.now())) match {
        case (Right(o), Right(d)) => loader.load(1, (o, d))
        case (Left(msg), _) => loader.errorVar.set(Some(msg))
        case (_, Left(msg)) => loader.errorVar.set(Some(msg))
      }

    BrowseState(loader, originVar, destinationVar, search)
  }

  // `editable` toggles the associate-a-new-airline input and the per-chip ✕ remove button; the read-only variant
  // shows the same chip list with neither.
  private def airlinesSubsection(route: RouteDto, editable: Boolean): HtmlElement = {
    val airlinesVar = Var(List.empty[AirlineDto])
    val newIcaoVar = Var("")
    val subErrVar = Var(Option.empty[String])

    val requests = LatestRequest()

    def reload(): Unit = {
      val isLatest = requests.start()
      RoutesApi.airlinesOperating(route.originIata, route.destinationIata).onComplete { result =>
        if (isLatest()) result match {
          case Success(list) =>
            airlinesVar.set(list)
            subErrVar.set(None)
          case Failure(ex) =>
            airlinesVar.set(Nil)
            subErrVar.set(Some(Http.errorMessage(ex)))
        }
      }
    }
    reload()

    def add(): Unit = {
      val icao = newIcaoVar.code
      if (icao.length == 3) {
        RoutesApi.associateAirline(route.originIata, route.destinationIata, icao).onComplete {
          case Success(_) =>
            newIcaoVar.set("")
            reload()
          case Failure(ex) => subErrVar.set(Some(Http.errorMessage(ex)))
        }
      }
    }

    def remove(icao: String): Unit =
      RoutesApi.disassociateAirline(route.originIata, route.destinationIata, icao).onComplete {
        case Success(_) => reload()
        case Failure(ex) => subErrVar.set(Some(Http.errorMessage(ex)))
      }

    def chip(a: AirlineDto): HtmlElement =
      if (editable) div(cls := "chip", a.icao, button("✕", onClick --> (_ => remove(a.icao))))
      else div(cls := "chip", a.icao)

    val writeControls: List[HtmlElement] =
      if (!editable) Nil
      else
        List(
          div(
            cls := "entity-toolbar",
            input(
              cls := "search-input",
              placeholder := "Airline ICAO (e.g. AEA)",
              controlled(value <-- newIcaoVar.signal, onInput.mapToValue --> newIcaoVar.writer)
            ),
            button(cls := "btn btn-secondary", "Associate", onClick --> (_ => add()))
          )
        )

    div(
      cls := "detail-subsection",
      div(cls := "detail-subsection-title", "Airlines operating this route"),
      div(cls := "chip-list", children <-- airlinesVar.signal.map(_.map(chip))),
      writeControls,
      FormField.errorBanner(subErrVar)
    )
  }

  private def detailView(route: RouteDto, editable: Boolean, onClose: () => Unit): HtmlElement =
    div(
      cls := "detail-form",
      div(cls := "detail-heading", "Selected route"),
      FormField.readOnly("Origin", route.originIata),
      FormField.readOnly("Destination", route.destinationIata),
      FormField.readOnly("Distance (km)", route.distanceKm.toString),
      FormActions.close(onClose),
      airlinesSubsection(route, editable)
    )

  private val columns: List[(String, RouteDto => String)] = List(
    "Origin" -> (_.originIata),
    "Origin Airport" -> (_.originAirportName.getOrElse("—")),
    "Destination" -> (_.destinationIata),
    "Destination Airport" -> (_.destinationAirportName.getOrElse("—")),
    "Distance (km)" -> (_.distanceKm.toString)
  )

  private def createForm(itemsVar: Var[List[RouteDto]], panel: DetailPanel.Handle[RouteDto]): HtmlElement = {
    val originVar = Var("")
    val destinationVar = Var("")
    val distanceVar = Var("")

    def save(): Future[RouteDto] =
      distanceVar.trimmed.toIntOption match {
        case None => Future.failed(new IllegalArgumentException("Distance must be a whole number of kilometers."))
        case Some(km) => RoutesApi.create(CreateRouteRequest(originVar.code, destinationVar.code, km))
      }

    EntityForm.create[RouteDto](
      "New route",
      List(
        FormField.text("Origin (IATA)", originVar, "MAD"),
        FormField.text("Destination (IATA)", destinationVar, "TFN"),
        FormField.number("Distance (km)", distanceVar, "1740")
      ),
      save,
      created => {
        itemsVar.update(_ :+ created)
        panel.replaceWith(Editing(created))
      },
      () => panel.close()
    )
  }

  private def filterInputs(originVar: Var[String], destinationVar: Var[String], search: () => Unit): List[HtmlElement] =
    List(
      input(
        cls := "search-input",
        placeholder := OriginPlaceholder,
        controlled(value <-- originVar.signal, onInput.mapToValue --> originVar.writer),
        onKeyDown.filter(_.key == "Enter") --> Observer[dom.KeyboardEvent](_ => search())
      ),
      input(
        cls := "search-input",
        placeholder := DestinationPlaceholder,
        controlled(value <-- destinationVar.signal, onInput.mapToValue --> destinationVar.writer),
        onKeyDown.filter(_.key == "Enter") --> Observer[dom.KeyboardEvent](_ => search())
      )
    )

  /** Search toolbar, table, pagination and detail panel, loading page 1 on mount. `toolbarActions` go after the Search
    * button.
    */
  private def shell(
      state: BrowseState,
      selectedKey: Signal[Option[String]],
      onRowClick: RouteDto => Unit,
      detail: Signal[Option[HtmlElement]],
      toolbarActions: List[HtmlElement]
  ): HtmlElement = {
    import state.*

    val toolbar = div(
      cls := "entity-toolbar",
      filterInputs(originVar, destinationVar, search),
      button(cls := "btn btn-secondary", "Search", onClick --> (_ => search())),
      toolbarActions
    )

    val list = EntityTable[RouteDto](
      columns = columns,
      rows = loader.itemsVar.signal,
      rowKey = rowKey,
      selectedKey = selectedKey,
      onRowClick = onRowClick,
      loading = loader.loadingVar.signal,
      error = loader.errorVar.signal
    )

    MasterDetailShell("Routes", toolbar, div(list, loader.paginationBar), detail)
      .amend(onMountCallback(_ => loader.load(1, (None, None))))
  }

  def apply(): HtmlElement = {
    val state = buildBrowseState()
    val panel = DetailPanel[RouteDto](rowKey)

    val detail: Signal[Option[HtmlElement]] = panel.content {
      case (NoSelection, _) => None
      case (Creating, form) => Some(createForm(state.loader.itemsVar, form))
      case (Editing(item), form) => Some(detailView(item, editable = true, onClose = () => form.close()))
    }

    shell(
      state,
      selectedKey = panel.selectedKey,
      onRowClick = item => panel.open(Editing(item)),
      detail = detail,
      toolbarActions = List(button(cls := "btn btn-add", "+ Add", onClick --> (_ => panel.open(Creating))))
    )
  }

  /** Read-only counterpart to `apply`: same origin/destination search and pagination, no "+ Add" button, and the
    * airlines subsection is shown without the associate/disassociate controls.
    */
  def readOnly(): HtmlElement = {
    val selectedVar = Var(Option.empty[RouteDto])

    shell(
      buildBrowseState(),
      selectedKey = selectedVar.signal.map(_.map(rowKey)),
      onRowClick = item => selectedVar.set(Some(item)),
      detail = selectedVar.signal.map(
        _.map(item => detailView(item, editable = false, onClose = () => selectedVar.set(None)))
      ),
      toolbarActions = Nil
    )
  }
}
