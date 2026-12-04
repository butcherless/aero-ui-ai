package app.api

import app.models.*

import scala.concurrent.Future

object CountriesApi {
  private val base = "/api/v1/countries"

  def list(name: Option[String] = None, page: Int = 1): Future[List[CountryDto]] =
    Http.getJsonList[CountryDto](
      base + Http.paged(page, "name" -> name)
    )

  def get(code: String): Future[CountryDto] =
    Http.getJson[CountryDto](Http.path(base, code))

  def create(req: CreateCountryRequest): Future[CountryDto] =
    Http.postJson[CreateCountryRequest, CountryDto](base, req)

  def update(code: String, req: UpdateCountryRequest): Future[CountryDto] =
    Http.putJson[UpdateCountryRequest, CountryDto](Http.path(base, code), req)

  def delete(code: String): Future[Unit] =
    Http.deleteReq(Http.path(base, code))
}
