// Pins the workflows generated from the plugin's own defaults. No `ci*` setting is overridden and
// `ZioSbtCiPlugin` is not enabled explicitly: it declares `trigger = allRequirements`, so merely
// having it on the classpath must be enough to generate a workflow. `scmInfo` is set, as in every
// ZIO repository, so the release, README, release-drafter and Scala Steward jobs are restricted
// to that repository and skipped in forks.

ThisBuild / name    := "Test Project"
ThisBuild / scmInfo := Some(
  ScmInfo(url("https://github.com/zio/test-project"), "scm:git@github.com:zio/test-project.git")
)

lazy val root = (project in file("."))
  .settings(
    version                          := "0.1",
    TaskKey[Unit]("checkWorkflows")  := Golden.check(
      baseDirectory.value,
      "defaults",
      "ci.yml",
      "auto-approve.yml",
      "auto-merge.yml",
      "release-drafter.yml",
      "scala-steward.yml"
    ),
    TaskKey[Unit]("checkNoReadmeStep") := {
      val ci = IO.read(baseDirectory.value / ".github" / "workflows" / "ci.yml")
      assert(!ci.contains("Check README generation"), "ci.yml checks README generation without an update-readme job")
      assert(ci.contains("Check docs build on a fresh ZIO website"), "ci.yml lost the website checks")
    }
  )
