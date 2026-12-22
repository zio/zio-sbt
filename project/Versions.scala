object Versions {
  val Scala212 = "2.12.21"
  val Scala213 = "2.13.18"
  // Pinned to match the Scala version sbt 2.1.4 itself is built with (not the newest available
  // Scala 3 release): Scala 3.3.8 hits a dotc compiler crash ("module class X$ has non-class
  // parent") when a downstream module cross-module-TASTy-references a sealed trait's companion,
  // which 3.8.4 and 3.9.0 do not reproduce. sbt plugins built with 3.9.0, such as
  // sbt-scala-native 0.5.14, can't be read by an older compiler.
  val Scala3 = "3.9.0"
  val zio    = "2.1.27"
}
