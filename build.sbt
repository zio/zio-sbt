import Versions._
import _root_.zio.sbt.githubactions.{DependabotConfig, DependabotGroup, DependabotUpdate, DependencyBot, Step}

sbtPlugin         := true
publishMavenStyle := true

enablePlugins(ZioSbtEcosystemPlugin, ZioSbtCiPlugin)

// Run the sbt-plugin scripted tests from the plain `test` task. A command
// alias like `addCommandAlias("test", "scripted")` is not enough: the `+`
// cross command runs the `test` *task* directly without expanding command
// aliases, so CI's `sbt +test` used to skip the scripted tests entirely.
// `SbtPlugin`'s own default for `pluginCrossBuild / sbtVersion` maps the Scala-3 axis to
// `sbtVersion.value`, i.e. whatever sbt is *currently running the build* - correct only when the
// meta-build itself has moved to sbt 2.x. Since this repo's meta-build stays on sbt 1.13.0 (see
// project/build.properties) while its plugins dual-cross-build for sbt-2.x consumers, the
// Scala-3 axis must instead be pinned to a real sbt 2.x release explicitly.
lazy val Sbt2Version = "2.1.4"

lazy val pluginCrossBuildSettings = Seq(
  // Only overridden for the Scala-3 axis; every other axis falls through to whatever
  // `SbtPlugin`'s own default (or anything else already in the settings sequence) already
  // computed, rather than a value hardcoded here that could drift out of sync with it.
  pluginCrossBuild / sbtVersion := {
    if (scalaBinaryVersion.value == "3") Sbt2Version
    else (pluginCrossBuild / sbtVersion).value
  }
)

// Scala 3.8+ (see project/Versions.scala) rejects `-release:11`, the flag `stdSettings()` bakes in
// from its `javaPlatform` *parameter* default (a plain String captured at settings-definition time,
// not a dynamic key read, so overriding the `javaPlatform` SettingKey itself has no effect on it).
// Scoped to the Scala-3 axis only by rewriting `scalacOptions` after the fact - the sbt-1.x/2.12 axis
// keeps its existing `-release:11` untouched.
// Lets the Scala 2 axes accept the Scala 3 syntax (`?` wildcards, `&`, `xs*` splices) that the sources shared with the
// Scala 3 axis use, so that Scala 3 doesn't warn about the old syntax. This build's own setting rather than one of
// `stdSettings()`, which the projects using zio-sbt get as well.
lazy val scala2Source3Settings = Seq(
  scalacOptions := {
    val opts = scalacOptions.value
    if (scalaBinaryVersion.value.startsWith("2.")) opts.filterNot(_.startsWith("-Xsource:")) :+ "-Xsource:3"
    else opts
  }
)

// `stdSettings()` turns warnings into errors in CI on Scala 2.12 only (`scala3Settings` removes `-Xfatal-warnings` again
// on Scala 3), so do it on the other Scala versions of this build as well. Only in CI, like `stdSettings()`, so that
// Scalafix can still remove unused imports locally.
lazy val fatalWarningsInCiSettings = Seq(
  scalacOptions ++= {
    if (sys.env.contains("CI") && scalaBinaryVersion.value != "2.12") Seq("-Werror") else Seq()
  }
)

lazy val scala3JavaPlatformSettings = Seq(
  scalacOptions := {
    val opts = scalacOptions.value
    if (scalaBinaryVersion.value == "3") opts.filterNot(_.startsWith("-release:")) :+ "-release:17"
    else opts
  }
)

lazy val scriptedTestSettings = Seq(
  scriptedLaunchOpts := {
    scriptedLaunchOpts.value ++
      Seq("-Xmx1024M", "-Dplugin.version=" + version.value)
  },
  scriptedBufferLog := false,
  // Scripted fixtures are sbt-1.x consumers today, so only run them on the 2.12 axis; running
  // them again under `++3.3.8` would just re-exercise the same sbt-1.x fixtures a second time.
  Test / test := Def.taskDyn {
    if (scalaBinaryVersion.value == "3") Def.task(()) else scripted.toTask("")
  }.value
)

inThisBuild(
  List(
    name               := "ZIO SBT",
    startYear          := Some(2022),
    scalaVersion       := Scala212,
    crossScalaVersions := Seq(scalaVersion.value),
    developers         := List(
      Developer("khajavi", "Milad Khajavi", "khajavi@gmail.com", url("https://github.com/khajavi"))
    ),
    ciEnabledBranches := Seq("main"),
    // The docs site already has NETLIFY_AUTH_TOKEN/NETLIFY_SITE_ID secrets configured, so this
    // repo dogfoods deploy previews for its own Docusaurus site (website/build).
    ciEnableDeployPreview := true,
    // Compiles the Scaladoc examples of every module (zio-sbt-scaladoc, loaded from project/build.sbt).
    ciCheckScaladocExamples := true,
    // Run the website steps in a `build-website` job beside `build` instead of after the compile steps.
    ciSeparateWebsiteBuildJob := true,
    // Dependabot and Renovate PRs here already have hand-written regenerate workflows
    // (dependabot-/renovate-regenerate-workflows.yml) that first sync V.scala, the source of the
    // action pins; the generic generated one would just fight them by regenerating from a stale V.scala.
    ciEnableRegenerateWorkflows := false,
    // The README-update PR is opened by the ZIO Assistant app (see `update-readme` in ci.yml), not
    // by a dependency bot, so without this `auto-merge.yml` skips it and it sits until merged by hand.
    ciDependencyUpdateBots := Seq(
      DependencyBot.Dependabot,
      DependencyBot.Renovate,
      DependencyBot.ScalaSteward("zio-scala-steward"),
      DependencyBot.Custom("zio-assistant[bot]")
    ),
    // Labels pull requests with the modules they change. The labels have to exist in the repository, see
    // `ciPrintLabelCommands`.
    ciEnableLabeler := true,
    // GitHub Actions versions are pinned in zio-sbt-githubactions' `V.scala` and baked into the generated
    // workflows; `dependabot-regenerate-workflows.yml` syncs each Dependabot PR back to `V.scala`, so here
    // Dependabot has to bump the generated workflows.
    ciDependabotExcludeGenerated := false,
    // The Docusaurus site under website/ is built with npm; Docusaurus and its peer packages are
    // grouped so they always move together in a single PR.
    ciDependabotConfig := DependabotConfig(
      Seq(
        DependabotUpdate("github-actions"),
        DependabotUpdate(
          "npm",
          directory = "/website",
          openPullRequestsLimit = Some(5),
          groups = Seq(
            DependabotGroup(
              "docusaurus",
              patterns = Seq("@docusaurus/*", "@mdx-js/*", "react", "react-dom", "prism-react-renderer", "clsx")
            ),
            DependabotGroup("website-minor-and-patch", updateTypes = Seq("minor", "patch"))
          )
        )
      )
    )
  )
)

// `ciCheckArtifactsBuildSteps` comes from `ZioSbtCiPlugin.buildSettings`, which is a ThisBuild-
// scoped (not per-project) setting; `generateGithubWorkflowTask` reads it unscoped from within
// another ThisBuild-scoped setting, so an override placed inside `root`'s own `.settings(...)`
// (project scope) is silently never read - it must be scoped to `ThisBuild` explicitly here.
//
// `+publishLocal` (the default `ciCheckArtifactsBuildSteps` step) already publishes every
// cross-built module's sbt-2.x/Scala-3 artifacts, so this step just proves a real sbt 2.x
// process can resolve and use them - the `-sbt2` scripted fixtures added alongside the existing
// sbt-1.x ones in zio-sbt-ecosystem/zio-sbt-website/zio-sbt-ci/zio-sbt-scaladoc.
ThisBuild / ciCheckArtifactsBuildSteps += Step.SingleStep(
  name = "Check sbt-2.x scripted fixtures",
  run = Some(
    "sbt --no-colors " +
      "\"zio-sbt-ecosystem/scripted zio-sbt-ecosystem/verifySettings-sbt2\" " +
      "\"zio-sbt-website/scripted zio-sbt-website/installWebsite-sbt2 zio-sbt-website/docsFromThinClient-sbt2\" " +
      "\"zio-sbt-ci/scripted zio-sbt-ci/defaults-sbt2\" " +
      "\"zio-sbt-scaladoc/scripted zio-sbt-scaladoc/jvm-sbt2 zio-sbt-scaladoc/crossPlatform-sbt2\""
  )
)

lazy val root = project
  .in(file("."))
  .settings(
    headerEndYear  := Some(2026),
    publish / skip := true
  )
  .aggregate(
    `zio-sbt-githubactions`,
    `zio-sbt-website`,
    `zio-sbt-ecosystem`,
    `zio-sbt-scaladoc`,
    `zio-sbt-ci`,
    `zio-sbt-tests`,
    `zio-sbt-source`
  )
  .enablePlugins(ZioSbtCiPlugin)

lazy val `zio-sbt-tests` =
  project
    .settings(
      stdSettings(),
      publish / skip := true,
      headerEndYear  := Some(2023)
    )

lazy val `zio-sbt-website` =
  project
    .settings(stdSettings())
    .settings(
      headerEndYear      := Some(2023),
      crossScalaVersions := Seq(Scala212, Scala3),
      pluginCrossBuildSettings,
      scala3JavaPlatformSettings,
      scala2Source3Settings,
      fatalWarningsInCiSettings,
      scriptedTestSettings,
      libraryDependencies ++= Seq(
        "dev.zio" %% "zio-test"     % zio % Test,
        "dev.zio" %% "zio-test-sbt" % zio % Test
      ),
      testFrameworks += new TestFramework("zio.test.sbt.ZTestFramework")
    )
    .enablePlugins(SbtPlugin)

lazy val `zio-sbt-ecosystem` =
  project
    .settings(stdSettings())
    .settings(
      headerEndYear      := Some(2023),
      crossScalaVersions := Seq(Scala212, Scala3),
      pluginCrossBuildSettings,
      scala3JavaPlatformSettings,
      scala2Source3Settings,
      fatalWarningsInCiSettings,
      scriptedTestSettings
    )
    .enablePlugins(SbtPlugin)

lazy val `zio-sbt-scaladoc` =
  project
    .settings(stdSettings())
    .settings(
      headerEndYear      := Some(2026),
      crossScalaVersions := Seq(Scala212, Scala3),
      pluginCrossBuildSettings,
      scala3JavaPlatformSettings,
      scala2Source3Settings,
      fatalWarningsInCiSettings,
      scriptedTestSettings,
      // `scriptedTestSettings` turns `Test / test` into `scripted` alone, which would skip this module's
      // unit tests; run them first, on both axes, and the scripted fixtures after them on the 2.12 axis.
      Test / test := Def.taskDyn {
        val unitTests = (Test / testOnly).toTask("")
        if (scalaBinaryVersion.value == "3") unitTests
        else Def.sequential(unitTests, scripted.toTask(""))
      }.value,
      libraryDependencies ++= Seq(
        "dev.zio" %% "zio-test"     % zio % Test,
        "dev.zio" %% "zio-test-sbt" % zio % Test
      ),
      testFrameworks += new TestFramework("zio.test.sbt.ZTestFramework")
    )
    .enablePlugins(SbtPlugin)

lazy val `zio-sbt-ci` =
  project
    .settings(stdSettings())
    .settings(
      headerEndYear      := Some(2023),
      crossScalaVersions := Seq(Scala212, Scala3),
      pluginCrossBuildSettings,
      scala3JavaPlatformSettings,
      scala2Source3Settings,
      fatalWarningsInCiSettings,
      scriptedTestSettings,
      // The 39 fixtures used to run one after another and took ~12 of the ~13 minutes of each CI `Test` job.
      // `scriptedParallelInstances` only applies in batch mode, and a batch is one test *group* (a directory
      // under src/sbt-test), so the fixtures are split into the groups zio-sbt-ci, zio-sbt-ci-2, -3 and -4
      // (keep them about the same size) and the four groups run side by side.
      scriptedBatchExecution    := true,
      scriptedParallelInstances := 4,
      // The `bothPlugins` fixture puts zio-sbt-website on the same build classpath, which is the
      // configuration that used to fail to load because both plugins declared `ciWorkflowName`.
      scriptedDependencies := {
        val _ = scriptedDependencies.value
        (`zio-sbt-website` / publishLocal).value
      }
    )
    .enablePlugins(SbtPlugin)
    .dependsOn(`zio-sbt-githubactions`)

lazy val `zio-sbt-githubactions` =
  project
    .settings(
      stdSettings(),
      headerEndYear      := Some(2023),
      crossScalaVersions := Seq(Scala212, Scala3),
      scala3JavaPlatformSettings,
      scala2Source3Settings,
      fatalWarningsInCiSettings
    )

lazy val `zio-sbt-source` =
  project
    .settings(
      crossScalaVersions := Seq(Scala213, Scala3),
      scalaVersion       := Scala213,
      sbtPlugin          := false,
      headerEndYear      := Some(2026),
      semanticdbEnabled  := true,
      semanticdbVersion  := scalafixSemanticdb.revision,
      scalacOptions ++= {
        if (scalaBinaryVersion.value == "2.13") Seq("-Wunused:imports", "-Xsource:3") else Seq()
      },
      fatalWarningsInCiSettings,
      libraryDependencies ++= Seq(
        "org.scalameta" %% "mdoc"         % "2.9.2",
        "dev.zio"       %% "zio-test"     % zio % Test,
        "dev.zio"       %% "zio-test-sbt" % zio % Test
      ) ++ {
        if (scalaBinaryVersion.value == "2.13") Seq("org.scala-lang" % "scala-reflect" % scalaVersion.value)
        else Seq()
      },
      testFrameworks += new TestFramework("zio.test.sbt.ZTestFramework"),
      // mdoc 2.9.2 pins undertow-core 2.2.30.Final; use 2.2.39.Final for this project only
      dependencyOverrides += "io.undertow" % "undertow-core" % "2.4.4.Final"
    )

lazy val docs = project
  .in(file("zio-sbt-docs"))
  .settings(
    moduleName := "zio-sbt-docs",
    scalacOptions -= "-Yno-imports",
    scalacOptions -= "-Xfatal-warnings",
    projectName    := (ThisBuild / name).value,
    mainModuleName := (`zio-sbt-website` / moduleName).value,
    // sbt plugins are published with an extra sbt cross-version suffix, e.g. zio-sbt-website_2.12_1.0
    badgeArtifactId                            := mainModuleName.value + '_' + scalaBinaryVersion.value + '_' + sbtBinaryVersion.value,
    projectStage                               := ProjectStage.ProductionReady,
    ScalaUnidoc / unidoc / unidocProjectFilter := inProjects(`zio-sbt-website`),
    headerLicense                              := None,
    readmeContribution                         := readmeContribution.value +
      """|
         |#### TL;DR
         |
         |Before you submit a PR, make sure your tests are passing, and that the code is properly formatted
         |
         |```
         |sbt prepare
         |
         |sbt +test
         |```
         |""".stripMargin
  )
  .dependsOn(`zio-sbt-website`)
  .enablePlugins(WebsitePlugin)
