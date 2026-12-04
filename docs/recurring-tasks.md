# Recurring tasks

## Goal

- Read this document and apply the steps to the project.
- Present the plan with coded, prioritized actions, to assess them and carry out the ones that add value, one commit each.

## Code review

- Apply SOLID as it fits Scala:
    - One responsibility per module and type.
    - Dependencies point inward (`App` → `pages` → `components` → `api` → `models`); a lower layer gets what it needs from above through a trait or a function (`Http.Auth`, `EntityListSpec`).
    - Small interfaces.
- Follow the official documentation of Scala 3, Scala.js, Laminar, sbt and Vite, for the versions the build uses.
- Use functional techniques where they make the code clearer:
    - Immutable values; state that changes lives in a Laminar `Var`.
    - Enums and case classes for every closed set of cases, instead of flags or strings, and no `case _` on the project's own enums.
    - `Option`, `Try` and `Future` combinators instead of `null`, `.get` or `throw`.
    - Higher-order functions and collection operations instead of index loops.
- Don't hide errors: a failed request has to look different from an empty result.
- Avoid deprecated libraries and APIs: the build must have no warnings.
- Avoid code duplication.

## Dependencies

- Follow the versioning policy in [CLAUDE.md](../CLAUDE.md#versioning-policy).
- See what can move: `sbt xdup`, `npm outdated`, `npm audit`, `python3 scripts/check_plugin_updates.py` and `python3 scripts/check_actions_updates.py`. The Friday workflow reports the same, plus Scala LTS, Node.js, sbt and scalafmt.
- Apply minor and patch bumps, then run the checks below. A major bump goes to Pending issues (DEP-n), not in the same commit.

## Checks

```
sbt scalafmtSbtCheck scalafmtCheckAll "scalafixAll --check" test fullLinkJS
npm run build
zizmor .github/
```

## Continuous integration

- Review the GitHub Actions workflows for efficiency and security, following the official GitHub Actions documentation; `zizmor .github/` must report no findings.

## Documentation and cleanup

- Update the documents with the current state of the work done in the session. Usage goes in the README, how the code is built in `CLAUDE.md`.
- Simplify the texts where possible.
- Check every external link in each document, so none points nowhere.
- Clean up what is no longer needed: local documents, test leftovers, files and artifacts.

## Pending issues

- **DEP-1: Vite 8.4.1.** Released on 2026-12-02 and held for the 7 days of the Dependabot cooldown. From 2026-12-09, merge Dependabot's PR or run `npm update vite`, and remove this entry.
- **AFP-12: no sample data behind the dev proxy.** With the backend down, Vite's proxy answers 502. `Http.loadFailure` takes any `ApiError` as the backend's answer, so the pages show "Error HTTP 502" and no sample data, against what the README says. Decide whether a gateway error (502, 503, 504) counts as unreachable.

## Last check

2026-12-04
