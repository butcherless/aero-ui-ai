package app.pages

import app.api.FlightsApi
import app.api.Http.given
import app.components.EntityCrudPage
import app.components.EntityForm
import app.components.EntityListSpec
import app.components.FormField
import app.components.FormValues.*
import app.models.CreateFlightRequest
import app.models.FlightDto
import app.models.UpdateFlightRequest
import com.raquo.laminar.api.L.*

object FlightsPage {

  private val sampleData = List(
    FlightDto("UX9117", "07:05", "08:55", "MAD", "TFN", "AEA", alias = Some("AEA9117")),
    FlightDto("IB3170", "09:15", "10:35", "MAD", "BCN", "IBE"),
    FlightDto("VY1001", "12:00", "13:10", "BCN", "MAD", "VLG")
  )

  private def editForm(
      item: FlightDto,
      onSaved: FlightDto => Unit,
      onDeleted: () => Unit,
      onCancel: () => Unit
  ): HtmlElement = {
    val aliasVar = Var(item.alias.getOrElse(""))
    val schedDepartureVar = Var(item.schedDeparture)
    val schedArrivalVar = Var(item.schedArrival)
    val originIataVar = Var(item.originIata)
    val destinationIataVar = Var(item.destinationIata)
    val airlineIcaoVar = Var(item.airlineIcao)

    def request(): UpdateFlightRequest =
      UpdateFlightRequest(
        schedDepartureVar.trimmed,
        schedArrivalVar.trimmed,
        originIataVar.code,
        destinationIataVar.code,
        airlineIcaoVar.code,
        aliasVar.optional
      )

    EntityForm.edit(
      "Selected flight",
      List(
        FormField.readOnly("Code", item.code),
        FormField.text("Alias", aliasVar),
        FormField.text("Scheduled departure (HH:mm)", schedDepartureVar, "07:05"),
        FormField.text("Scheduled arrival (HH:mm)", schedArrivalVar, "08:55"),
        FormField.text("Origin (IATA)", originIataVar),
        FormField.text("Destination (IATA)", destinationIataVar),
        FormField.text("Airline (ICAO)", airlineIcaoVar)
      ),
      save = () => FlightsApi.update(item.code, request()),
      delete = () => FlightsApi.delete(item.code),
      onSaved,
      onDeleted,
      onCancel
    )
  }

  private def createForm(onCreated: FlightDto => Unit, onCancel: () => Unit): HtmlElement = {
    val codeVar = Var("")
    val aliasVar = Var("")
    val schedDepartureVar = Var("")
    val schedArrivalVar = Var("")
    val originIataVar = Var("")
    val destinationIataVar = Var("")
    val airlineIcaoVar = Var("")

    def request(): CreateFlightRequest =
      CreateFlightRequest(
        codeVar.code,
        schedDepartureVar.trimmed,
        schedArrivalVar.trimmed,
        originIataVar.code,
        destinationIataVar.code,
        airlineIcaoVar.code,
        aliasVar.optional
      )

    EntityForm.create(
      "New flight",
      List(
        FormField.text("Code", codeVar, "UX9117"),
        FormField.text("Alias", aliasVar, "AEA9117"),
        FormField.text("Scheduled departure (HH:mm)", schedDepartureVar, "07:05"),
        FormField.text("Scheduled arrival (HH:mm)", schedArrivalVar, "08:55"),
        FormField.text("Origin (IATA)", originIataVar, "MAD"),
        FormField.text("Destination (IATA)", destinationIataVar, "TFN"),
        FormField.text("Airline (ICAO)", airlineIcaoVar, "AEA")
      ),
      () => FlightsApi.create(request()),
      onCreated,
      onCancel
    )
  }

  private val columns: List[(String, FlightDto => String)] = List(
    "Code" -> (_.code),
    "Origin" -> (_.originIata),
    "Destination" -> (_.destinationIata),
    "Departure" -> (_.schedDeparture),
    "Arrival" -> (_.schedArrival),
    "Airline" -> (_.airlineIcao)
  )

  private val rowKey: FlightDto => String = _.code

  private def matchesSearch(f: FlightDto, needle: String): Boolean =
    f.code.toLowerCase.contains(needle) ||
      f.originIata.toLowerCase.contains(needle) ||
      f.destinationIata.toLowerCase.contains(needle) ||
      f.airlineIcao.toLowerCase.contains(needle)

  private val listSpec = EntityListSpec[FlightDto](
    title = "Flights",
    searchPlaceholder = "Search flight (code, origin, destination, airline)…",
    columns = columns,
    rowKey = rowKey,
    matchesSearch = matchesSearch,
    sampleData = sampleData,
    fetchPage = (page, _) => FlightsApi.list(page = page)
  )

  def apply(): HtmlElement = EntityCrudPage(listSpec, createForm, editForm)

  def readOnly(): HtmlElement = EntityCrudPage.readOnly(listSpec)
}
