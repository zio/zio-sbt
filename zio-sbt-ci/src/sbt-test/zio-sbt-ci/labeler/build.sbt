// The rules derived from the sbt projects, for each kind of module folder that ZIO libraries have, and the ones
// that `ciLabelerRules` adds or takes over.

import zio.sbt.githubactions.LabelerRule

ThisBuild / name                 := "Test Project"
ThisBuild / ciEnabledBranches    := Seq("series/2.x")
ThisBuild / ciUpstreamRepository := Some("zio/zio-test-project")
ThisBuild / ciEnableLabeler      := true
ThisBuild / ciLabelerRules       := Seq(
  // Not a project: added.
  LabelerRule("documentation", Seq("docs/**")),
  // A derived rule has the same glob: renamed.
  LabelerRule("module: json", Seq("zio-test-project-interop-json/**"))
)

// A cross-platform project: one sbt project per platform, all in one module folder.
lazy val coreJVM = project.in(file("core/jvm"))
lazy val coreJS  = project.in(file("core/js"))
// Tests of a module count as the module; tests of no module are one of their own.
lazy val coreTests        = project.in(file("core-tests"))
lazy val integrationTests = project.in(file("integration-tests"))
// The repository name is dropped from a longer folder name, but not from one that is nothing else.
lazy val main        = project.in(file("zio-test-project"))
lazy val mainTest    = project.in(file("zio-test-project-test"))
lazy val testkit     = project.in(file("zio-test-project-testkit"))
lazy val interopJson = project.in(file("zio-test-project-interop-json"))
// Benchmarks and examples, on their own or nested.
lazy val bench        = project.in(file("zio-test-project-bench"))
lazy val exampleCore  = project.in(file("examples/core"))
lazy val exampleSlf4j = project.in(file("examples/slf4j"))
// No sources: neither is a module.
lazy val docsProject = project.in(file("zio-test-project-docs"))
lazy val scala3Only  = project.in(file("3"))

lazy val root = (project in file("."))
  .settings(
    version                         := "0.1",
    TaskKey[Unit]("checkWorkflows") := Golden.check(baseDirectory.value, "labeler", "labeler.yml"),
    TaskKey[Unit]("checkConfig")    := Golden.checkFile(baseDirectory.value, "labeler", ".github/labeler.yml"),
    TaskKey[Unit]("checkWorkflowIsSafe") := {
      val workflow = IO.read(baseDirectory.value / ".github" / "workflows" / "labeler.yml")
      val uses     = workflow.linesIterator.map(_.trim).filter(_.startsWith("uses:")).toList
      val writes   = workflow.linesIterator.map(_.trim).filter(_.endsWith(": write")).toList

      if (uses.size != 1 || !uses.head.startsWith("uses: actions/labeler@"))
        sys.error(s"the labeler must only use actions/labeler, but uses: $uses")
      if (workflow.contains("run:")) sys.error("the labeler must not run commands")
      if (writes != List("pull-requests: write")) sys.error(s"unexpected write permissions: $writes")
      if (!workflow.contains("\npermissions: {}\n")) sys.error("expected no workflow-level permissions")
    }
  )
