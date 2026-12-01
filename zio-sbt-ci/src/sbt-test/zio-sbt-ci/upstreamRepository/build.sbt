// Pins the workflows generated with a GitHub `scmInfo`: the release, docs, README, release-drafter
// and Scala Steward jobs only run in that repository and are skipped in forks.

ThisBuild / name    := "Test Project"
ThisBuild / scmInfo := Some(
  ScmInfo(url("https://github.com/zio/test-project"), "scm:git@github.com:zio/test-project.git")
)

ThisBuild / ciEnableReleaseDrafter := true

lazy val root = (project in file("."))
  .settings(
    version                        := "0.1",
    TaskKey[Unit]("checkWorkflows") := Golden.check(
      baseDirectory.value,
      "upstreamRepository",
      "ci.yml", "release-drafter.yml", "scala-steward.yml"
    )
  )
