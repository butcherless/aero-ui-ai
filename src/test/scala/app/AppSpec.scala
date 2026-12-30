package app

import app.auth.Session
import app.models.LoginResponse
import app.router.AppRouter
import app.router.Page
import app.testkit.LaminarMountSpec
import org.scalajs.dom

class AppSpec extends LaminarMountSpec {

  it("starts every login with a new page, without the previous session's text") {
    AppRouter.pageVar.set(Page.Airports)
    Session.store("a", LoginResponse("tok-a", "Bearer", 3600))
    val root = renderRoot(App.root())
    def searchBox: dom.html.Input = root.querySelector(".search-input").asInstanceOf[dom.html.Input]

    searchBox.value = "mad"
    searchBox.dispatchEvent(new dom.Event("input"))
    Session.clear()
    root.querySelector(".login-page") should not be null

    Session.store("b", LoginResponse("tok-b", "Bearer", 3600))
    searchBox.value shouldBe ""

    Session.clear()
    AppRouter.pageVar.set(Page.Countries)
  }
}
