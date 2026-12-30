package app.auth

import app.models.LoginResponse
import org.scalajs.dom
import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers
import upickle.default.write

import scala.scalajs.js

class SessionSpec extends AnyFunSpec with Matchers {

  /** Makes `window.localStorage` throw, as a browser set to block all site data does. */
  private def withBlockedStorage(test: => Unit): Unit = {
    val original = js.Object.getOwnPropertyDescriptor(dom.window, "localStorage")
    val blocked = js.Dynamic.literal(
      configurable = true,
      get = (() => js.special.`throw`(new js.Error("SecurityError"))): js.Function0[Any]
    )
    js.Object.defineProperty(dom.window, "localStorage", blocked.asInstanceOf[js.PropertyDescriptor])
    try test
    finally {
      val _ = js.Object.defineProperty(dom.window, "localStorage", original)
    }
  }

  describe("store / clear") {
    it("stores the token, tokenType, username, and a computed expiresAt, then clears them") {
      Session.store("admin", LoginResponse("tok-123", "Bearer", 3600))

      Session.token shouldBe Some("tok-123")
      val data = Session.sessionVar.now().get
      data.username shouldBe "admin"
      data.tokenType shouldBe "Bearer"
      data.expiresAt should be > System.currentTimeMillis()

      Session.clear()
      Session.token shouldBe None
      Session.sessionVar.now() shouldBe None
    }
  }

  describe("clear") {
    it("removes its own session from storage") {
      Session.store("admin", LoginResponse("tok-mine", "Bearer", 3600))
      Session.clear()
      dom.window.localStorage.getItem("aero-ui-session") shouldBe null
    }

    it("keeps the session another tab has stored since") {
      Session.store("admin", LoginResponse("tok-old", "Bearer", 3600))
      val newer = SessionData("tok-new", "Bearer", "admin", expiresAt = System.currentTimeMillis() + 60000)
      dom.window.localStorage.setItem("aero-ui-session", write(newer))

      Session.clear()

      Session.token shouldBe None
      Session.loadFromStorage() shouldBe Some(newer)
      dom.window.localStorage.removeItem("aero-ui-session")
    }
  }

  describe("when the browser blocks storage") {
    it("works in memory") {
      withBlockedStorage {
        Session.loadFromStorage() shouldBe None
        Session.store("admin", LoginResponse("tok-123", "Bearer", 3600))
        Session.token shouldBe Some("tok-123")
        Session.clear()
        Session.token shouldBe None
      }
    }
  }

  describe("loadFromStorage") {
    it("discards an already-expired stored session") {
      val expired = SessionData("tok", "Bearer", "admin", expiresAt = System.currentTimeMillis() - 1000)
      dom.window.localStorage.setItem("aero-ui-session", write(expired))

      Session.loadFromStorage() shouldBe None

      dom.window.localStorage.removeItem("aero-ui-session")
    }

    it("keeps a session that hasn't expired yet") {
      val valid = SessionData("tok", "Bearer", "admin", expiresAt = System.currentTimeMillis() + 60000)
      dom.window.localStorage.setItem("aero-ui-session", write(valid))

      Session.loadFromStorage() shouldBe Some(valid)

      dom.window.localStorage.removeItem("aero-ui-session")
    }
  }
}
