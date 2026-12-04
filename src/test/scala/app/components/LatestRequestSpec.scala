package app.components

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

class LatestRequestSpec extends AnyFunSpec with Matchers {

  it("only counts the most recently started request as the latest") {
    val requests = LatestRequest()
    val first = requests.start()
    first() shouldBe true

    val second = requests.start()
    first() shouldBe false
    second() shouldBe true
  }

  it("leaves no request as the latest after a cancel") {
    val requests = LatestRequest()
    val pending = requests.start()

    requests.cancel()

    pending() shouldBe false
  }
}
