package app.api

import app.models.*

import scala.concurrent.Future

/** Routes are identified by (originIata, destinationIata); `list` supports an optional exact-3-letter `origin`/
  * `destination` filter, independently or combined — combining both returns at most one match, still as a list, empty
  * if that pair doesn't exist. There's still no get-by-key/update/delete for the route entity itself, only create, this
  * list/search endpoint, and the airline-association sub-resource endpoints.
  */
object RoutesApi {
  private val base = "/api/v1/routes"

  def list(origin: Option[String] = None, destination: Option[String] = None, page: Int = 1): Future[List[RouteDto]] =
    Http.getJsonList[RouteDto](
      base + Http.paged(page, "origin" -> origin, "destination" -> destination)
    )

  def create(req: CreateRouteRequest): Future[RouteDto] =
    Http.postJson[CreateRouteRequest, RouteDto](base, req)

  def airlinesOperating(origin: String, destination: String): Future[List[AirlineDto]] =
    Http.getJsonList[AirlineDto](Http.path(base, origin, destination, "airlines"))

  def associateAirline(origin: String, destination: String, icao: String): Future[Unit] =
    Http.postEmptyReq(Http.path(base, origin, destination, "airlines", icao))

  def disassociateAirline(origin: String, destination: String, icao: String): Future[Unit] =
    Http.deleteReq(Http.path(base, origin, destination, "airlines", icao))
}
