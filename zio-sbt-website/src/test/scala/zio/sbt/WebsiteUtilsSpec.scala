/*
 * Copyright 2022-2023 dev.zio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package zio.sbt

import java.io.File
import java.nio.file.Files

import scala.sys.process.Process

import zio._
import zio.test._

object WebsiteUtilsSpec extends ZIOSpecDefault {

  def spec: Spec[Any, Any] =
    suite("WebsiteUtils")(npmPublishTagSuite, releaseVersionSuite)

  // A fresh git repository with one commit and these annotated tags, created in this order.
  private def repoWithTags(tags: String*): Task[File] =
    ZIO.attemptBlocking {
      val dir                      = Files.createTempDirectory("release-version").toFile
      def git(args: String*): Unit = {
        val config = Seq("-c", "user.name=test", "-c", "user.email=test@example.com", "-c", "tag.gpgSign=false")
        Process(Seq("git") ++ config ++ args, dir).!!
        ()
      }
      git("init", "-q")
      git("commit", "-q", "--allow-empty", "--no-gpg-sign", "-m", "initial")
      tags.foreach(tag => git("tag", "-a", tag, "-m", tag))
      dir
    }

  private def latest(tags: String*): Task[Option[String]] =
    repoWithTags(tags: _*).map(WebsiteUtils.releaseVersionIn(_, _ => ()))

  private def git(dir: File, args: String*): Unit = {
    val config = Seq("-c", "user.name=test", "-c", "user.email=test@example.com", "-c", "tag.gpgSign=false")
    Process(Seq("git") ++ config ++ args, dir).!!
    ()
  }

  private def commit(dir: File, message: String): Unit =
    git(dir, "commit", "-q", "--allow-empty", "--no-gpg-sign", "-m", message)

  // Two release lines, as in zio-telemetry: `v4.0.0-RC14` on a branch for the next major
  // version, then `v3.1.22` on `main`, where HEAD is.
  private val twoLines: Task[File] =
    ZIO.attemptBlocking {
      val dir = Files.createTempDirectory("release-version-lines").toFile
      git(dir, "init", "-q", "-b", "main")
      commit(dir, "3.1.21")
      git(dir, "tag", "-a", "v3.1.21", "-m", "v3.1.21")
      git(dir, "checkout", "-q", "-b", "series/4.x")
      commit(dir, "4.0.0-RC14")
      git(dir, "tag", "-a", "v4.0.0-RC14", "-m", "v4.0.0-RC14")
      git(dir, "checkout", "-q", "main")
      commit(dir, "3.1.22")
      git(dir, "tag", "-a", "v3.1.22", "-m", "v3.1.22")
      dir
    }

  // A clone of `origin` with only its last commit, followed by `git fetch --tags`, as a CI
  // checkout with the default depth of 1 that fetches the tags afterwards.
  private def shallowCloneWithTags(origin: File): Task[File] =
    ZIO.attemptBlocking {
      val dir = Files.createTempDirectory("release-version-shallow").toFile
      // `--depth` needs a `file://` URL: git ignores it for a plain local path.
      git(
        dir.getParentFile,
        "clone",
        "-q",
        "--depth",
        "1",
        "--no-tags",
        s"file://${origin.getAbsolutePath}",
        dir.getName
      )
      git(dir, "fetch", "-q", "--force", "--tags", "origin")
      dir
    }

  private val releaseVersionSuite =
    suite("WebsiteUtils.releaseVersion")(
      test("compares annotated tags as version numbers, not letter by letter") {
        for (v <- latest("v7.59.9.2", "v7.59.11.1", "v7.59.15.0"))
          yield assertTrue(v.contains("7.59.15.0"))
      },
      test("orders milestones and release candidates before their release") {
        for {
          prerelease <- latest("v1.0.0-RC9", "v1.0.0-M3", "v1.0.0-RC27")
          release    <- latest("v1.0.0-RC9", "v1.0.0-RC27", "v1.0.0")
        } yield assertTrue(prerelease.contains("1.0.0-RC27"), release.contains("1.0.0"))
      },
      test("a tag made later for an older line is not the latest") {
        for (v <- latest("v1.0.0", "v1.0.1", "v0.9.5"))
          yield assertTrue(v.contains("1.0.1"))
      },
      test("ignores tags that do not start with v") {
        for (v <- latest("v1.2.0", "website-2.0.0"))
          yield assertTrue(v.contains("1.2.0"))
      },
      test("is empty without a v tag") {
        for (v <- latest()) yield assertTrue(v.isEmpty)
      },
      test("skips a higher tag that is not reachable from HEAD") {
        for {
          dir    <- twoLines
          onMain <- ZIO.attemptBlocking(WebsiteUtils.releaseVersionIn(dir, _ => ()))
          _      <- ZIO.attemptBlocking(git(dir, "checkout", "-q", "series/4.x"))
          on4x   <- ZIO.attemptBlocking(WebsiteUtils.releaseVersionIn(dir, _ => ()))
        } yield assertTrue(onMain.contains("3.1.22"), on4x.contains("4.0.0-RC14"))
      },
      test("counts every tag in a shallow clone, whose history cannot tell which are reachable") {
        for {
          origin <- ZIO.attemptBlocking {
                      val dir = Files.createTempDirectory("release-version-origin").toFile
                      git(dir, "init", "-q", "-b", "develop")
                      commit(dir, "3.0.11")
                      git(dir, "tag", "-a", "v3.0.11", "-m", "v3.0.11")
                      commit(dir, "after 3.0.11")
                      dir
                    }
          clone <- shallowCloneWithTags(origin)
          v     <- ZIO.attemptBlocking(WebsiteUtils.releaseVersionIn(clone, _ => ()))
        } yield assertTrue(v.contains("3.0.11"))
      }
    )

  private val npmPublishTagSuite =
    suite("WebsiteUtils.npmPublishTag")(
      test("prerelease with a stable latest is sidelined under its own tag") {
        assertTrue(WebsiteUtils.npmPublishTag("1.0.0-RC49", Some("1.2.3")).contains("rc"))
      },
      test("prerelease with a prerelease latest is published as latest") {
        assertTrue(WebsiteUtils.npmPublishTag("1.0.0-RC49", Some("1.0.0-RC44")).contains("latest"))
      },
      test("prerelease with no latest yet is published as latest") {
        assertTrue(WebsiteUtils.npmPublishTag("1.0.0-RC1", None).contains("latest"))
      },
      test("snapshot never takes latest") {
        assertTrue(
          WebsiteUtils.npmPublishTag("1.0.0-SNAPSHOT", Some("1.0.0-RC44")).contains("snapshot"),
          WebsiteUtils.npmPublishTag("1.0.0--SNAPSHOT", None).contains("snapshot")
        )
      },
      test("hash version goes under the hash tag, whatever its first character") {
        assertTrue(
          WebsiteUtils.npmPublishTag("2026.11.26-547145c552c1", Some("3.0.11")).contains("hash"),
          WebsiteUtils.npmPublishTag("2026.12.7-a4283cc69284", Some("3.0.11")).contains("hash"),
          WebsiteUtils.npmPublishTag("2026.12.07-a4283cc69284", None).contains("hash"),
          WebsiteUtils.npmPublishTag("2026.12.4-75670e3dba24", Some("2025.2.9-b3c92258585e")).contains("hash")
        )
      },
      test("stable version needs no tag") {
        assertTrue(
          WebsiteUtils.npmPublishTag("1.0.0", Some("0.9.0")).isEmpty,
          WebsiteUtils.npmPublishTag("1.0.0", Some("1.0.0-RC44")).isEmpty,
          WebsiteUtils.npmPublishTag("1.0.0", None).isEmpty
        )
      }
    )
}
