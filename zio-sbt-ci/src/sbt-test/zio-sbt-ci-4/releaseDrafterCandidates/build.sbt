// `ciReleaseDrafterCandidateOf` replaces the version template and limits release-drafter to the tags of
// the candidates. The rest of the configuration is pinned by the `releaseDrafter` fixture, so this one
// has a single category.

import zio.sbt.githubactions.ReleaseDrafterCategory

ThisBuild / name := "Test Project"

ThisBuild / ciReleaseDrafterCandidateOf     := Some("1.0.0")
ThisBuild / ciReleaseDrafterVersionTemplate := "v$RESOLVED_VERSION"
ThisBuild / ciReleaseDrafterCategories      := Seq(ReleaseDrafterCategory("Features", Seq("feature")))

lazy val root = (project in file("."))
  .settings(
    version                     := "0.1",
    TaskKey[Unit]("checkConfig") := Golden.checkFile(
      baseDirectory.value,
      "releaseDrafterCandidates",
      ".github/release-drafter.yml"
    )
  )
