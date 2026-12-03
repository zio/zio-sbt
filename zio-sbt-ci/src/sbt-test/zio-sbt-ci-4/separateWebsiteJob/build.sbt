// Pins the workflows generated with `ciSeparateWebsiteBuildJob := true`: the website steps (build check
// and, with `ciEnableDeployPreview`, the artifact upload) leave the `build` job for a `build-website` job
// beside it, and the `ci` job waits for both.

ThisBuild / name := "Test Project"

ThisBuild / ciEnableDeployPreview := true

ThisBuild / ciSeparateWebsiteBuildJob := true

lazy val root = (project in file("."))
  .settings(
    version                         := "0.1",
    TaskKey[Unit]("checkWorkflows") := Golden.check(
      baseDirectory.value,
      "separateWebsiteJob",
      "ci.yml",
      "auto-approve.yml",
      "auto-merge.yml",
      "deploy-preview.yml"
    )
  )
