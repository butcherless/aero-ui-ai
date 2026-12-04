package app.pages

import app.api.AirportsApi
import app.api.Http
import app.api.Http.given
import app.components.EntityCrudPage
import app.components.EntityForm
import app.components.EntityListSpec
import app.components.FormField
import app.components.FormValues.*
import app.models.AirportDto
import app.models.CreateAirportRequest
import app.models.UpdateAirportRequest
import com.raquo.laminar.api.L.*

import scala.util.Failure
import scala.util.Success

object AirportsPage {

  private val sampleData = List(
    AirportDto("MAD", "LEMD", "Adolfo Suárez Madrid-Barajas", "Madrid"),
    AirportDto("BCN", "LEBL", "Barcelona-El Prat", "Barcelona"),
    AirportDto("LHR", "EGLL", "London Heathrow", "London"),
    AirportDto("CDG", "LFPG", "Paris Charles de Gaulle", "Paris")
  )

  private def editForm(
      item: AirportDto,
      onSaved: AirportDto => Unit,
      onDeleted: () => Unit,
      onCancel: () => Unit
  ): HtmlElement = {
    val icaoVar = Var(item.icaoCode)
    val nameVar = Var(item.name)
    val cityVar = Var(item.city)
    val countryCodeVar = Var("")
    val errVar = Var(Option.empty[String])

    // The list endpoint doesn't return the country, so look it up separately to prefill the field.
    AirportsApi.countryOf(item.iata).onComplete {
      case Success(country) => countryCodeVar.prefill(country.code)
      case Failure(_) => errVar.set(Some("Couldn't load this airport's country. Enter it before saving."))
    }

    def request(): UpdateAirportRequest =
      UpdateAirportRequest(icaoVar.trimmed, nameVar.trimmed, cityVar.trimmed, countryCodeVar.code)

    EntityForm.edit(
      "Selected airport",
      List(
        FormField.readOnly("IATA", item.iata),
        FormField.text("ICAO", icaoVar),
        FormField.text("Name", nameVar),
        FormField.text("City", cityVar),
        FormField.text("Country (ISO code)", countryCodeVar, "ES")
      ),
      save = () => AirportsApi.update(item.iata, request()),
      delete = () => AirportsApi.delete(item.iata),
      onSaved,
      onDeleted,
      onCancel,
      errVar
    )
  }

  private def createForm(onCreated: AirportDto => Unit, onCancel: () => Unit): HtmlElement = {
    val iataVar = Var("")
    val icaoVar = Var("")
    val nameVar = Var("")
    val cityVar = Var("")
    val countryCodeVar = Var("")

    def request(): CreateAirportRequest =
      CreateAirportRequest(iataVar.code, icaoVar.code, nameVar.trimmed, cityVar.trimmed, countryCodeVar.code)

    EntityForm.create(
      "New airport",
      List(
        FormField.text("IATA", iataVar, "MAD"),
        FormField.text("ICAO", icaoVar, "LEMD"),
        FormField.text("Name", nameVar, "Adolfo Suárez Madrid-Barajas"),
        FormField.text("City", cityVar, "Madrid"),
        FormField.text("Country (ISO code)", countryCodeVar, "ES")
      ),
      () => AirportsApi.create(request()),
      onCreated,
      onCancel
    )
  }

  private val columns: List[(String, AirportDto => String)] =
    List("IATA" -> (_.iata), "ICAO" -> (_.icaoCode), "Name" -> (_.name), "City" -> (_.city))

  private val rowKey: AirportDto => String = _.iata

  private def matchesSearch(a: AirportDto, needle: String): Boolean =
    a.name.toLowerCase.contains(needle) ||
      a.city.toLowerCase.contains(needle) ||
      a.iata.toLowerCase.contains(needle) ||
      a.icaoCode.toLowerCase.contains(needle)

  private def listSpec(): EntityListSpec[AirportDto] =
    CountryScopedList.listSpec(
      title = "Airports",
      noun = "airport",
      columns = columns,
      rowKey = rowKey,
      matchesSearch = matchesSearch,
      sampleData = sampleData,
      endpoints = CountryScopedList.Endpoints(AirportsApi.list(_), AirportsApi.search, AirportsApi.byCountry(_, _))
    )

  def apply(): HtmlElement = EntityCrudPage(listSpec(), createForm, editForm)

  def readOnly(): HtmlElement = EntityCrudPage.readOnly(listSpec())
}
