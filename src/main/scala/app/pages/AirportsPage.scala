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

import scala.concurrent.Future
import scala.util.Failure
import scala.util.Success
import scala.util.Try

object AirportsPage {

  private val sampleData = List(
    AirportDto("MAD", "LEMD", "Adolfo Suárez Madrid-Barajas", "Madrid", 40.4719, -3.5626),
    AirportDto("BCN", "LEBL", "Barcelona-El Prat", "Barcelona", 41.2971, 2.0785),
    AirportDto("LHR", "EGLL", "London Heathrow", "London", 51.4706, -0.4619),
    AirportDto("CDG", "LFPG", "Paris Charles de Gaulle", "Paris", 49.0128, 2.55)
  )

  /** The coordinate in `field`, in decimal degrees between -`limit` and `limit`, or a failure with what to show. */
  private def coordinate(name: String, field: Var[String], limit: Int): Try[Double] =
    field.trimmed.toDoubleOption
      .filter(_.abs <= limit)
      .toRight(new IllegalArgumentException(s"$name must be a number between -$limit and $limit (e.g. 40.4719)."))
      .toTry

  private def coordinates(latitudeVar: Var[String], longitudeVar: Var[String]): Try[(Double, Double)] =
    for {
      latitude <- coordinate("Latitude", latitudeVar, 90)
      longitude <- coordinate("Longitude", longitudeVar, 180)
    } yield (latitude, longitude)

  private def editForm(
      item: AirportDto,
      onSaved: AirportDto => Unit,
      onDeleted: () => Unit,
      onCancel: () => Unit
  ): HtmlElement = {
    val icaoVar = Var(item.icaoCode)
    val nameVar = Var(item.name)
    val cityVar = Var(item.city)
    val latitudeVar = Var(item.latitude.toString)
    val longitudeVar = Var(item.longitude.toString)
    val countryCodeVar = Var("")
    val errVar = Var(Option.empty[String])

    // The list endpoint doesn't return the country, so look it up separately to prefill the field.
    AirportsApi.countryOf(item.iata).onComplete {
      case Success(country) => countryCodeVar.prefill(country.code)
      case Failure(_) => errVar.set(Some("Couldn't load this airport's country. Enter it before saving."))
    }

    def request(latitude: Double, longitude: Double): UpdateAirportRequest =
      UpdateAirportRequest(
        icaoVar.trimmed,
        nameVar.trimmed,
        cityVar.trimmed,
        countryCodeVar.code,
        latitude,
        longitude
      )

    def save(): Future[AirportDto] =
      Future.fromTry(coordinates(latitudeVar, longitudeVar)).flatMap {
        case (latitude, longitude) => AirportsApi.update(item.iata, request(latitude, longitude))
      }

    EntityForm.edit(
      "Selected airport",
      List(
        FormField.readOnly("IATA", item.iata),
        FormField.text("ICAO", icaoVar),
        FormField.text("Name", nameVar),
        FormField.text("City", cityVar),
        FormField.text("Latitude", latitudeVar),
        FormField.text("Longitude", longitudeVar),
        FormField.text("Country (ISO code)", countryCodeVar, "ES")
      ),
      save,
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
    val latitudeVar = Var("")
    val longitudeVar = Var("")
    val countryCodeVar = Var("")

    def request(latitude: Double, longitude: Double): CreateAirportRequest =
      CreateAirportRequest(
        iataVar.code,
        icaoVar.code,
        nameVar.trimmed,
        cityVar.trimmed,
        countryCodeVar.code,
        latitude,
        longitude
      )

    def save(): Future[AirportDto] =
      Future.fromTry(coordinates(latitudeVar, longitudeVar)).flatMap {
        case (latitude, longitude) => AirportsApi.create(request(latitude, longitude))
      }

    EntityForm.create(
      "New airport",
      List(
        FormField.text("IATA", iataVar, "MAD"),
        FormField.text("ICAO", icaoVar, "LEMD"),
        FormField.text("Name", nameVar, "Adolfo Suárez Madrid-Barajas"),
        FormField.text("City", cityVar, "Madrid"),
        FormField.text("Latitude", latitudeVar, "40.4719"),
        FormField.text("Longitude", longitudeVar, "-3.5626"),
        FormField.text("Country (ISO code)", countryCodeVar, "ES")
      ),
      save,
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
      endpoints =
        CountryScopedList.Endpoints(AirportsApi.list(_), AirportsApi.search(_, _), AirportsApi.byCountry(_, _))
    )

  def apply(): HtmlElement = EntityCrudPage(listSpec(), createForm, editForm)

  def readOnly(): HtmlElement = EntityCrudPage.readOnly(listSpec())
}
