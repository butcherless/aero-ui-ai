package app.api

import app.models.*

import scala.concurrent.Future

object AirportsApi {
  private val base = "/api/v1/airports"

  def list(page: Int = 1): Future[List[AirportDto]] =
    Http.getJsonList[AirportDto](
      base + Http.paged(page)
    )

  def search(q: String, page: Int = 1): Future[List[AirportDto]] =
    Http.getJsonList[AirportDto](s"$base/search" + Http.paged(page, "q" -> Some(q)))

  def byCountry(code: String, page: Int = 1): Future[List[AirportDto]] =
    Http.getJsonList[AirportDto](
      Http.path("/api/v1/countries", code, "airports") +
        Http.paged(page)
    )

  def get(iata: String): Future[AirportDto] =
    Http.getJson[AirportDto](Http.path(base, iata))

  def create(req: CreateAirportRequest): Future[AirportDto] =
    Http.postJson[CreateAirportRequest, AirportDto](base, req)

  def update(iata: String, req: UpdateAirportRequest): Future[AirportDto] =
    Http.putJson[UpdateAirportRequest, AirportDto](Http.path(base, iata), req)

  def delete(iata: String): Future[Unit] =
    Http.deleteReq(Http.path(base, iata))

  def countryOf(iata: String): Future[CountryDto] =
    Http.getJson[CountryDto](Http.path(base, iata, "country"))
}
