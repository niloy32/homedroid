plugins {
    kotlin("jvm") version "2.5.0"
    application
}

group = "dev.homedroid"

val upstream = rootDir.resolve("../app/src/main/java/dev/homedroid")
val upstreamTests = rootDir.resolve("../app/src/test/java/dev/homedroid")

/**
 * Upstream server sources compiled unchanged. Files that only make sense on a phone (UI,
 * camera, WebView, Wi-Fi Direct...) are left out; the ones the server still calls get a Linux
 * stand-in under src/main/kotlin/dev/homedroid with the same API.
 */
val excluded: List<String> = file("excluded-upstream.txt").readLines()
    .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }

kotlin {
    jvmToolchain(21)
    // Match the Kotlin language level the Android build compiles upstream with.
    compilerOptions { languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2); apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2) }
    sourceSets {
        main {
            kotlin.srcDir(upstream)
            kotlin.exclude(excluded)
        }
        test {
            kotlin.srcDir(upstreamTests)
            // Only the pure *Core tests: they need nothing from Android.
            kotlin.include("**/*CoreTest.kt")
            // Their subjects (app lock, MacroPads look editor) are phone UI, not compiled here.
            kotlin.exclude("AppLockCoreTest.kt", "MacroLookCoreTest.kt")
        }
    }
}

dependencies {
    // Closest to Android's org.json: typed keys(), but no toMap() (added in 20160810), which would
    // shadow upstream's JSONObject.toMap() extension.
    implementation("org.json:json:20160212")
    implementation("org.xerial:sqlite-jdbc:3.54.1.0")
    // mDNS for android.net.nsd (cluster discovery, network scan).
    implementation("org.jmdns:jmdns:3.5.12")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.17") // JmDNS logs through SLF4J; keep the console quiet
    testImplementation("junit:junit:4.13.2")
}

application {
    mainClass.set("dev.homedroid.linux.MainKt")
    applicationName = "homedroid-server"
}

tasks.processResources {
    // The dashboard, app catalogue and scripts ship as assets, exactly as in the APK, except
    // that dashboard.html gets src/main/dashboard-linux.js appended (computer wording, no
    // battery card on desktops).
    val assets = rootDir.resolve("../app/src/main/assets")
    val overlay = file("src/main/dashboard-linux.js")
    inputs.file(overlay)
    from(assets) { into("assets"); exclude("dashboard.html") }
    from(assets) {
        into("assets"); include("dashboard.html")
        filter { line -> if ("</body>" in line) line.replace("</body>", "<script data-linux>\n${overlay.readText()}\n</script>\n</body>") else line }
    }
}

/** versionName/versionCode from the Android build, so both report the same release. */
val versionProps by tasks.registering {
    val gradleFile = rootDir.resolve("../app/build.gradle.kts")
    val out = layout.buildDirectory.dir("generated/version")
    inputs.file(gradleFile)
    outputs.dir(out)
    doLast {
        val text = gradleFile.readText()
        val name = Regex("""versionName\s*=\s*"([^"]+)"""").find(text)?.groupValues?.get(1) ?: "dev"
        val code = Regex("""versionCode\s*=\s*(\d+)""").find(text)?.groupValues?.get(1) ?: "0"
        out.get().file("homedroid-version.properties").asFile.apply { parentFile.mkdirs() }
            .writeText("versionName=$name\nversionCode=$code\n")
    }
}
sourceSets.main { resources.srcDir(versionProps) }
