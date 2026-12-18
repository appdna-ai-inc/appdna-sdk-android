import java.io.File
import java.util.concurrent.atomic.AtomicLong
import org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    // Kotlinx-serialization plugin. Dep is added below; existing
    // org.json-based DTOs are unchanged so future migration can happen incrementally.
    alias(libs.plugins.kotlin.serialization)
    id("maven-publish")
    id("signing")
    // Visual snapshot harness (Android leg).
    // Roborazzi runs Compose snapshot tests on the JVM via Robolectric — no device required.
    // PNG goldens live in src/test/snapshots/ and are committed; reviewed during PR.
    alias(libs.plugins.roborazzi)
}

// Opt-in, for the JVM render walks only: `-PwalkEmojiFont=/path/to/NotoColorEmoji.ttf`.
// Robolectric's native graphics draws text with the fonts it ships in nativeruntime-dist-compat, and its
// NotoColorEmoji.ttf is v2.018 (2019, Emoji 12). Anything newer is not in it: U+1FAB4 (potted plant, Emoji 13.0) draws
// as tofu, and a ZWJ sequence such as face exhaling (U+1F62E U+200D U+1F4A8, Emoji 13.1) draws as its two parts.
// Android 14 ships Emoji 15, so a device draws both. That made walk frames show an emoji defect no phone has.
// With the property set, the test classpath gets a copy of Robolectric's whole font set with that one file replaced.
// It has to be the WHOLE set: Robolectric walks the first `fonts/` directory on the classpath (test resources come
// first), so a folder with only the emoji font in it would drop every other font.
val walkEmojiFont: File? = (project.findProperty("walkEmojiFont") as String?)?.let { file(it) }?.also {
    require(it.isFile) { "walkEmojiFont: no font at ${it.path}" }
}

android {
    namespace = "ai.appdna.sdk"
    // compileSdk/targetSdk 34 → 35 to align with
    // Google Play 2025 policy: new app submissions must target API 35 (Android 15)
    // since Aug 2025; existing apps must reach 35 by Aug 2026.
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        targetSdk = 35

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Ship ProGuard/R8 keep rules to consumers
        // so any host enabling minify doesn't silently strip SDK config DTOs.
        consumerProguardFiles("consumer-rules.pro")
    }

    // Explicit debug + release build types.
    // - release: log noise gated by BuildConfig.DEBUG inside Configuration.kt's
    //   `Log` object so verbose logs get suppressed in production builds even
    //   when callers leave LogLevel at DEBUG.
    // - debug: leaves all logs on; LeakCanary auto-installs.
    buildTypes {
        release {
            isMinifyEnabled = false
            consumerProguardFiles("consumer-rules.pro")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        // Expose BuildConfig.DEBUG to runtime (log gating).
        buildConfig = true
    }

    // NewApi is a CI gate (sdk-ci.yml, `./gradlew :lintDebug -PlintCheckOnly=NewApi`). minSdk is 24, and a call
    // above its guard compiles fine against compileSdk 35 and crashes only on an old device:
    // `getNotificationChannelGroup` (API 28) under an API 26 guard crashed Android 8.0 / 8.1 on the
    // first push with a `channel_group`, and `MutableList.removeFirst()` binds to the API 35
    // `List.removeFirst`. The full lint run still has older errors in other checks, so CI runs this
    // one check only; it stays an error here so a local `lintDebug` reports it too.
    lint {
        error += "NewApi"
        abortOnError = true
        checkDependencies = false
        (project.findProperty("lintCheckOnly") as String?)?.let { ids ->
            checkOnly += ids.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }
    }

    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }

    // Make merged Android resources (incl. Material3 library strings) available to the
    // Roborazzi/Robolectric JVM unit tests, so Compose components that call getString (e.g.
    // OutlinedTextField) render instead of throwing Resources$NotFoundException.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Modest 1g test-JVM heap. The Canvas snapshot tests (gauges/gears/rings/mockups)
            // accumulate bitmaps and OOM the ~512m default, but 2g starved the Mac and OOM-killed the
            // bridge server. 1g is the balance — the default-heap run completed without killing the
            // server, so 1g (modestly above default) is server-safe while clearing the test OOM.
            all {
                // …and 1g is not enough to VERIFY the whole Roborazzi suite in one JVM: it renders
                // every snapshot and OOMs. The cap protects the Mac BUILD BRIDGE, which is not a
                // factor on a CI runner — so CI passes `-ProborazziHeap=4g` for the verification
                // and local runs keep the server-safe default.
                //
                // Deliberately a PROJECT PROPERTY rather than `System.getenv("CI")`: build scripts
                // are evaluated at CONFIGURATION time, so an already-running daemon reuses its
                // cached configuration and an env var set on a later invocation silently does
                // nothing. I watched that happen — a run launched with CI=1 still OOMed at 1g.
                it.maxHeapSize = (project.findProperty("roborazziHeap") as String?) ?: "1g"

                // …and even 4g was not enough, because the problem is ACCUMULATION, not ceiling.
                // All 917 tests share one JVM, and the Canvas-heavy snapshots (gauges, rings,
                // spinners, phone mockups) hold bitmaps that outlive the test that made them, so
                // the last few OOM however high the cap is raised. On the CI runner that killed
                // `loadingCogSpinner` and `loadingSplashBottom` -- the two that happen to run last,
                // which is the tell that it is the heap's history and not those two tests.
                //
                // Recycling the JVM releases the accumulation. 250 keeps it to ~4 forks, so the
                // fixed Robolectric start-up cost is paid a handful of times rather than per class.
                // A PROPERTY, not a constant, for the same reason the heap is one: the number that
                // makes a normal `test` run fast is not the number that survives rendering every
                // snapshot in one pass. Two runs picked 250 then 150 by halving, which is guessing;
                // the roborazzi jobs now pass a small window so accumulation stops being a variable
                // at all, and ordinary runs keep the cheap one.
                it.setForkEvery(((project.findProperty("testForkEvery") as String?)?.toLong() ?: 250L))

                // The shared fixtures live OUTSIDE this module
                // (packages/sdk-shared-fixtures), so Gradle saw no input change when one was edited
                // and marked the test task UP-TO-DATE. Editing a fixture's expected value therefore
                // did NOT re-run the test: it reported the previous run's result and went green.
                // Found by falsification — planting `429: transient=false` (the exact live defect the
                // fixture forbids) still produced BUILD SUCCESSFUL. Declaring the tree as an input
                // makes a fixture edit invalidate the cache, which is what makes these gates real.
                //
                // The single hardcoded path above was wrong on the Mac build bridge, where this
                // repo is checked out standalone and `pnpm sdk:sync:android` copies the tree to
                // packages/sdk-shared-fixtures INSIDE it. `../sdk-shared-fixtures` did not exist,
                // `if (isDirectory)` skipped the declaration without a word, and the up-to-date
                // false-green this whole block exists to prevent was live again on the one machine
                // that actually runs these tests. Editing a fixture there produced
                // "BUILD SUCCESSFUL in 1s" without running anything.
                // So: try the layouts the runtime resolver already knows about (see
                // SharedFixtureTest's FIXTURE PATH RESOLUTION), and FAIL if none of them match.
                // A missing fixture input must never be a silent skip.
                val fixtureCandidates = listOf(
                    rootProject.file("../sdk-shared-fixtures"),      // monorepo: packages/appdna-sdk-android/..
                    rootProject.file("packages/sdk-shared-fixtures"), // bridge: synced copy inside the repo
                    File(System.getenv("APPDNA_SDK_FIXTURES_DIR") ?: "/nonexistent"),
                )
                // A checkout WITHOUT the fixtures (the public repository is this module alone) must still configure and
                // build: assemble and publish need no fixtures. So the missing tree fails the TEST task when it runs,
                // never the whole configuration, and never by skipping the input in silence.
                val fixtures = fixtureCandidates.firstOrNull { c -> c.isDirectory }
                if (fixtures == null) {
                    val missing = "Shared fixtures not found in any known layout " +
                        fixtureCandidates.joinToString { c -> c.path } +
                        ". They must be declared as a task input or a fixture edit leaves this " +
                        "test task UP-TO-DATE and it reports the PREVIOUS run's result."
                    it.doFirst { throw GradleException(missing) }
                } else {
                    it.inputs.dir(fixtures)
                        .withPropertyName("sharedFixtures")
                        .withPathSensitivity(PathSensitivity.RELATIVE)
                    // The RUNTIME must read the tree declared above. Without this, SharedFixtureTest (and the other
                    // fixture runners) walked up from the working directory and fell back to the main checkout's fixtures,
                    // so a module tested from a copy ran another tree's fixtures: a mutated fixture still went green. An
                    // explicit APPDNA_SDK_FIXTURES_DIR from the caller still wins.
                    if (System.getenv("APPDNA_SDK_FIXTURES_DIR").isNullOrBlank()) {
                        it.environment("APPDNA_SDK_FIXTURES_DIR", fixtures.absolutePath)
                    }
                }
                // Tells WalkEmojiFontRenderTest that the walk font set is on the classpath (see walkEmojiFont below).
                walkEmojiFont?.let { f -> it.systemProperty("appdna.walkEmojiFont", f.path) }

                // NO RUN BUT A RECORD RUN MAY CHANGE A GOLDEN. `roborazzi.test.record` is a JVM-wide system
                // property: a test that set it (106 classes did, none cleared it) put every later golden test in the
                // same fork into record mode, so a plain `testDebugUnitTest` silently rewrote stale goldens and went
                // green, and a failing `verifyRoborazziDebug` overwrote the golden it had just failed. Removing those
                // lines fixed today's tree; this guard is what keeps a new one (or any other route: a helper, a
                // default-options capture, a hand-set property) from doing it again. It copies src/test/snapshots
                // before the tests run and compares when the root suite ends, PASSED OR FAILED. Unless Gradle
                // itself asked for record mode (recordRoborazzi*, -Proborazzi.test.record=true;
                // the Roborazzi plugin sets the property on this task in its own doFirst), any changed or new golden is
                // put back and the build fails naming it. scripts/__tests__/roborazzi-record-leak.test.ts keeps the
                // source clean and asserts this guard is still wired.
                val goldenDir = project.file("src/test/snapshots")
                val guardDir = project.layout.buildDirectory.dir("tmp/golden-guard/${it.name}").get().asFile
                val guardedTest = it
                it.doFirst {
                    guardDir.deleteRecursively()
                    val before = File(guardDir, "before")
                    goldenDir.walkTopDown().filter { f -> f.isFile }.forEach { f ->
                        f.copyTo(File(before, f.relativeTo(goldenDir).path), overwrite = true)
                    }
                }
                // Runs when the root suite ends, whether tests passed or failed — a doLast alone would be skipped on
                // the failing verify, which is exactly the run that used to overwrite its golden.
                it.afterSuite(KotlinClosure2<TestDescriptor, TestResult, Unit>({ suite, _ ->
                    val before = File(guardDir, "before")
                    if (suite.parent == null && before.isDirectory &&
                        guardedTest.systemProperties["roborazzi.test.record"]?.toString() != "true"
                    ) {
                        val changed = mutableListOf<String>()
                        goldenDir.walkTopDown().filter { f -> f.isFile }.forEach { f ->
                            val rel = f.relativeTo(goldenDir).path
                            val old = File(before, rel)
                            if (!old.exists()) {
                                changed += "$rel (new)"
                                f.delete()
                            } else if (!old.readBytes().contentEquals(f.readBytes())) {
                                changed += "$rel (rewritten)"
                                old.copyTo(f, overwrite = true)
                            }
                        }
                        before.walkTopDown().filter { f -> f.isFile }.forEach { old ->
                            val rel = old.relativeTo(before).path
                            if (!File(goldenDir, rel).exists()) {
                                changed += "$rel (deleted)"
                                old.copyTo(File(goldenDir, rel), overwrite = true)
                            }
                        }
                        if (changed.isNotEmpty()) {
                            val msg = "Golden guard: ${guardedTest.path} is not a record run but changed " +
                                "${changed.size} golden(s) under src/test/snapshots; restored: " +
                                changed.joinToString() + ". Something put Roborazzi in record mode (a test that " +
                                "sets the process-wide roborazzi.test.record property, or a capture into " +
                                "src/test/snapshots with record options). Record goldens only with " +
                                "recordRoborazziDebug; a test that needs its own frame captures under build/ " +
                                "with RoborazziOptions(taskType = RoborazziTaskType.Record)."
                            File(guardDir, "violation.txt").writeText(msg)
                            guardedTest.logger.error(msg)
                        }
                    }
                }))
                it.doLast {
                    val violation = File(guardDir, "violation.txt")
                    if (violation.exists()) throw GradleException(violation.readText())
                }
            }
        }
    }

    // Emit sources + javadoc jars for Maven Central / Sonatype.
    publishing {
        singleVariant("release") {
            withSourcesJar()
            withJavadocJar()
        }
    }
}

walkEmojiFont?.let { emoji ->
    val walkFontsDir = layout.buildDirectory.dir("walk-fonts")
    val prepareWalkFonts = tasks.register<Copy>("prepareWalkFonts") {
        // Robolectric's own font set, out of the nativeruntime-dist-compat jar the test runtime already resolves.
        from({
            // Through a jar-typed artifact view: resolving the classpath's plain files asks for the root project's own
            // runtime elements too, and Gradle cannot pick one of its android-* variants for that request.
            configurations.getByName("debugUnitTestRuntimeClasspath").incoming
                .artifactView {
                    lenient(true)
                    attributes { attribute(Attribute.of("artifactType", String::class.java), "jar") }
                }.files
                .filter { it.name.startsWith("nativeruntime-dist-compat") }
                .map { zipTree(it) }
        }) {
            include("fonts/**")
            exclude("fonts/NotoColorEmoji.ttf")
        }
        from(emoji) {
            into("fonts")
            rename { "NotoColorEmoji.ttf" }
        }
        into(walkFontsDir)
    }
    android.sourceSets.getByName("test").resources.srcDir(walkFontsDir)
    tasks.matching { it.name.endsWith("UnitTestJavaRes") }.configureEach { dependsOn(prepareWalkFonts) }
}

// The NATIVE-graphics test classes and the rest never share a test JVM.
//
// Robolectric loads librobolectric-nativeruntime once per SANDBOX (a JNI library belongs to one class loader), and the
// sandbox key includes the graphics mode and the SDK level. A LEGACY-graphics sandbox loads it too, for native SQLite
// (Robolectric's default off Windows). Every copy carries its own static libc++ and exports its weak template code, and
// macOS dyld COALESCES weak definitions across images: in the second copy, the `num_get` code Skia's shader compiler
// reaches through `SkSL::stod` is bound to the FIRST copy's, which reads the second copy's locale with the first copy's
// facet ids. The JVM then dies with SIGSEGV in `codecvt<char16_t>::do_out` the first time the second copy compiles a
// RuntimeShader, which is the RippleShader behind any tap on a Compose clickable (first seen in
// SurveyChoiceDisplayRenderTest.gridIsTwoEqualColumns). hs_err shows exactly that: the first copy's
// `__stage2_float_prep` running against the second copy's codecvt facet. Linux loads JNI libraries locally, so the
// Ubuntu CI job never met it; on the Mac it depended on whether a LEGACY class happened to run first in a fork.
//
// So the NATIVE classes (all one sandbox key: NATIVE, sdk 34) run in the AGP task, where Roborazzi is wired, and every
// other class runs in a companion task finalising it, in JVMs of its own. In a NATIVE JVM the first copy is the only
// copy that compiles shaders; in the other JVMs no copy compiles one. `--tests` given to either task is passed to the
// other, and the pair fails if the filter matched nothing in both.
val nativeGraphicsAnnotation = Regex(
    """@(?:org\.robolectric\.annotation\.)?GraphicsMode\(\s*(?:org\.robolectric\.annotation\.)?GraphicsMode\.Mode\.NATIVE\s*\)""",
)
val classDeclaration = Regex("""(?m)^(?:(?:internal|public|open|abstract|data)\s+)*class\s+(\w+)""")
val packageDeclaration = Regex("""(?m)^package\s+([\w.]+)""")
/** Class-file patterns of every test class annotated NATIVE (all of them are annotated at class level). */
val nativeGraphicsTestClasses: List<String> by lazy {
    fileTree("src/test/kotlin") { include("**/*.kt") }.files.sorted().flatMap { f ->
        val text = f.readText()
        val pkg = packageDeclaration.find(text)?.groupValues?.get(1)?.replace('.', '/') ?: ""
        nativeGraphicsAnnotation.findAll(text).map { m ->
            val name = classDeclaration.find(text, m.range.last)?.groupValues?.get(1)
                ?: throw GradleException("${f.name} has a NATIVE @GraphicsMode with no class after it")
            listOf("$pkg/$name.class", "$pkg/$name\$*.class")
        }.flatten().toList()
    }
}
afterEvaluate {
    listOf("Debug", "Release").forEach { variant ->
        val main = tasks.findByName("test${variant}UnitTest") as? Test ?: return@forEach
        val rest = tasks.register<Test>("test${variant}UnitTestNonNativeGraphics") {
            description = "The ${variant.lowercase()} unit tests that do not use NATIVE graphics, in JVMs of their own."
            group = "verification"
            testClassesDirs = main.testClassesDirs
            classpath = main.classpath
            javaLauncher.set(main.javaLauncher)
            jvmArgs(main.jvmArgs ?: emptyList<String>())
            systemProperties(main.systemProperties)
            environment(main.environment)
            maxHeapSize = main.maxHeapSize
            minHeapSize = main.minHeapSize
            setForkEvery(main.forkEvery)
            maxParallelForks = main.maxParallelForks
            workingDir = main.workingDir
            inputs.files(main.inputs.files).withPropertyName("mainTaskInputs").withPathSensitivity(PathSensitivity.RELATIVE)
            exclude(nativeGraphicsTestClasses)
        }
        main.include(nativeGraphicsTestClasses)
        main.finalizedBy(rest)
        gradle.taskGraph.whenReady {
            if (!hasTask(main) && !hasTask(rest.get())) return@whenReady
            val r = rest.get()
            val fromCli = (main.filter as DefaultTestFilter).commandLineIncludePatterns +
                (r.filter as DefaultTestFilter).commandLineIncludePatterns
            if (fromCli.isEmpty()) return@whenReady
            val ran = AtomicLong()
            listOf(main, r).forEach { t ->
                (t.filter as DefaultTestFilter).setCommandLineIncludePatterns(fromCli)
                t.filter.isFailOnNoMatchingTests = false
                t.addTestListener(object : TestListener {
                    override fun beforeSuite(suite: TestDescriptor) {}
                    override fun afterSuite(suite: TestDescriptor, result: TestResult) {}
                    override fun beforeTest(testDescriptor: TestDescriptor) {}
                    override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) { ran.incrementAndGet() }
                })
            }
            r.doLast {
                if (ran.get() == 0L) throw GradleException("No tests found for given includes: $fromCli (in ${main.name} or ${r.name})")
            }
        }
    }
}

// Read version from gradle.properties
val sdkVersion: String by project

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])

                groupId = "ai.appdna"
                artifactId = "sdk-android"
                version = sdkVersion

                pom {
                    name.set("AppDNA Android SDK")
                    description.set("AppDNA SDK for Android — analytics, experiments, paywalls, onboarding, surveys, and more.")
                    url.set("https://github.com/appdna-ai-inc/appdna-sdk-android")

                    licenses {
                        license {
                            name.set("AppDNA SDK Proprietary License")
                            url.set("https://github.com/appdna-ai-inc/appdna-sdk-android/blob/main/LICENSE")
                            distribution.set("repo")
                        }
                    }

                    developers {
                        developer {
                            id.set("appdna-ai")
                            name.set("AppDNA")
                            email.set("sdk@appdna.ai")
                        }
                    }

                    scm {
                        connection.set("scm:git:git://github.com/appdna-ai-inc/appdna-sdk-android.git")
                        developerConnection.set("scm:git:ssh://github.com/appdna-ai-inc/appdna-sdk-android.git")
                        url.set("https://github.com/appdna-ai-inc/appdna-sdk-android")
                    }
                }
            }
        }

        repositories {
            // Local staging dir — used by sdk-publish CI for artifact inspection.
            maven {
                name = "LocalStaging"
                url = uri(layout.buildDirectory.dir("staging-deploy"))
            }

            // Sonatype OSSRH (Maven Central) staging repo.
            // Credentials come from env vars so they never live in version control:
            //   OSSRH_USERNAME / OSSRH_PASSWORD (Sonatype Jira account)
            //   GPG_SIGNING_KEY / GPG_SIGNING_PASSWORD (signing block below)
            // Activated by `./gradlew publishReleasePublicationToOSSRHRepository`.
            maven {
                name = "OSSRH"
                val releasesRepoUrl = "https://s01.oss.sonatype.org/service/local/staging/deploy/maven2/"
                val snapshotsRepoUrl = "https://s01.oss.sonatype.org/content/repositories/snapshots/"
                url = uri(if (sdkVersion.endsWith("SNAPSHOT")) snapshotsRepoUrl else releasesRepoUrl)
                credentials {
                    username = System.getenv("OSSRH_USERNAME") ?: ""
                    password = System.getenv("OSSRH_PASSWORD") ?: ""
                }
            }
        }
    }

    signing {
        val signingKey = System.getenv("GPG_SIGNING_KEY")
        val signingPassword = System.getenv("GPG_SIGNING_PASSWORD")
        // Only sign when keys are present (the CI publish path). Locally
        // e.g. `publishToMavenLocal` for on-branch plugin verification of the D10 seams —
        // there are no keys, so skip signing rather than fail on a missing `.asc`.
        if (signingKey != null && signingPassword != null) {
            useInMemoryPgpKeys(signingKey, signingPassword)
            sign(publishing.publications["release"])
        }
    }
}

dependencies {
    // Jetpack Compose — bumped to 2024.02.02. Compose Compiler
    // 1.5.8 + Kotlin 1.9.22 caps the supported BoM at 2024.02.02; the 2024.09.x
    // line requires Kotlin 1.9.25 + compiler 1.5.15 which is out of scope here.
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.ext)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    // Custom Tabs for every onboarding link (button, option-sheet link, rich text, agreement, warning banner).
    implementation(libs.browser)
    // Fold posture and hinge bounds (WindowInfoTracker → FoldingFeature) for the two-pane layout.
    implementation(libs.window)
    debugImplementation(libs.compose.ui.tooling)

    // Firebase Firestore for remote config
    implementation(libs.firebase.firestore)

    // Firebase Cloud Messaging for push notifications
    implementation(libs.firebase.messaging)

    // OkHttp for event ingestion
    implementation(libs.okhttp)
    // The bundled interactive map tier (Google). `compileOnly` is deliberately NOT used:
    // the whole point of D1 is that a Flutter or React Native host gets a pannable map with no
    // dependency of its own to add. That cost is real and measured — see .ai/sdk-size-budgets.json.
    implementation(libs.maps.compose)
    implementation(libs.play.services.maps)

    // Kotlin Coroutines — bumped to 1.8.1.
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    // `future { ... }` coroutine builder so suspend public APIs
    // (PushModule.requestPermission, BillingModule.purchase/getProducts/getEntitlements)
    // can expose `CompletableFuture` overloads for Java consumers.
    implementation(libs.kotlinx.coroutines.jdk8)

    // Kotlinx-collections-immutable. Backs the @Immutable
    // annotations added by J.10 on hot-path Compose-consumed config DTOs
    // (OnboardingFlowConfig, StepConfig, PaywallConfig, SurveyConfig,
    // MessageConfig, ContentBlock, …). Without ImmutableList<T>/PersistentMap<K,V>,
    // Compose's stability inference can't prove List<T> won't mutate underneath,
    // so a parent re-emit always recomposes children. Migrating the iterables
    // listed in the INCLUDE list lets Compose skip recomposition
    // when contents are structurally equal.
    implementation(libs.kotlinx.collections.immutable)

    // JSON serialization (legacy — most DTOs still use this).
    implementation(libs.org.json)
    // Kotlinx-serialization-json. Future DTOs can opt in by
    // annotating with `@Serializable`; existing DTOs are unchanged in this PR.
    implementation(libs.kotlinx.serialization.json)

    // Google Play Billing Library (plain, not -ktx; see libs.versions.toml)
    implementation(libs.billing)

    // Google Play In-App Review
    implementation(libs.play.review.ktx)

    // Google Play Install Referrer (for deferred deep links)
    implementation(libs.installreferrer)

    // WorkManager for background event upload
    implementation(libs.work.runtime.ktx)

    // ProcessLifecycleOwner observer for app-foreground/background
    // hooks (parity with iOS UIApplication.didEnterBackgroundNotification observer
    // in EventQueue.swift).
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.common.java8)

    // EncryptedSharedPreferences for sensitive on-device storage
    // (anon_id, user_id, user_traits, push token). iOS parity = Keychain.
    implementation(libs.security.crypto)

    // Coil for NetworkImage memory + disk caching.
    // Replaces the BitmapFactory.decodeStream-on-every-recomposition path.
    // Default singleton ImageLoader is configured in core/AppDNAImageLoader.kt
    // with a 25%-of-available-memory cache + 50 MB disk cache at
    // <cacheDir>/appdna_image_cache.
    implementation(libs.coil.compose)

    // Rich media catch-up to iOS parity.
    // Lottie (Airbnb) for vector animations in onboarding/messages/surveys/push.
    // Rive (state-machine animations) for richer interactive content.
    // ExoPlayer (media3) for inline video playback in messages + onboarding.
    // Coil GIF decoder so animated GIFs render in NetworkImage (otherwise Coil
    // shows the first frame as a static image).
    // AndroidSVG so vector .svg URLs (icon library, hero artwork) decode to
    // bitmaps inside NetworkImage rather than failing silently.
    implementation(libs.lottie.compose)
    implementation(libs.rive.android)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.coil.gif)
    implementation(libs.androidsvg.aar)

    // RevenueCat (optional — conditionally used).
    // Bumped to 8.x to match the public Purchases API
    // (`Purchases.sharedInstance`, `Purchases.configure(PurchasesConfiguration)`,
    // suspend `awaitOfferings()`, `awaitPurchase()`, `awaitRestore()`,
    // `awaitCustomerInfo()`) we use in integrations/RevenueCatBridge.kt.
    compileOnly(libs.revenuecat.purchases)

    // LeakCanary auto-installs in debug builds and reports
    // leaks via the Android system notification shade. Excluded from release.
    debugImplementation(libs.leakcanary.android)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // Visual snapshot harness (JVM-only; no device required)
    testImplementation(libs.robolectric)
    // Drives the real WorkManager (EventUploadWorker) in Robolectric: WorkManagerTestInitHelper + TestDriver.
    testImplementation(libs.work.testing)
    testImplementation(libs.compose.ui.test.junit4)
    // Supplies the ComponentActivity declaration that createComposeRule() launches. AGP merges
    // testImplementation manifests into the unit-test manifest because isIncludeAndroidResources=true.
    testImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    // FoldingFeature test factory: a hinge reported to the two-pane layout under Robolectric.
    testImplementation(libs.window.testing)
}
