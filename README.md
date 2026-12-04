# aero-ui-ai

[![CI](https://github.com/butcherless/aero-ui-ai/actions/workflows/ci.yml/badge.svg)](https://github.com/butcherless/aero-ui-ai/actions/workflows/ci.yml)

Aviation admin panel (reactive SPA) built with **Scala 3 + Scala.js + Laminar**, driven by the `Aviation Hexagonal API` OpenAPI spec.

## What it does

Each entity page (Countries, Airports, Airlines, Aircraft, Flights, Flight Instances, Routes) tries the real backend first and falls back to sample data with a visible banner if it's unreachable, so the UI is fully demoable without a live backend. List pages fetch 20 items per page with Previous/Next pagination.

The whole app sits behind login. The backend has no roles/permissions module yet, so every logged-in user gets full CRUD; the read-only pages under `/view/...` (linked from Profile) exist only as a preview of a future restricted "Viewer" role, not as real access control.

The backend itself has no CORS support, so `vite.config.js` proxies `/api` requests to `http://localhost:8080` and the app talks to that proxy (same-origin) rather than the backend directly — see "Running in development" below.

## Requirements

- JDK 21
- sbt 1.x
- Node.js ^22.22.2, ^24.15.0 or >=26 (required by jsdom, for the tests; CI uses 26)

## Running in development

Terminal 1 — compiles Scala.js in watch mode, writing to `target/js/fast/`:

```
sbt ~fastLinkJS
```

Terminal 2 — installs JS dependencies and starts Vite:

```
npm install
npm run dev
```

Open http://localhost:5173 — every Scala code change recompiles (terminal 1) and Vite reloads the page automatically.

Instead of two terminals, `scripts/start-dev.sh` runs both processes in the background (logs in `.dev-run/*.log`) and `scripts/stop-dev.sh` stops them.

For the app to show real data, the backend must be running at `http://localhost:8080`; Vite's dev-server proxy forwards `/api/*` there (see `vite.config.js`) so browser requests stay same-origin, since the backend itself doesn't send CORS headers. Without a reachable backend, each page falls back to sample data with a banner.

## Production build

```
sbt fullLinkJS
npm run build
```

Output lands in `dist/`.

## Tests

```
sbt test
```

They run under Node + jsdom, so `npm install` has to run first. [CLAUDE.md](CLAUDE.md#testing) describes how they're written.

## Code style

```
sbt scalafmtSbt        # format the build (*.sbt, project/*.scala)
sbt scalafmtAll        # format
sbt scalafixAll         # apply lint rules (unused imports, import ordering)
sbt scalafmtSbtCheck scalafmtCheckAll    # CI-style check, no changes
sbt "scalafixAll --check"
```

## Continuous Integration

`.github/workflows/ci.yml` runs on every push and PR to `main`, except docs-only pushes: format/lint check, `sbt test`, `sbt fullLinkJS`, then `npm run build`. `dependency-updates.yml` reports outdated dependencies every Friday.

## Code layout

The module map is in [CLAUDE.md](CLAUDE.md#architecture).

## Suggested next steps

- **More advanced routing**: if you need route params or query strings, swap `AppRouter` for [Waypoint](https://github.com/raquo/Waypoint) (same family as Laminar, same author).
- **Consuming existing JS libraries** (charts, grids, date pickers): use [ScalablyTyped](https://scalablytyped.org/) to generate typed facades automatically from their TypeScript types.
- **Sharing DTOs with a Scala backend**: use `sbt-crossproject` to cross-compile the `models` package for both JVM and Scala.js instead of hand-maintaining two copies.
