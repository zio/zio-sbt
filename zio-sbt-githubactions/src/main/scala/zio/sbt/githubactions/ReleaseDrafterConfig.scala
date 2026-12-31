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
 * One release-drafter category, a section of the release notes. A pull request
 * belongs to it when it carries any of `labels`, or when its title starts with
 * any of `titlePrefixes` in the style of conventional commits (`fix: ...`,
 * `fix(core): ...`), unless it carries one of `excludeLabels`.
 *
 * release-drafter matches prefixes case-sensitively, so each one is rendered as
 * written and capitalized. `semverIncrement` is `"major"`, `"minor"` or
 * `"patch"`; it only affects the `\$RESOLVED_VERSION` variable. With
 * `exclusive`, a pull request in this category is not listed again in a later
 * one.
 */
case class ReleaseDrafterCategory(
  title: String,
  labels: Seq[String],
  titlePrefixes: Seq[String] = Seq.empty,
  excludeLabels: Seq[String] = Seq.empty,
  semverIncrement: Option[String] = None,
  exclusive: Boolean = true
)

/** The JSON encoder of [[ReleaseDrafterCategory]]. */
object ReleaseDrafterCategory {

  /**
   * Encodes a category as an object with the keys `title`, `semver-increment`,
   * `exclusive` and `when`. `when` lists the label condition and the title
   * condition, which are alternatives, and is left out when there is neither.
   */
  implicit val encoder: JsonEncoder[ReleaseDrafterCategory] =
    JsonEncoder[Json].contramap { c =>
      val exclude: Seq[(String, Json)] =
        if (c.excludeLabels.isEmpty) Seq.empty
        else Seq("exclude-labels" -> c.excludeLabels.toJsonAST.getOrElse(Json.Null))

      val byLabel =
        if (c.labels.isEmpty) None
        else Some(Json.Obj((("labels" -> c.labels.toJsonAST.getOrElse(Json.Null)) +: exclude)*))

      val types   = c.titlePrefixes.flatMap(p => Seq(p, p.capitalize)).distinct
      val byTitle =
        if (types.isEmpty) None
        else
          Some(
            Json.Obj((("conventional" -> Json.Obj("types" -> types.toJsonAST.getOrElse(Json.Null))) +: exclude)*)
          )

      val conditions = byLabel.toList ++ byTitle.toList

      Json.Obj(
        ("title", Json.Str(c.title)),
        ("semver-increment", c.semverIncrement.toJsonAST.getOrElse(Json.Null)),
        ("exclusive", if (c.exclusive) Json.Bool(true) else Json.Null),
        ("when", if (conditions.isEmpty) Json.Null else Json.Arr(conditions*))
      )
    }
}

/**
 * Maps PR labels present since the last release to a semver bump, used to
 * compute
 * `\$RESOLVED_VERSION`/`\$NEXT_MAJOR_VERSION`/`\$NEXT_MINOR_VERSION`/`\$NEXT_PATCH_VERSION`.
 * `default` is the bump used when no label matches, `"patch"` unless set.
 */
case class ReleaseDrafterVersionResolver(
  major: Seq[String] = Seq("major"),
  minor: Seq[String] = Seq("minor"),
  patch: Seq[String] = Seq("patch"),
  default: String = "patch"
)

/** The JSON encoding of [[ReleaseDrafterVersionResolver]]. */
object ReleaseDrafterVersionResolver {

  /**
   * Encodes a resolver as `categories` entries of the type `version-resolver`:
   * one for each bump that has labels, then one without a condition for
   * `default`.
   */
  private[githubactions] def toCategories(v: ReleaseDrafterVersionResolver): Seq[Json] = {
    def entry(increment: String, labels: Seq[String]): Json =
      Json.Obj(
        ("type", Json.Str("version-resolver")),
        ("semver-increment", Json.Str(increment)),
        ("when", if (labels.isEmpty) Json.Null else Json.Obj("labels" -> labels.toJsonAST.getOrElse(Json.Null)))
      )

    Seq("major" -> v.major, "minor" -> v.minor, "patch" -> v.patch).collect {
      case (increment, labels) if labels.nonEmpty => entry(increment, labels)
    } :+ entry(v.default, Seq.empty)
  }
}

/**
 * One autolabeler rule: release-drafter applies `label` to a pull request that
 * matches `files` (glob patterns) or `branch`, `title` or `body` (regular
 * expressions). Empty sequences are left out of the rendered YAML rather than
 * emitted as `[]`.
 */
case class ReleaseDrafterAutolabelerRule(
  label: String,
  files: Seq[String] = Seq.empty,
  branch: Seq[String] = Seq.empty,
  title: Seq[String] = Seq.empty,
  body: Seq[String] = Seq.empty
)

/** The JSON encoder of [[ReleaseDrafterAutolabelerRule]]. */
object ReleaseDrafterAutolabelerRule {

  /**
   * Encodes a rule as an object with `label`, and with `files`, `branch`,
   * `title` and `body` when they are not empty.
   */
  implicit val encoder: JsonEncoder[ReleaseDrafterAutolabelerRule] =
    JsonEncoder[Json].contramap { r =>
      Json.Obj(
        ("label", Json.Str(r.label)),
        ("files", if (r.files.nonEmpty) r.files.toJsonAST.getOrElse(Json.Null) else Json.Null),
        ("branch", if (r.branch.nonEmpty) r.branch.toJsonAST.getOrElse(Json.Null) else Json.Null),
        ("title", if (r.title.nonEmpty) r.title.toJsonAST.getOrElse(Json.Null) else Json.Null),
        ("body", if (r.body.nonEmpty) r.body.toJsonAST.getOrElse(Json.Null) else Json.Null)
      )
    }
}

/**
 * Full `.github/release-drafter.yml` document. The keys are rendered in the
 * order `name-template`, `tag-template`, `tag-prefix`, `include-pre-releases`,
 * `categories`, `change-template`, `change-authors-exclude-bots`,
 * `change-title-escapes`, `autolabeler`, `template`, `sort-by`,
 * `sort-direction`.
 *
 * `excludeLabels` and `versionResolver` are rendered as the last entries of
 * `categories`, with the types `pre-exclude` and `version-resolver`.
 * `autolabeler` is left out when it is empty, and `change-title-escapes`,
 * `sort-by` and `sort-direction` when they are `None`. The name and tag
 * templates default to `v` followed by release-drafter's next patch version
 * variable.
 *
 * `changeAuthorsExcludeBots` leaves bots out of the co-authors of a change; the
 * author of a pull request is always listed. It is only rendered when true.
 *
 * With `tagPrefix`, release-drafter ignores the releases and drafts whose tag
 * does not start with it, and compares the rest without it.
 * `includePreReleases` also considers the releases marked as prerelease on
 * GitHub, and is only rendered when true.
 */
case class ReleaseDrafterConfig(
  nameTemplate: String = "v$NEXT_PATCH_VERSION",
  tagTemplate: String = "v$NEXT_PATCH_VERSION",
  categories: Seq[ReleaseDrafterCategory] = Seq.empty,
  excludeLabels: Seq[String] = Seq.empty,
  changeTemplate: String = "- $CHANGE_TITLE $CHANGE_AUTHORS ($CHANGE_REFERENCE)",
  changeTitleEscapes: Option[String] = None,
  autolabeler: Seq[ReleaseDrafterAutolabelerRule] = Seq.empty,
  versionResolver: Option[ReleaseDrafterVersionResolver] = None,
  template: String = "## Changes\n$CHANGES\n",
  sortBy: Option[String] = None,
  sortDirection: Option[String] = None,
  changeAuthorsExcludeBots: Boolean = true,
  tagPrefix: Option[String] = None,
  includePreReleases: Boolean = false
)

/** The JSON encoder of [[ReleaseDrafterConfig]]. */
object ReleaseDrafterConfig {

  /**
   * Encodes a configuration as the YAML keys of `.github/release-drafter.yml`,
   * in the order listed on [[ReleaseDrafterConfig]].
   */
  implicit val encoder: JsonEncoder[ReleaseDrafterConfig] =
    JsonEncoder[Json].contramap { c =>
      val preExclude =
        if (c.excludeLabels.isEmpty) Seq.empty
        else
          Seq(
            Json.Obj(
              ("type", Json.Str("pre-exclude")),
              ("when", Json.Obj("labels" -> c.excludeLabels.toJsonAST.getOrElse(Json.Null)))
            )
          )
      val categories =
        c.categories.map(_.toJsonAST.getOrElse(Json.Null)) ++ preExclude ++
          c.versionResolver.toList.flatMap(ReleaseDrafterVersionResolver.toCategories)

      Json.Obj(
        ("name-template", Json.Str(c.nameTemplate)),
        ("tag-template", Json.Str(c.tagTemplate)),
        ("tag-prefix", c.tagPrefix.toJsonAST.getOrElse(Json.Null)),
        ("include-pre-releases", if (c.includePreReleases) Json.Bool(true) else Json.Null),
        ("categories", Json.Arr(categories*)),
        ("change-template", Json.Str(c.changeTemplate)),
        ("change-authors-exclude-bots", if (c.changeAuthorsExcludeBots) Json.Bool(true) else Json.Null),
        ("change-title-escapes", c.changeTitleEscapes.toJsonAST.getOrElse(Json.Null)),
        (
          "autolabeler",
          if (c.autolabeler.nonEmpty) c.autolabeler.toJsonAST.getOrElse(Json.Null) else Json.Null
        ),
        ("template", Json.Str(c.template)),
        ("sort-by", c.sortBy.toJsonAST.getOrElse(Json.Null)),
        ("sort-direction", c.sortDirection.toJsonAST.getOrElse(Json.Null))
      )
    }
}
