// `ciCheckGithubWorkflow` covers both release-drafter files the build generates: the workflow, and the config
// .github/release-drafter.yml. A hand-written config is not covered. Directly modeled on the `driftCheck` fixture's
// `gitInit`/hand-edit/commit mechanics using `scala.sys.process.Process`.

import scala.sys.process.Process

ThisBuild / name                   := "Test Project"
ThisBuild / ciEnableReleaseDrafter := true

def run(dir: File, args: String*): Unit = {
  val code = Process("git" +: args, dir).!
  if (code != 0) sys.error(s"git ${args.mkString(" ")} failed with $code")
}

lazy val root = (project in file("."))
  .settings(
    version := "0.1",

    // Scripted runs in a plain directory, so the repository has to be created here. A `baseline`
    // tag marks the clean, fully-generated-and-committed state so it can be returned to later.
    TaskKey[Unit]("gitInit") := {
      val dir = baseDirectory.value
      run(dir, "init", "-q", "-b", "main")
      run(dir, "config", "user.email", "test@example.com")
      run(dir, "config", "user.name", "Test")
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "initial")
      run(dir, "tag", "baseline")
    },

    // A hand-edited generated WORKFLOW file, committed. This must be caught, same as a hand-edit
    // to ci.yml/auto-approve.yml/auto-merge.yml today.
    TaskKey[Unit]("commitHandEditWorkflow") := {
      val dir  = baseDirectory.value
      val file = dir / ".github" / "workflows" / "release-drafter.yml"
      IO.write(file, IO.read(file) + "\n# hand-edited\n")
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "hand-edit the generated release-drafter workflow")
    },

    // Back to the clean baseline, discarding the workflow hand-edit committed above.
    TaskKey[Unit]("gitResetToBaseline") := {
      val dir = baseDirectory.value
      run(dir, "reset", "-q", "--hard", "baseline")
    },

    // A hand-edited generated CONFIG file, committed. This must be caught as well.
    TaskKey[Unit]("commitHandEditConfig") := {
      val dir  = baseDirectory.value
      val file = dir / ".github" / "release-drafter.yml"
      IO.write(file, IO.read(file) + "\n# hand-edited-config\n")
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "hand-edit the generated release-drafter config")
    },

    TaskKey[Unit]("commitHandWrittenConfig") := {
      val dir = baseDirectory.value
      IO.write(dir / ".github" / "release-drafter.yml", "template: $CHANGES\n")
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "replace the generated release-drafter config")
    },

    TaskKey[Unit]("commitAll") := {
      val dir = baseDirectory.value
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "regenerate the workflows")
    },

    TaskKey[Unit]("editHandWrittenConfig") :=
      IO.append(baseDirectory.value / ".github" / "release-drafter.yml", "# edited\n")
  )
