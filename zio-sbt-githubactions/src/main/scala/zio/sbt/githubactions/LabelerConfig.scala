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

package zio.sbt.githubactions

import zio.json._
import zio.json.ast.Json

/**
 * One labeler rule: a pull request that changes a file matching any of `globs`
 * gets `label`. The globs are relative to the root of the repository.
 */
case class LabelerRule(label: String, globs: Seq[String])

/**
 * Full `.github/labeler.yml` document, the configuration of actions/labeler.
 * Rules with the same label are rendered as one, in the order in which the
 * labels first appear.
 */
case class LabelerConfig(rules: Seq[LabelerRule]) {

  /** The labels of the rules, without duplicates, in order. */
  def labels: Seq[String] = rules.map(_.label).distinct
}

/** The JSON encoder of [[LabelerConfig]], and the rules found from folders. */
object LabelerConfig {

  /**
   * Encodes a configuration as an object with one key per label, whose value
   * matches when any glob matches any changed file.
   */
  implicit val encoder: JsonEncoder[LabelerConfig] =
    JsonEncoder[Json].contramap { c =>
      Json.Obj(merge(c.rules).map { rule =>
        rule.label -> Json.Arr(
          Json.Obj(
            "changed-files" -> Json.Arr(
              Json.Obj("any-glob-to-any-file" -> rule.globs.toJsonAST.getOrElse(Json.Null))
            )
          )
        )
      }*)
    }

  private val PlatformFolders = Set("jvm", "js", "native", ".jvm", ".js", ".native")

  /**
   * Returns the folder of the module that the project folder `path` belongs to:
   * the folder of a cross-platform project instead of the folder of one of its
   * platforms, so `core/jvm` gives `core`. `path` uses `/` as its separator.
   */
  def moduleFolder(path: String): String = {
    val segments = path.split('/').toList.filter(_.nonEmpty)
    (if (segments.lastOption.exists(PlatformFolders)) segments.init else segments).mkString("/")
  }

  /**
   * Derives one rule per module folder.
   *
   * The label is `module: ` followed by the last segment of the folder, without
   * the `repository` name as its prefix. A folder that ends in `-test` or
   * `-tests` gets the label of the folder it tests, when that is a module too.
   * Benchmark and example folders, and everything under them, get the labels
   * `benchmarks` and `examples`.
   */
  def rulesOf(folders: Seq[String], repository: Option[String]): Seq[LabelerRule] = {
    val all = folders.filter(_.nonEmpty).distinct.sorted

    def tested(folder: String): String =
      Seq("-tests", "-test").collectFirst {
        case suffix if folder.endsWith(suffix) && all.contains(folder.stripSuffix(suffix)) =>
          folder.stripSuffix(suffix)
      }.getOrElse(folder)

    def special(segment: String): Option[String] =
      if (segment.matches("(.*-)?(bench|benchs|benchmark|benchmarks)")) Some("benchmarks")
      else if (segment.matches("(.*-)?examples?")) Some("examples")
      else None

    merge(all.map { folder =>
      val segments = folder.split('/').toList
      segments.indexWhere(special(_).nonEmpty) match {
        case -1 =>
          val name  = tested(folder).split('/').last
          val short = repository.fold(name)(repo => name.stripPrefix(s"$repo-"))
          LabelerRule(s"module: $short", Seq(s"$folder/**"))
        case i =>
          LabelerRule(special(segments(i)).get, Seq(segments.take(i + 1).mkString("", "/", "/**")))
      }
    })
  }

  private def merge(rules: Seq[LabelerRule]): Seq[LabelerRule] =
    rules.map(_.label).distinct.map { label =>
      LabelerRule(label, rules.filter(_.label == label).flatMap(_.globs).distinct)
    }
}
