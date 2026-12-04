import org.scalajs.jsenv.jsdomnodejs.JSDOMNodeJSEnv
import Dependencies.*

addCommandAlias("xdup", "dependencyUpdates")
addCommandAlias("fmt", "scalafmtAll")

// Reload the build automatically when project/*.scala or build.sbt change, instead of
// just warning and requiring a manual `reload`.
Global / onChangedBuildSource := ReloadOnSourceChanges

ThisBuild / scalaVersion := Versions.scala3

ThisBuild / scalacOptions := Seq(
  "-encoding",
  "utf8",
  "-deprecation",
  "-feature",
  "-unchecked",
  "-Wunused:all" // required by scalafix's RemoveUnused rule
)

lazy val root = project
  .in(file("."))
  .enablePlugins(ScalaJSPlugin)
  .settings(
    name := "aero-ui-ai",
    scalaJSUseMainModuleInitializer := true,

    // The app links as an ES module outside public/, so Vite bundles and minifies it (Scala.js no longer does the
    // latter itself). Only the app's link tasks: tests keep the default script output, which JSDOMNodeJSEnv needs.
    Compile / fastLinkJS / scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)),
    Compile / fullLinkJS / scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)),
    // Fixed paths, without the Scala version in them, because vite.config.js points here. One each: sharing one,
    // fullLinkJS skipped writing when its inputs hadn't changed, leaving fastLinkJS's output in the production build.
    Compile / fastLinkJS / scalaJSLinkerOutputDirectory := baseDirectory.value / "target" / "js" / "fast",
    Compile / fullLinkJS / scalaJSLinkerOutputDirectory := baseDirectory.value / "target" / "js" / "full",

    // Run tests under Node + jsdom so DOM-touching specs (mounting Laminar elements) can execute
    jsEnv := new JSDOMNodeJSEnv(),

    semanticdbEnabled := true, // required by scalafix
    semanticdbVersion := scalafixSemanticdb.revision,

    libraryDependencies ++= Seq(laminar, scalaJsDom, upickle, macrotaskExecutor) ++ commonTest
  )
