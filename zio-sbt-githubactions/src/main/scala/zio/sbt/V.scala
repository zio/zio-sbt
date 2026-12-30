package zio.sbt

/** Pinned versions of the GitHub Actions used by the generated workflows. */
object V {

  /**
   * Returns `packageName` followed by `@` and its pinned version, in the form
   * `owner/repo@version`. Throws a `java.util.NoSuchElementException` when
   * `packageName` is not in the table of pinned actions.
   */
  def apply(packageName: String): String =
    Map(
      "peter-evans/create-pull-request"        -> "v8.1.4",
      "zio/generate-github-app-token"          -> "v1.0.0",
      "pierotofy/set-swap-space"               -> "v1.0",
      "actions/checkout"                       -> "v7.0.1",
      "actions/setup-java"                     -> "v6.3.0",
      "coursier/cache-action"                  -> "v9.0.1",
      "actions/setup-node"                     -> "v7.2.0",
      "sbt/setup-sbt"                          -> "v1.5.7",
      "actions/upload-artifact"                -> "v4",
      "actions/download-artifact"              -> "v8",
      "nwtgck/actions-netlify"                 -> "v4.0",
      "actions/github-script"                  -> "v9",
      "peter-evans/create-or-update-comment"   -> "v5",
      "release-drafter/release-drafter"        -> "v8",
      "scala-steward-org/scala-steward-action" -> "v2.96.0",
      "actions/cache"                          -> "v6.1.0",
      "actions/labeler"                        -> "v7",
      "olafurpg/setup-scala"                   -> "v11",
      "olafurpg/setup-gpg"                     -> "v3",
      "fregante/setup-git-user"                -> "v1",
      "softprops/turnstyle"                    -> "v1",
      "jwalton/gh-docker-logs"                 -> "v1"
    ).map { case (k, v) => (k, s"$k@$v") }.apply(packageName)
}
