package app.pages

import app.testkit.FakeBackend
import app.testkit.FakeRequest
import app.testkit.PageSpec

import scala.concurrent.Future
import scala.concurrent.Promise

/** RoutesPage against a backend that answers, and not always in order. */
class RoutesPageAssociationsSpec extends PageSpec {

  private val routes =
    """[{"originIata":"MAD","destinationIata":"TFN","distanceKm":1740},
      | {"originIata":"MAD","destinationIata":"BCN","distanceKm":483}]""".stripMargin

  private def airlines(codes: String*): (Int, String) =
    200 -> codes.map(c => s"""{"icao":"$c","name":"$c"}""").mkString("[", ",", "]")

  it("doesn't open a route created slowly over the one selected meanwhile") {
    val creation = Promise[(Int, String)]()
    val backend = FakeBackend.install {
      case FakeRequest("POST", _, _, _) => creation.future
      case FakeRequest("GET", url, _, _) if url.endsWith("/airlines") => Future.successful(airlines())
      case _ => Future.successful(200 -> routes)
    }
    val root = renderRoot(RoutesPage())

    for {
      _ <- waitFor("the routes")(rowsText(root).contains("TFN"))
      _ = click(root, "+ Add")
      _ = typeInto(formInput(root, "Distance (km)"), "500")
      _ = click(root, "Save")
      _ <- waitFor("the creation")(backend.requests.exists(_.method == "POST"))
      _ = clickRow(root, "BCN")
      _ = creation.success(200 -> """{"originIata":"MAD","destinationIata":"LHR","distanceKm":1246}""")
      _ <- waitFor("the new row")(rowsText(root).contains("LHR"))
    } yield root.querySelector("tbody tr.selected").textContent should include("BCN")
  }

  it("keeps what was typed for a new route when + Add is clicked again") {
    val _ = FakeBackend.install(_ => Future.successful(200 -> routes))
    val root = renderRoot(RoutesPage())

    click(root, "+ Add")
    typeInto(formInput(root, "Distance (km)"), "500")
    click(root, "+ Add")

    formInput(root, "Distance (km)").value shouldBe "500"
  }
}
