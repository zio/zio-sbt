// When the labeler's two files are generated, checked for drift and deleted.

import scala.sys.process.Process

ThisBuild / name := "Test Project"

def files(base: File): Seq[File] =
  Seq(base / ".github" / "workflows" / "labeler.yml", base / ".github" / "labeler.yml")

def run(dir: File, args: String*): Unit = {
  val code = Process("git" +: args, dir).!
  if (code != 0) sys.error(s"git ${args.mkString(" ")} failed with $code")
}

lazy val core = project.in(file("core"))

lazy val root = (project in file("."))
  .settings(
    version := "0.1",

    TaskKey[Unit]("checkPresent") :=
      files(baseDirectory.value).filterNot(_.exists).foreach(f => sys.error(s"expected $f to exist")),

    TaskKey[Unit]("checkAbsent") :=
      files(baseDirectory.value).filter(_.exists).foreach(f => sys.error(s"expected no $f")),

    TaskKey[Unit]("writeHandWritten") :=
      files(baseDirectory.value).foreach(IO.write(_, "# hand-written\n")),

    TaskKey[Unit]("gitInit") := {
      val dir = baseDirectory.value
      run(dir, "init", "-q", "-b", "main")
      run(dir, "config", "user.email", "test@example.com")
      run(dir, "config", "user.name", "Test")
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "initial")
    },

    TaskKey[Unit]("commitHandEditConfig") := {
      val dir = baseDirectory.value
      IO.append(dir / ".github" / "labeler.yml", "# hand-edited\n")
      run(dir, "add", "-A")
      run(dir, "commit", "-q", "-m", "hand-edit the labeler config")
    }
  )
