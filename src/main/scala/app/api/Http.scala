package app.api

import app.models.HttpErrorResponse
import org.scalajs.dom
import org.scalajs.dom.HttpMethod
import org.scalajs.dom.RequestInit
import upickle.default.Reader
import upickle.default.Writer
import upickle.default.read
import upickle.default.write

import scala.concurrent.ExecutionContext
import scala.concurrent.Future
import scala.scalajs.js
import scala.util.Failure
import scala.util.Try
import scala.util.control.NonFatal

/** Thin wrapper around the Fetch API talking to the aviation backend described in openapi.yaml. */
object Http {

  // Relative, not absolute: the backend has no CORS support, so requests go through the Vite
  // dev-server proxy (see vite.config.js) to stay same-origin from the browser's point of view.
  val baseUrl = ""

  /** Default page size for list endpoints (the backend accepts 1-100, defaulting to 20 itself). */
  val defaultPageSize = 20

  /** What to say when the backend couldn't be reached at all. */
  val unreachableMessage: String = "Could not connect to the backend (http://localhost:8080)."

  /** Shown by every entity page's initial-load failure banner when the backend genuinely couldn't be reached at all
    * (DNS/connection failure, no `fetch` global, etc.) — as opposed to `loadFailure`'s `ApiError` case, where the
    * backend answered, just not with what was asked for.
    */
  val backendUnreachableMessage: String = s"$unreachableMessage Showing sample data."

  // Not ExecutionContext.global: in Scala.js that runs callbacks as JS microtasks, which can starve I/O, timers and UI
  // rendering, and Scala.js deprecated it in 1.8. MacrotaskExecutor is the replacement the Scala.js docs recommend.
  given ExecutionContext = org.scalajs.macrotaskexecutor.MacrotaskExecutor

  /** What Http needs from the auth layer: the bearer token to send, and what to do when the session turns out to be
    * invalid. `App` installs the real one at startup, so this low-level module doesn't depend on `Session` or the
    * router.
    */
  trait Auth {
    def token: Option[String]
    def onUnauthorized(): Unit
  }

  object Auth {
    val anonymous: Auth = new Auth {
      def token: Option[String] = None
      def onUnauthorized(): Unit = ()
    }
  }

  private var auth: Auth = Auth.anonymous

  def install(newAuth: Auth): Unit = auth = newAuth

  /** Raised for any non-2xx response but a gateway error (see `Unreachable`), carrying the backend's own error message
    * when it sends one.
    */
  final case class ApiError(status: Int, message: String) extends RuntimeException(message)

  /** A gateway in front of the backend answering that it couldn't reach it, as Vite's dev proxy does with a 502. It is
    * not the backend's answer, so it counts as unreachable, like a request that fails outright.
    */
  final case class Unreachable(status: Int) extends RuntimeException(unreachableMessage)

  /** What a non-2xx response fails with. */
  private[api] def failureOf(status: Int, text: String): RuntimeException = status match {
    case 502 | 503 | 504 => Unreachable(status)
    case _ => ApiError(status, extractMessage(text).getOrElse(s"Error HTTP $status"))
  }

  /** A 2xx response whose body isn't what the endpoint promises: the backend is up, but the two don't agree. */
  final case class DecodingError(cause: Throwable)
      extends RuntimeException("The backend sent a response this app can't read.", cause)

  private[api] def decode[T: Reader](text: String): Future[T] =
    Future.fromTry(Try(read[T](text)).recoverWith { case NonFatal(ex) => Failure(DecodingError(ex)) })

  /** What an entity page's initial-load failure banner should show, and whether it's meaningful to fall back to sample
    * data. `useSampleData` is the key distinction: a real HTTP error response (ApiError) means the backend is up and is
    * truthfully telling us there's nothing to show for this request (e.g. "Country not found: AA") — substituting
    * unrelated sample rows there would misrepresent an empty result as data. The same goes for a DecodingError: the
    * backend answered. Only a backend that can't be reached at all (a network failure, or `Unreachable`) warrants the
    * sample-data fallback that keeps the app demoable.
    */
  final case class LoadFailure(message: String, useSampleData: Boolean)

  /** What to show for a failed request: the backend's own message, that its response can't be read, or that it couldn't
    * be reached.
    */
  def errorMessage(ex: Throwable): String = ex match {
    case ApiError(_, message) => message
    case error: DecodingError => error.getMessage
    case _ => unreachableMessage
  }

  def loadFailure(ex: Throwable): LoadFailure = ex match {
    case _: ApiError | _: DecodingError => LoadFailure(errorMessage(ex), useSampleData = false)
    case _ => LoadFailure(backendUnreachableMessage, useSampleData = true)
  }

  // Wrapped in Future(...) so a synchronous throw from dom.fetch itself (e.g. no `fetch` global at
  // all, as under plain jsdom) becomes a failed Future like every other error case, instead of an
  // uncaught exception escaping straight out of whatever click handler triggered the call.
  //
  // The token is a parameter, not read in here, because it has to be the one held at call time — see `call`.
  private def rawRequest(
      method: HttpMethod,
      path: String,
      body: Option[String],
      token: Option[String]
  ): Future[(Int, String)] = {
    val headers = js.Dictionary("Content-Type" -> "application/json")
    token.foreach(t => headers("Authorization") = s"Bearer $t")

    Future {
      val init = new RequestInit {}
      init.method = method
      init.headers = headers
      body.foreach(b => init.body = b)
      dom.fetch(baseUrl + path, init)
    }.flatMap(_.toFuture).flatMap(resp => resp.text().toFuture.map(text => (resp.status, text)))
  }

  // Falls back to the raw body when it isn't the {message, errors} JSON shape — every endpoint's
  // Tapir-level validation errors (bad path/query param, missing header) come back as plain text,
  // not JSON, and that text is worth keeping rather than discarding into a generic "Error HTTP $status".
  private def extractMessage(text: String): Option[String] =
    if (text.trim.isEmpty) None
    else Try(read[HttpErrorResponse](text).message).toOption.orElse(Some(text.trim))

  private val loginPath = "/api/v1/auth/login"

  private def call(method: HttpMethod, path: String, body: Option[String]): Future[String] = {
    // Read synchronously, before any Future: TopBar's disconnect fires the logout call and clears the session on the
    // very next line, so reading it later would send the request with no Authorization header at all.
    val token = auth.token
    rawRequest(method, path, body, token).flatMap {
      case (status, text) if status >= 200 && status < 300 => Future.successful(text)
      case (status, text) =>
        // A 401 from anywhere except login itself means the session is no longer valid (missing,
        // expired, or invalid token), handled in this one central place rather than at every call
        // site. Login's own 401 is a "wrong password" event, not a "session died" event, and must
        // surface as an inline form error instead.
        // Nor does a late 401 for a token that has been replaced since say anything about the new one.
        if (status == 401 && path != loginPath && token == auth.token) auth.onUnauthorized()
        Future.failed(failureOf(status, text))
    }
  }

  def get(path: String): Future[String] = call(HttpMethod.GET, path, None)
  def post(path: String, body: String): Future[String] = call(HttpMethod.POST, path, Some(body))
  def postEmpty(path: String): Future[String] = call(HttpMethod.POST, path, None)
  def put(path: String, body: String): Future[String] = call(HttpMethod.PUT, path, Some(body))
  def delete(path: String): Future[String] = call(HttpMethod.DELETE, path, None)

  def getJson[T: Reader](path: String): Future[T] = get(path).flatMap(decode[T])
  def getJsonList[T: Reader](path: String): Future[List[T]] = get(path).flatMap(decode[List[T]])
  def postJson[Req: Writer, Res: Reader](path: String, body: Req): Future[Res] =
    post(path, write(body)).flatMap(decode[Res])
  def putJson[Req: Writer, Res: Reader](path: String, body: Req): Future[Res] =
    put(path, write(body)).flatMap(decode[Res])
  def deleteReq(path: String): Future[Unit] = delete(path).map(_ => ())
  def postEmptyReq(path: String): Future[Unit] = postEmpty(path).map(_ => ())

  /** `query` plus the `page`/`pageSize` pair every paginated list endpoint takes, at `defaultPageSize`. */
  def paged(page: Int, params: (String, Option[String])*): String =
    query(params ++ Seq("page" -> Some(page.toString), "pageSize" -> Some(defaultPageSize.toString))*)

  /** `base` followed by `segments`, each URL-encoded, so a code typed by the user can't add path levels, a query or a
    * fragment. `base` is a literal path, appended to as it is.
    */
  def path(base: String, segments: String*): String = base + segments.map(s => "/" + encodeSegment(s)).mkString

  // A browser resolves "." and ".." segments, percent-encoded or not, so those are encoded twice: the backend then
  // receives a code that matches nothing, instead of the request moving to another path.
  private def encodeSegment(segment: String): String =
    if (segment == "." || segment == "..") segment.replace(".", "%252E")
    else js.URIUtils.encodeURIComponent(segment)

  /** Builds a `?k=v&k2=v2` query string, dropping empty/absent values. */
  def query(params: (String, Option[String])*): String = {
    val pairs = params.collect {
      case (k, Some(v)) if v.nonEmpty =>
        s"$k=${js.URIUtils.encodeURIComponent(v)}"
    }
    if (pairs.isEmpty) "" else "?" + pairs.mkString("&")
  }
}
