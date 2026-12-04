package app.pages

import app.api.Http
import app.testkit.LaminarMountSpec
import org.scalajs.dom

class LoginPageSpec extends LaminarMountSpec {

  /** Http reads the token synchronously once per request, so counting the reads counts the requests. */
  private final class CountingAuth extends Http.Auth {
    var requests = 0
    def token: Option[String] = { requests += 1; None }
    def onUnauthorized(): Unit = ()
  }

  private def typeInto(input: dom.html.Input, text: String): Unit = {
    input.value = text
    input.dispatchEvent(new dom.Event("input"))
    ()
  }

  private def pressEnter(input: dom.html.Input): Unit = {
    input.dispatchEvent(
      new dom.KeyboardEvent(
        "keydown",
        new dom.KeyboardEventInit {
          key = "Enter"
          bubbles = true
        }
      )
    )
    ()
  }

  it("sends one login request when Enter is pressed again before the first one answers") {
    val auth = CountingAuth()
    Http.install(auth)
    try {
      val root = renderRoot(LoginPage())
      val inputs = toList(root.querySelectorAll("input")).map(_.asInstanceOf[dom.html.Input])
      inputs.zip(List("admin", "secret")).foreach(typeInto)

      pressEnter(inputs.last)
      pressEnter(inputs.last)

      auth.requests shouldBe 1
    } finally Http.install(Http.Auth.anonymous)
  }
}
