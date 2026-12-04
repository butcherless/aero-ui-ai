package app.components

/** Keeps a slow response to an earlier request (an older debounced search, a double click on Next) from overwriting
  * what a newer one showed: only the most recent request's response is wanted.
  */
final class LatestRequest {

  private var latestId = 0

  /** Starts a request, superseding the earlier ones. The returned check says whether it is still the latest. */
  def start(): () => Boolean = {
    latestId += 1
    val id = latestId
    () => id == latestId
  }

  /** Supersedes every request without starting one: what was asked for no longer matters. */
  def cancel(): Unit = latestId += 1
}
