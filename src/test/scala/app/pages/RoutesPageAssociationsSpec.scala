package app.pages

import app.testkit.FakeBackend
import app.testkit.FakeRequest
import app.testkit.PageSpec
import org.scalajs.dom

import scala.concurrent.Future
import scala.concurrent.Promise

/** RoutesPage against a backend that answers, and not always in order. */
class RoutesPageAssociationsSpec extends PageSpec {

  private val routes =
    """[{"originIata":"MAD","destinationIata":"TFN","distanceKm":1740},
      | {"originIata":"MAD","destinationIata":"BCN","distanceKm":483}]""".stripMargin

  private def airlines(codes: String*): (Int, String) =
    200 -> codes.map(c => s"""{"icao":"$c","name":"$c"}""").mkString("[", ",", "]")

  private def chips(root: dom.html.Element): List[String] =
    toList(root.querySelectorAll(".chip")).map(_.textContent.take(3))

  it("ignores a slower, older list of a route's airlines") {
    val afterAdding = Promise[(Int, String)]()
    val afterRemoving = Promise[(Int, String)]()
    val lists = Iterator(Future.successful(airlines("IBE")), afterAdding.future, afterRemoving.future)
    val backend = FakeBackend.install {
      case FakeRequest("GET", url, _, _) if url.endsWith("/airlines") => lists.next()
      case FakeRequest("GET", _, _, _) => Future.successful(200 -> routes)
      case _ => Future.successful(204 -> "")
    }
    def listRequests: Int = backend.requests.count(r => r.method == "GET" && r.url.endsWith("/airlines"))
    val root = renderRoot(RoutesPage())

    for {
      _ <- waitFor("the routes")(rowsText(root).contains("TFN"))
      _ = clickRow(root, "TFN")
      _ <- waitFor("the airlines")(chips(root) == List("IBE"))
      _ = typeInto(toolbarBox(root, "Airline ICAO"), "AEA")
      _ = click(root, "Associate")
      _ <- waitFor("the reload after adding")(listRequests == 2)
      _ = click(root, "✕")
      _ <- waitFor("the reload after removing")(listRequests == 3)
      _ = afterRemoving.success(airlines("AEA"))
      _ <- waitFor("the newest list")(chips(root) == List("AEA"))
      _ = afterAdding.success(airlines("AEA", "IBE"))
      _ <- delay(50)
    } yield chips(root) shouldBe List("AEA")
  }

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
