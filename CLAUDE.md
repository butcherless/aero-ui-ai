# CLAUDE.md

## Project

Aviation admin panel SPA: **Scala 3 + Scala.js + Laminar**, served by **Vite**. Entities (Countries, Airports, Airlines, Aircraft, Flights, Flight Instances, Routes) and their fields follow the OpenAPI spec of the backend at `http://localhost:8080`. UI text is in English.

The backend's source is the sibling repo `../aero-hex-ai`. **That repo is read-only from here**: use it for reference (OpenAPI spec, workflows, versions, conventions), but never change files in it. Port anything useful into this repo.

The whole app sits behind login (`/api/v1/auth/login`). The backend has no roles yet, so any valid token gets full CRUD; the `/view/...` pages only preview a future restricted role and are not access control.

**The backend has no CORS support**, so `Http.baseUrl` is `""` and `vite.config.js` proxies `/api` to `http://localhost:8080`. Don't point `baseUrl` at an absolute URL; that brings the CORS failure back.

## Commands

```
sbt ~fastLinkJS                              # dev: compile in watch mode → target/js/fast/
npm install && npm run dev                   # dev: Vite at http://localhost:5173
sbt fullLinkJS && npm run build              # production build → dist/
sbt test                                     # full suite (ScalaTest under Node+jsdom)
sbt "testOnly app.components.EntityCrudPageSpec"   # single spec
sbt scalafmtSbt scalafmtAll scalafixAll      # format and lint
sbt scalafmtSbtCheck scalafmtCheckAll "scalafixAll --check"   # same check as CI
```

`scripts/start-dev.sh` runs both dev processes in the background (logs in `.dev-run/*.log`); `scripts/stop-dev.sh` stops them. Both recognise a process by its pid and its command line (`scripts/dev-process.sh`), since a pid alone may belong to another program after a reboot.

**Always run `sbt scalafmtSbt scalafmtAll scalafixAll` and commit the result before pushing**, because CI fails on any diff.

The app is linked as an ES module into `target/js/fast/` (`fastLinkJS`, served by the dev server) or `target/js/full/` (`fullLinkJS`, bundled by `vite build`), outside `public/`. `main.js` imports it through the `scalajs:` alias of `vite.config.js`, so Vite bundles and minifies it; Scala.js itself doesn't minify. Don't move the output back under `public/`, which Vite copies verbatim. Tests keep the script output that `JSDOMNodeJSEnv` needs.

## CI

- `.github/workflows/ci.yml` runs on every push/PR to `main`, except docs-only pushes: format/lint check, `sbt test`, `sbt fullLinkJS`, `npm run build`. Its conventions mirror `aero-hex-ai`.
- `.github/workflows/dependency-updates.yml` reports outdated dependencies on Fridays at 15:00 UTC or on a manual trigger, and changes nothing. `scripts/check_plugin_updates.py` and `scripts/check_actions_updates.py` are exact copies of the scripts in `aero-hex-ai`'s `bump-versions` skill, so their comments describe that repo's conventions. Refresh them by copying them again.
- Every action, `actions/*` included, is pinned to a commit SHA with the version in a trailing comment; Dependabot updates them. After editing a workflow or `dependabot.yml`, run `zizmor .github/` (`brew install zizmor`); it should report no findings.

## Versioning policy

Mirrors `aero-hex-ai`'s policy; check with its `bump-versions` skill (pass this repo as the project root).

- **Scala** — always the latest LTS (`project/Versions.scala`), never a mainline "Next" release.
- **JDK** — Java 21 LTS, locally and in CI. **Node** — the version in `ci.yml`.
- **sbt** — stay on the 1.x line (`project/build.properties`); a 2.x move is a deliberate migration. CI pins `sbt/setup-sbt`'s `sbt-runner-version` to the same 1.x version, because setup-sbt v1.5.15+ defaults to the sbt 2 runner; bump both together.
- **Direct deps and sbt plugins** — stable GA. Patch/minor bumps are free; majors need a release-notes read and passing compile + tests + `fullLinkJS`.
- **Dependabot** covers only GitHub Actions and npm (majors ignored for npm). Libraries, sbt plugins, sbt and scalafmt are checked manually with `bump-versions`.
- **Unused declarations** — every version in `project/Versions.scala` must be used by the build; delete an unused one rather than bump it.

`docs/design/` keeps the original images of the MartinAir logo: the sources, not served by the app, so nothing in the code references them. The one served is `public/martinair.png`. Don't delete them in a cleanup.

## Recurring tasks

`docs/recurring-tasks.md` lists the periodic review (code, dependencies, CI, documentation) and what is pending. When asked to apply it, present a coded, prioritized plan first.

## Architecture

Under `src/main/scala/app/`, bottom to top:

- **`api/Http.scala`** is the only code touching `dom.fetch`. It handles upickle (de)serialization, turns non-2xx into `Http.ApiError` (502, 503 and 504 into `Http.Unreachable`: the dev proxy answers 502 when the backend is down), and attaches the bearer token. It doesn't import `Session` or the router: `App.main` installs an `Http.Auth` that supplies `Session.token` and, on a 401 from any path except login, clears the session and redirects to login (unless the token has been replaced since the request was sent). **`api/*Api.scala`** has one thin module per entity plus `AuthApi`.
- **`auth/Session.scala`** holds the token, expiry and username, persisted to `localStorage`. `App.scala` gates the UI on `Session.isAuthenticated`: standalone `LoginPage` if false, `Layout` if true. `TopBar` shows the user, an exact-code lookup widget, and "Disconnect", which clears the session immediately (the server logout is best-effort and never blocks).
- **`models/Dtos.scala`** has case classes matching the OpenAPI schemas exactly. `AirportDto`/`AirlineDto` omit the country in GET responses even though create/update requires it. That's the real API shape. `AirportsApi.countryOf` looks up an airport's country; airlines have no such endpoint, so their edit form asks for the country again on every save.
- **`components/`** holds generic UI pieces:
  - `Layout`, `Sidebar` and `TopBar`: the frame around every page.
  - `MasterDetailShell`: the outer shell of every page (title, list panel, detail panel).
  - `EntityCrudPage`: the main one, a generic list/search/select/create/edit page, with `EntityCrudPage.readOnly` for `/view/...` and Flight Instances. Its search filters client-side *within the current page*; with `serverSearch = true` (Countries, Airports, Airlines) it also queries the backend. `EntityListSpec.fetchPage` takes the query first and returns how to fetch each page: read secondary filters in that first step, so Prev/Next keep paging through the list on screen.
  - `DetailPanel`: which form the detail panel shows, for `EntityCrudPage` and `RoutesPage`. Forms close through the `Handle` they're given, so a slow save can't close a form opened after it.
  - `PagedLoader`: the paginated loading and sample-data fallback behind every list. `EntityCrudPage` and `RoutesPage` both use it.
  - `LatestRequest`: "latest request wins", so a late response can't replace a newer one. Use it for any request the user can repeat before it answers; `PagedLoader`, `DetailPanel`, `TopBar` and `RoutesPage` do.
  - `EntityForm`: the shell of every create/edit form (heading, fields, error banner, buttons, saving state), built on `AsyncAction.run`.
  - `EntityTable`, `FormField`, `FormActions`, `Pagination`, and `DebouncedFilterInput` (the secondary filter box, distinct from `EntityCrudPage`'s own search).
  - `FormValues`: how a form reads a field (trimmed, upper-cased codes, blank as `None`).
- **`pages/*Page.scala`** has one page per entity, plus `LoginPage` and `ProfilePage` (links to the read-only previews). Countries, Airports, Airlines, Aircraft and Flights each define one `EntityListSpec` and pass it to both `EntityCrudPage(spec, createForm, editForm)` and `EntityCrudPage.readOnly(spec)`; Flight Instances only uses `readOnly`. `CountryScopedList` is the list behaviour Airports and Airlines share.
- **`router/AppRouter.scala`** is a dependency-free History API router. `Page` is an enum whose cases carry their path, and `fromPath` is derived from them. A new page needs a `Page` case with its path, a case in `App.scala`, and a link in `Sidebar.scala`.

**Pagination:** `list`, `search`, `byCountry` and `byAirline` in `*Api` fetch `Http.defaultPageSize` (20) per page; the backend caps `pageSize` at 100. Responses have no total count, so "Next" is enabled whenever the last fetch returned a full page.

**Read-only pages:** `Page.ViewCountries`/`ViewAirports`/`ViewAirlines`/`ViewAircraft`/`ViewFlights`/`ViewRoutes` render `EntityCrudPage.readOnly`/`RoutesPage.readOnly`. Flight Instances is already read-only, so it has no `/view` variant.

**Routes is hand-rolled, not `EntityCrudPage`:** it has create, list/search and airline-association endpoints, but no get-by-key/update/delete. Check which endpoints an entity supports before copying a pattern from another page. `RoutesPage` has two origin/destination filters usable together, because that endpoint supports combining them, and gets its pagination from `PagedLoader`.

**Backend stubs:** a route's airlines (list, associate, disassociate) and Flight Instances are stubs in the backend. Associating an airline answers 204 but saves nothing, so it not appearing afterwards isn't a frontend bug. `../aero-hex-ai/docs/api/endpoint-status.md` has the current status.

**The sample-data fallback is intentional:** when the backend is unreachable, each page shows hardcoded samples with a visible `Http.backendUnreachableMessage` banner, so the app can be demoed without a backend. Any other failure (`ApiError`, a response that doesn't decode) shows its error and no samples. Don't remove the samples or suppress the banner.

## Testing

There's no official Laminar testing library, so the suite mirrors Laminar's unpublished setup with ScalaTest + `com.raquo::domtestutils` under Node+jsdom (`scalajs-env-jsdom-nodejs` in `project/plugins.sbt`, plus the `jsdom` npm package). Specs live under `src/test/scala/app/`, in the package of what they test.

- `testkit/LaminarMountSpec`/`LaminarAsyncMountSpec` mount elements with Laminar's `render(...)`, not domtestutils' `mount()`, which doesn't activate Signal/Var reactivity.
- Don't introduce domtestutils' `expectNode(...)`: it needs glue that only exists in Laminar's unpublished test sources.
- jsdom has no `fetch`, so by default every request under test fails as an unreachable backend. `RoutesPageSpec`, `LoginPageSpec` and `TopBarQuickLookupSpec` rely on that.
- To test a page against a backend that answers, extend `testkit/PageSpec` and install a `testkit/FakeBackend`: it stands in for `fetch`, records the requests, and can hold a response back to test late ones (see `AirportsPageSpec`). `PageSpec` uninstalls it after each test.
