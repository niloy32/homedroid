// Standalone build: needs only a JDK, not the Android SDK. Run from the repo root with
//   ./gradlew -p server-linux installDist
pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { mavenCentral() } }
rootProject.name = "homedroid-server-linux"
