package app.pages

import app.testkit.FakeBackend
import app.testkit.FakeRequest
import app.testkit.PageSpec

import scala.concurrent.Future

class AircraftPageSpec extends PageSpec {

  private def aircraftJson(registration: String, description: String): String =
    s"""{"registration":"$registration","typeCode":"B788","description":"$description","airlineIcao":"IBE"}"""

  /** A full page, so that Next is enabled, whose rows say which list and page they come from. */
  private def fullPage(list: String, url: String): String = {
    val page = "page=(\\d+)".r.findFirstMatchIn(url).fold("none")(_.group(1))
    (1 to 20).map(i => aircraftJson(s"EC-$i", s"$list p$page")).mkString("[", ",", "]")
  }

  private def respond(request: FakeRequest): Future[(Int, String)] = Future.successful {
    if (request.url.endsWith("/aircraft/EC-MIG")) 200 -> aircraftJson("EC-MIG", "the one")
    else if (request.url.contains("/airlines/IBE/")) 200 -> fullPage("ibe", request.url)
    else 200 -> fullPage("all", request.url)
  }

  it("goes back to the full list when the registration is cleared and searched again") {
    val _ = FakeBackend.install(respond)
    val root = renderRoot(AircraftPage())
    val registrationBox = toolbarBox(root, "Registration")

    for {
      _ <- waitFor("the list")(rowsText(root).contains("all p1"))
      _ = typeInto(registrationBox, "ec-mig")
      _ = click(root, "Search")
      _ <- waitFor("the aircraft")(rowsText(root).contains("the one"))
      _ = typeInto(registrationBox, "")
      _ = click(root, "Search")
      _ <- waitFor("the full list")(rowsText(root).contains("all p1"))
    } yield succeed
  }

  it("keeps paging through the airline on screen after the registration box is focused") {
    val _ = FakeBackend.install(respond)
    val root = renderRoot(AircraftPage())

    for {
      _ <- waitFor("the list")(rowsText(root).contains("all p1"))
      _ = typeInto(toolbarBox(root, "Airline ICAO"), "IBE")
      _ <- waitFor("the airline's aircraft")(rowsText(root).contains("ibe p1"))
      _ = focus(toolbarBox(root, "Registration"))
      _ = click(root, "Next")
      _ <- waitFor("page 2")(rowsText(root).contains("p2"))
    } yield rowsText(root) should include("ibe p2")
  }
}
