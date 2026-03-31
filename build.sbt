val scala3Version = "3.8.2"

lazy val root = project
  .in(file("."))
  .settings(
    name         := "state-machine-framework",
    version      := "0.1.0-SNAPSHOT",
    organization := "dev.statemachine",
    scalaVersion := scala3Version,

    // Redirect build artifacts to local disk to avoid macOS resource-fork files
    // (._*.tasty) on external volumes confusing the Scala compiler.
    target := Path.userHome / ".sbt-targets" / "state-machine-framework",

    libraryDependencies ++= Seq(
      "com.lihaoyi"   %% "ujson"  % "3.3.1",
      "org.scalameta" %% "munit" % "1.0.0" % Test
    ),

    testFrameworks += new TestFramework("munit.Framework"),

    scalacOptions ++= Seq(
      "-deprecation",
      "-feature",
      "-unchecked",
      "-Wshadow:all"
    )
  )
