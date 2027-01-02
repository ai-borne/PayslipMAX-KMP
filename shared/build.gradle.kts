import org.gradle.api.artifacts.ExternalModuleDependency
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.room)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlinxSerialization)
}

// Golden backups (docs/Plan/14a, section 6): committed `.pcda` files every target's tests read from disk. The absolute path is
// generated, so no machine path is committed, and the iOS simulator test binary (which can read host files) gets the same one.
val goldenBackupDir: String = layout.projectDirectory.dir("src/commonTest/resources/golden-backups").asFile.absolutePath
val generateGoldenBackupDir by tasks.registering {
    val out = layout.buildDirectory.dir("generated/goldenBackups/kotlin")
    inputs.property("dir", goldenBackupDir)
    outputs.dir(out)
    val source =
        "package com.payslipmax.pdfparser.repository\n\n" +
            "internal const val GOLDEN_BACKUP_DIR = \"${goldenBackupDir.replace("\\", "\\\\").replace("\"", "\\\"")}\"\n"
    doLast {
        out.get().file("com/payslipmax/pdfparser/repository/GoldenBackupDir.kt").asFile.apply {
            parentFile.mkdirs()
            writeText(source)
        }
    }
}

// The goldens are read from disk, not the classpath, so every test task (JVM and iOS) declares them: a changed golden reruns the tests.
tasks.withType<AbstractTestTask>().configureEach {
    inputs.dir(goldenBackupDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("goldenBackups")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // iOS targets
    val isMac = System.getProperty("os.name").orEmpty().contains("Mac", ignoreCase = true)
    val xcodeDeveloperDir =
        providers.environmentVariable("DEVELOPER_DIR")
            .orElse(
                if (isMac && file("/usr/bin/xcode-select").exists()) {
                    providers.exec {
                        commandLine("xcode-select", "-p")
                    }.standardOutput.asText.map { it.trim() }
                } else {
                    providers.provider { "/Applications/Xcode.app/Contents/Developer" }
                },
            )
            .orElse("/Applications/Xcode.app/Contents/Developer")
            .get()

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "shared"
            isStatic = true
        }
        iosTarget.binaries.all {
            val isSimulator = iosTarget.name.contains("Simulator") || iosTarget.name.endsWith("X64")
            val platform = if (isSimulator) "iphonesimulator" else "iphoneos"
            val sdk = if (isSimulator) "iPhoneSimulator" else "iPhoneOS"
            linkerOpts(
                "-L$xcodeDeveloperDir/Toolchains/XcodeDefault.xctoolchain/usr/lib/swift/$platform",
                "-L$xcodeDeveloperDir/Platforms/$sdk.platform/Developer/SDKs/$sdk.sdk/usr/lib/swift",
                "-lswift_Concurrency",
                "-lswiftCore",
                "-lswiftFoundation",
            )
        }
        iosTarget.compilations.all {
            compileTaskProvider.configure {
                compilerOptions {
                    freeCompilerArgs.add("-Xexpect-actual-classes")
                }
            }
        }
    }

    sourceSets.all {
        if (name.startsWith("ios")) {
            languageSettings {
                optIn("kotlinx.cinterop.ExperimentalForeignApi")
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.androidx.room.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.koin.core)
            implementation(libs.kotlinx.serialization.json)
            // Amazon Appstore support pulls in amazon-appstore-sdk, which ships an
            // AndroidManifest-registered BroadcastReceiver with pre-verifier bytecode that
            // crashes Robolectric's Application bootstrap (java.lang.VerifyError) on every
            // composeApp unit test. This app ships on Play Store + App Store only.
            implementation(project.dependencies.create(libs.revenuecat.purchases.kmp.core.get()) as ExternalModuleDependency) {
                exclude(group = "com.revenuecat.purchases", module = "purchases-store-amazon")
            }
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(project(":shared-test-fixtures"))
        }
        commonTest.configure { kotlin.srcDir(generateGoldenBackupDir) }

        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.pdfbox.android)
            implementation(libs.litertlm.android)
            implementation(libs.firebase.analytics)
            implementation(libs.firebase.crashlytics)
            // Play Asset Delivery — Tier 6 base model on-demand install (AndroidGemmaBaseModelInstaller)
            implementation(libs.play.asset.delivery)
            implementation(libs.play.asset.delivery.ktx)
            // Play In-App Review — Priority 3 rating prompt (ReviewRequester.android.kt)
            implementation(libs.play.review)
            // Orders Bank page scanner (MlKitScanSource): the one new library of Phase 4, 16.0.0 released 2025-09-29
            implementation(libs.mlkit.document.scanner)
        }

        val androidUnitTest by getting {
            dependencies {
                implementation("org.json:json:20260719")
                implementation(libs.mockk)
                implementation("org.robolectric:robolectric:4.12.2")
                implementation("org.xerial:sqlite-jdbc:3.45.1.0")
                implementation("androidx.test:core:1.6.1")
                implementation(libs.androidx.room.testing)
            }
        }

        iosMain.dependencies {
            // iOS native frameworks like PDFKit are imported automatically via platform libraries
        }

        // IosPayslipDatabaseUpgradeTest: Room's MigrationTestHelper on the native sqlite driver.
        iosTest.dependencies {
            implementation(libs.androidx.room.testing)
        }
    }
}

android {
    namespace = "com.payslipmax.pdfparser.shared"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
    }
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
    sourceSets {
        // Room's MigrationTestHelper loads each version's exported schema JSON as a test asset.
        getByName("test") {
            assets.srcDirs("$projectDir/schemas")
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// Forward opt-in local-corpus system properties to the forked unit-test JVM so the
// developer-only CorpusCaptureTest / PlatformPdfParserTest can locate real PDFs. These are
// absent in CI, so the gated tests skip cleanly and no machine-specific paths are committed.
tasks.withType<Test>().configureEach {
    // A phone-sized heap for every shared unit test (Gradle's default is 512 MB): a full 120-page Part II vault backs up and restores
    // inside it (Part2VaultScaleJvmTest), so a change that copies the vault again fails here as OutOfMemoryError, not on a user's phone.
    // It also keeps that test's sampled "extra heap" honest: in a larger heap uncollected garbage made it swing 130-283 MB between runs.
    maxHeapSize = "256m"
    listOf(
        "payslip.localCorpus",
        "payslip.localCorpus.json",
        "payslip.localCorpus.password",
        "payslip.localCorpus.minYear",
        "payslip.localCorpus.out",
        // LocalBackupRestoreTest: the owner's real `.pcda` backups, restored on this machine only (docs/Plan/14a, D7).
        "payslip.localBackups",
        "payslip.localBackups.password",
    ).forEach { key ->
        System.getProperty(key)?.let { systemProperty(key, it) }
    }
}

// Forward corpus paths into the iOS Simulator test binary. simctl spawn does not inherit the
// host environment; it only passes through vars prefixed with SIMCTL_CHILD_. Set these in your
// shell before calling ./gradlew iosSimulatorArm64Test:
//   export SIMCTL_CHILD_PAYSLIP_LOCAL_CORPUS="/path/to/Pay Slip Elements"
//   export SIMCTL_CHILD_PAYSLIP_LOCAL_CORPUS_JSON="/path/to/payslips_data_standardized.json"
//   export SIMCTL_CHILD_PAYSLIP_LOCAL_CORPUS_TOKENS_OUT="/tmp/ios_corpus_tokens"   # IosTokenCaptureTest
// The test reads PAYSLIP_LOCAL_CORPUS / PAYSLIP_LOCAL_CORPUS_JSON (without prefix) at runtime
// because simctl strips the SIMCTL_CHILD_ prefix before setting the child's env.

// IosPayslipDatabaseUpgradeTest reads the exported Room schemas from here; simctl only forwards SIMCTL_CHILD_-prefixed variables.
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_PAYSLIP_SCHEMA_DIR", "$projectDir/schemas")
}

// KSP: generate Room _Impl for every KMP target
// Firebase BOM: pins firebase-analytics/crashlytics versions (must be in legacy block, not KMP sourceSet)
dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspIosX64", libs.androidx.room.compiler)
    add("kspIosArm64", libs.androidx.room.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room.compiler)
    add("androidMainImplementation", platform(libs.firebase.bom))
    // Raises the versions PDFBox and Firebase Analytics bring in, for security fixes. A constraint adds no library by itself.
    constraints {
        add("androidMainImplementation", libs.bouncycastle.bcprov)
        add("androidMainImplementation", libs.bouncycastle.bcpkix)
        add("androidMainImplementation", libs.bouncycastle.bcutil)
        add("androidMainImplementation", libs.guava)
    }
}
