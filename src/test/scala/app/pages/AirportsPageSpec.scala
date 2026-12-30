package app.pages

import app.testkit.FakeBackend
import app.testkit.FakeRequest
import app.testkit.PageSpec
import org.scalajs.dom

import scala.concurrent.Future

class AirportsPageSpec extends PageSpec {

  private def airportJson(iata: String, name: String): String =
    s"""{"iata":"$iata","icaoCode":"LE$iata","name":"$name","city":"City","latitude":40.4719,"longitude":-3.5626}"""

  /** A full page, so that Next is enabled, whose rows say which list and page they come from. */
  private def fullPage(list: String, url: String): String = {
    val page = "page=(\\d+)".r.findFirstMatchIn(url).fold("none")(_.group(1))
    (1 to 20).map(i => airportJson(s"A$i", s"$list p$page")).mkString("[", ",", "]")
  }

  private def respond(request: FakeRequest): Future[(Int, String)] = Future.successful {
    request match {
      case FakeRequest("GET", url, _, _) if url.endsWith("/country") => 200 -> """{"code":"ES","name":"Spain"}"""
      case FakeRequest("GET", url, _, _) if url.contains("/countries/US/") => 200 -> fullPage("us", url)
      case FakeRequest("GET", url, _, _) if url.contains("/search?q=intl") => 200 -> fullPage("intl", url)
      case FakeRequest("GET", url, _, _) => 200 -> fullPage("all", url)
      case _ => 200 -> airportJson("MAD", "Saved")
    }
  }

  private def sent(backend: FakeBackend, method: String): Option[ujson.Value] =
    backend.requests.find(_.method == method).flatMap(_.body).map(ujson.read(_))

  private def fillNewAirport(root: dom.html.Element, latitude: String, longitude: String): Unit = {
    click(root, "+ Add")
    typeInto(formInput(root, "IATA"), "mad")
    typeInto(formInput(root, "Latitude"), latitude)
    typeInto(formInput(root, "Longitude"), longitude)
    click(root, "Save")
  }

  it("sends back the coordinates the backend requires when an airport is edited") {
    val backend = FakeBackend.install(respond)
    val root = renderRoot(AirportsPage())

    for {
      _ <- waitFor("the list")(rowsText(root).contains("all p1"))
      _ = clickRow(root, "A1")
      _ = click(root, "Save")
      _ <- waitFor("the update")(sent(backend, "PUT").isDefined)
    } yield {
      val body = sent(backend, "PUT").get.obj
      body.get("latitude").map(_.num) shouldBe Some(40.4719)
      body.get("longitude").map(_.num) shouldBe Some(-3.5626)
    }
  }

  it("sends the typed coordinates when an airport is created") {
    val backend = FakeBackend.install(respond)
    val root = renderRoot(AirportsPage())
    fillNewAirport(root, " 40.5 ", "-3")

    waitFor("the creation")(sent(backend, "POST").isDefined).map { _ =>
      val body = sent(backend, "POST").get.obj
      body("latitude").num shouldBe 40.5
      body("longitude").num shouldBe -3.0
    }
  }

  it("rejects coordinates that are missing, not a number or out of range, without calling the backend") {
    val backend = FakeBackend.install(respond)
    val root = renderRoot(AirportsPage())
    val invalid = List("" -> "0", "abc" -> "0", "90.1" -> "0", "0" -> "-180.1", "0" -> "NaN")

    invalid
      .foldLeft(Future.unit) {
        case (previous, (latitude, longitude)) =>
          previous.flatMap { _ =>
            fillNewAirport(root, latitude, longitude)
            waitFor(s"the error for ($latitude, $longitude)")(
              Option(root.querySelector(".detail-form .banner-error"))
                .exists(_.textContent.contains("must be a number"))
            ).map(_ => click(root, "Cancel"))
          }
      }
      .map(_ => sent(backend, "POST") shouldBe None)
  }

  it("asks the backend for each page of a name search") {
    val _ = FakeBackend.install(respond)
    val root = renderRoot(AirportsPage())
    val nameBox = toolbarBox(root, "Search airport")

    for {
      _ <- waitFor("the list")(rowsText(root).contains("all p1"))
      _ = typeInto(nameBox, "intl")
      _ <- waitFor("the search")(rowsText(root).contains("intl p1"))
      _ = click(root, "Next")
      _ <- waitFor("page 2 of the search")(rowsText(root).contains("intl p2"))
    } yield succeed
  }

  it("keeps paging through the country on screen after the name box is focused") {
    val _ = FakeBackend.install(respond)
    val root = renderRoot(AirportsPage())

    for {
      _ <- waitFor("the list")(rowsText(root).contains("all p1"))
      _ = typeInto(toolbarBox(root, "Country code"), "US")
      _ <- waitFor("the country's airports")(rowsText(root).contains("us p1"))
      _ = focus(toolbarBox(root, "Search airport"))
      _ = click(root, "Next")
      _ <- waitFor("page 2")(rowsText(root).contains("p2"))
    } yield rowsText(root) should include("us p2")
  }

  it("goes back to the plain list when the country box is cleared after a name search") {
    val _ = FakeBackend.install(respond)
    val root = renderRoot(AirportsPage())
    val countryBox = toolbarBox(root, "Country code")

    for {
      _ <- waitFor("the list")(rowsText(root).contains("all p1"))
      _ = typeInto(toolbarBox(root, "Search airport"), "intl")
      _ <- waitFor("the search")(rowsText(root).contains("intl p1"))
      _ = focus(countryBox)
      _ = typeInto(countryBox, "US")
      _ <- waitFor("the country's airports")(rowsText(root).contains("us p1"))
      _ = typeInto(countryBox, "")
      _ <- waitFor("another list")(!rowsText(root).contains("us p1"))
    } yield rowsText(root) should include("all p1")
  }
}
