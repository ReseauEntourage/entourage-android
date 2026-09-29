import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.navigation.safeargs)
    alias(libs.plugins.google.services)
    jacoco
}

fun String.runCommand(currentWorkingDir: File = file("./")): String {
    return providers.exec {
        workingDir = currentWorkingDir
        commandLine = this@runCommand.split("\\s".toRegex())
    }.standardOutput.asText.get().trim()
}

// Valeurs calculées une fois, au niveau du script (et non dans `android { }`, dont le receveur est
// ApplicationExtension) : elles servent à android { }, base { } et androidComponents { }.
// Java versions
val sourceCompatibilityVersion = JavaVersion.VERSION_21
val targetCompatibilityVersion = JavaVersion.VERSION_21

// App versions
val isReleaseOrPreprod = project.gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true)||it.contains("preprod", ignoreCase = true) }

val versionMajor = 15
val versionMinor = 6

// Use a fixed version for debug builds to speed up configuration and enable caching
val versionPatch = if (isReleaseOrPreprod) {
    "git rev-list HEAD --count".runCommand().toIntOrNull() ?: 0
} else {
    1000
}

val versionBranchName = if (isReleaseOrPreprod) {
    "git rev-parse --abbrev-ref HEAD".runCommand()
} else {
    "debug"
}
val versionCodeInt = (versionMajor * 100 + versionMinor) * 10000 + versionPatch % 10000
val versionNameProd = "${versionMajor}.${versionMinor}.${versionPatch}"
val appBundleName = System.getenv("APPBUNDLE_NAME") ?: "app"

val entourageURLProd = "https://api.entourage.social/api/v1/"
val entourageURLStaging = "https://api-preprod.entourage.social/api/v1/"
val deepLinksSchemeProd = "entourage"
val deepLinksSchemeStaging = "entourage-staging"
val deepLinksSchemeDebug = "entourage-debug"
val deepLinksURLProd = "www.entourage.social"
val deepLinksURLStaging = "preprod.entourage.social"
val deepLinksURLDebug = "debug-preprod.entourage.social"

val localTestAccountLogin = System.getenv("TEST_ACCOUNT_LOGIN")?.let { login -> "\""+ login+ "\"" }
    ?: findProperty("entourageTestLogin") as String?
    ?: "\"\""
val localTestAccountPwd = System.getenv("TEST_ACCOUNT_PWD")?.let { login -> "\""+ login+ "\"" }
    ?: findProperty("entourageTestPwd") as String?
    ?: "\"\""

android {
    buildFeatures {
        viewBinding = true
        dataBinding = true
        compose = true
    }
    bundle {
        language {
            enableSplit = false
        }
    }

    compileSdk = 37
    buildToolsVersion = "36.1.0"


    buildFeatures.buildConfig = true

    androidResources{
        localeFilters.addAll(listOf("en", "fr", "de", "pl", "es","uk", "ro", "ar"))
    }

    defaultConfig {
        manifestPlaceholders += mapOf(
            "deepLinksHostName" to deepLinksURLProd,
            "deepLinksScheme" to deepLinksSchemeProd
        )
        applicationId = "social.entourage.android"

        minSdk = 24 /*August 2016: Android 7.0, Nougat*/
        targetSdk = 37

        // Making either of these two values dynamic in the defaultConfig will
        // require a full APK build and reinstallation because the AndroidManifest.xml
        // must be updated.
        versionCode =1000
        versionName ="10.0"

        buildConfigField("String", "VERSION_FULL_NAME", "\"" + versionNameProd + "\"")
        buildConfigField("String", "VERSION_DISPLAY_BRANCH_NAME", "\"" + versionBranchName + "\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("String", "ENTOURAGE_URL", "\"${entourageURLProd}\"")
        buildConfigField("String", "TEST_ACCOUNT_LOGIN", localTestAccountLogin)
        buildConfigField("String", "TEST_ACCOUNT_PWD", localTestAccountPwd)
    }

    testOptions {
        unitTests.all {
            it.jvmArgs("-XX:+EnableDynamicAgentLoading")
        }
    }

    signingConfigs {
        create("googleplay") {
            val keystorePass= System.getenv("KEYSTORE_PASS") ?: findProperty("entourageKeystorePassword") as String? ?: ""
            keyAlias = "googleplay"

            keyPassword = keystorePass
            storeFile = file("../keystore/googleplay-keystore.jks")
            storePassword = keystorePass
        }
        getByName("debug") {
            storeFile = file("../keystore/debug.keystore")
        }
    }
    flavorDimensions += listOf("app")

    productFlavors {
        create("entourage") {
            dimension = "app"
            val apiKey = (System.getenv("ApiKey")
                ?: findProperty("entourageApiKey") as String?
                ?: "")
            buildConfigField("String", "API_KEY", "\"$apiKey\"")
            val hmacSecret = (System.getenv("HMAC_SECRET_ANDROID")
                ?: findProperty("entourageHmacSecret") as String?
                ?: "")
            buildConfigField("String", "HMAC_SECRET", "\"$hmacSecret\"")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getAt("googleplay")
            isDebuggable = false
            ndk {
                debugSymbolLevel = "FULL"
            }
            buildConfigField("String", "ENTOURAGE_URL", "\"${entourageURLProd}\"")
            buildConfigField("String", "DEEP_LINKS_SCHEME", "\"${deepLinksSchemeProd}\"")
            buildConfigField("String", "DEEP_LINKS_URL", "\"${deepLinksURLProd}\"")
            buildConfigField("int", "PEDAGO_CREATE_EVENT_ID", "15")
            buildConfigField("int", "PEDAGO_CREATE_GROUP_ID", "37")
            buildConfigField("int", "PEDAGO_ACTION_SECTION_ID", "34")
            buildConfigField("String", "PEDAGO_GUIDE_ID", "\"eOB7jU8NNODY\"")
        }

        create("preprod") {
            signingConfig = signingConfigs.getAt("googleplay")
            isDebuggable = false
            applicationIdSuffix = ".preprod"
            manifestPlaceholders += mapOf(
                "deepLinksHostName" to deepLinksURLStaging,
                "deepLinksScheme" to deepLinksSchemeStaging
            )
            buildConfigField("String", "ENTOURAGE_URL", "\"${entourageURLStaging}\"")
            buildConfigField("String", "DEEP_LINKS_SCHEME", "\"${deepLinksSchemeStaging}\"")
            buildConfigField("String", "DEEP_LINKS_URL", "\"${deepLinksURLStaging}\"")
            buildConfigField("int", "PEDAGO_CREATE_EVENT_ID", "32")
            buildConfigField("int", "PEDAGO_CREATE_GROUP_ID", "33")
            buildConfigField("int", "PEDAGO_ACTION_SECTION_ID", "33")
            buildConfigField("String", "PEDAGO_GUIDE_ID", "\"eyck8DuIn3cI\"")
        }

        debug {
            enableAndroidTestCoverage = true
            enableUnitTestCoverage = true
            isDefault = true
            signingConfig = signingConfigs.getAt("debug")
            applicationIdSuffix = ".debug"
            manifestPlaceholders += mapOf(
                "deepLinksHostName" to deepLinksURLDebug,
                "deepLinksScheme" to deepLinksSchemeDebug)
            buildConfigField("String", "ENTOURAGE_URL", "\"${entourageURLStaging}\"")
            buildConfigField("String", "DEEP_LINKS_SCHEME", "\"${deepLinksSchemeDebug}\"")
            buildConfigField("String", "DEEP_LINKS_URL", "\"${deepLinksURLDebug}\"")
            buildConfigField("int", "PEDAGO_CREATE_EVENT_ID", "32")
            buildConfigField("int", "PEDAGO_CREATE_GROUP_ID", "33")
            buildConfigField("int", "PEDAGO_ACTION_SECTION_ID", "33")
            buildConfigField("String", "PEDAGO_GUIDE_ID", "\"eyck8DuIn3cI\"")
        }
    }

    compileOptions {
        sourceCompatibility = sourceCompatibilityVersion
        targetCompatibility = targetCompatibilityVersion
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/notice.txt", "META-INF/NOTICE.txt", "META-INF/NOTICE", "META-INF/license.txt", "META-INF/LICENSE.txt", "META-INF/LICENSE", "META-INF/ASL2.0", "META-INF/DEPENDENCIES"
            )
        }
    }

    lint {
        checkReleaseBuilds = isReleaseOrPreprod
        abortOnError = false
        disable += listOf("InvalidPackage")
        ignoreTestSources = true
        checkDependencies = false
    }
    namespace = "social.entourage.android"
}

// androidComponents, aboutLibraries et base sont des extensions du PROJET, pas de `android { }` : les déclarer
// dans ce bloc ne marchait que par résolution implicite sur le receveur englobant (alerte "Suspicious receiver").
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(versionCodeInt)
            output.versionName.set(versionNameProd)
        }
    }
}

aboutLibraries {
    offlineMode.set(true)
}

base {
    archivesName.set("$appBundleName-$versionNameProd")
}

configurations.all {
    resolutionStrategy {
        force("com.google.protobuf:protobuf-javalite:3.25.1")
    }
    exclude(group = "com.google.android.play", module = "core")
    exclude(group = "com.google.android.play", module = "core-ktx")
}

aboutLibraries {
    // keep it empty
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.okhttp.bom))

    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.coordinatorlayout)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.compose.ui.text.android)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.runtime.livedata)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.tape)
    implementation(libs.timber)

    //https://firebase.google.com/support/release-notes/android
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.inappmessaging.display)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.config)
    //implementation("com.google.firebase:firebase-perf")

    //implementation gmsDependencies.values()
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location) //v19 needs refactoring
    //implementation("com.google.android.libraries.places:places-compat:2.6.0")
    implementation(libs.places)

    //implementation networkDependencies.values()
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.retrofit)
    implementation(libs.okhttp)
    implementation(libs.logging.interceptor)

    //implementation uiDependencies.values()
    implementation(libs.material.datetime.picker)
    implementation(libs.fab)
    implementation(libs.cropme)
    implementation(libs.ucrop)
    implementation(libs.maps.utils.ktx)
    implementation(libs.material)
    implementation(libs.glide)
    implementation(libs.androidsvg)
    implementation(libs.shortcut.badger)
    implementation(libs.keyboard.visibility.event)
    ksp(libs.glide.ksp)

    //entourageImplementation facebookDependencies.values()
    implementation(libs.facebook.android.sdk)
    implementation(libs.facebook.core)
    implementation(libs.shimmer)
    compileOnly(libs.javax.annotation)

    // Instrumentation tests
    androidTestImplementation(libs.bundles.androidx.test)
    // Déclare l'activité hôte de FragmentScenario dans l'APK debug (sinon "Unable to resolve activity")
    debugImplementation(libs.androidx.fragment.testing.manifest)
    androidTestImplementation(libs.androidx.espresso.contrib) {
        exclude(group = "com.google.protobuf", module = "protobuf-lite")
    }
    androidTestImplementation(libs.bundles.espresso.test)
    androidTestImplementation(libs.barista) {
        exclude(group = "com.google.protobuf", module = "protobuf-lite")
        exclude(group = "org.jetbrains.kotlin")
    }
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.test.core)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.inline)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.test)

    implementation(libs.flexbox)
    implementation(libs.navigation.fragment.ktx)
    implementation(libs.navigation.ui.ktx)
    implementation(libs.lottie)
    implementation(libs.transition)
    implementation(libs.play.app.update.ktx)
    implementation(libs.play.asset.delivery)
    implementation(libs.play.asset.delivery.ktx)
    implementation(libs.play.feature.delivery)
    implementation(libs.play.feature.delivery.ktx)
    implementation(libs.play.review)
    implementation(libs.play.review.ktx)
    implementation(libs.speed.dial)
    implementation(libs.firebase.database)
    implementation(libs.bundles.ktor)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.auth.api.phone)
    //UNCOMMENT FOR VIDEO CALL FEATURE
    //implementation("com.dafruits:webrtc:123.0.0")
    implementation(libs.bundles.oss)

    // Ajout du dictionnaire de rétrocompatibilité (Desugaring)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}

// Résout le chemin complet vers adb : Gradle n'hérite pas toujours du PATH du shell interactif,
// donc un simple "adb" échoue parfois ("A problem occurred starting process 'command 'adb''")
// même quand adb fonctionne très bien en ligne de commande.
fun adbExecutable(): String {
    val sdkDir = System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
        ?: run {
            val localPropsFile = rootProject.file("local.properties")
            if (localPropsFile.exists()) {
                val props = Properties()
                localPropsFile.inputStream().use { props.load(it) }
                props.getProperty("sdk.dir")
            } else null
        }
    val isWindows = System.getProperty("os.name").contains("Windows", ignoreCase = true)
    val adbName = if (isWindows) "adb.exe" else "adb"
    return sdkDir?.let { File(it, "platform-tools/$adbName").absolutePath } ?: adbName
}

fun adbCommand(vararg args: String): List<String> {
    val deviceId = (project.findProperty("deviceId") as? String)?.takeIf { it.isNotBlank() }
    val command = mutableListOf(adbExecutable())
    if (deviceId != null) {
        command.add("-s")
        command.add(deviceId)
    }
    command.addAll(args)
    return command
}

tasks.register<Exec>("clearSnapshots") {
    group = "verification"
    description = "Vider les snapshots sur le device"
    commandLine(adbCommand("shell", "rm", "-rf", "/sdcard/Download/entourage_snapshots/*"))
    isIgnoreExitValue = true
}

tasks.register<Exec>("pullSnapshots") {
    group = "verification"
    description = "Transférer les snapshots du device vers le répertoire local et vider le device"

    val localDir = File(project.layout.buildDirectory.asFile.get(), "reports/snapshots")
    doFirst {
        if (!localDir.exists()) localDir.mkdirs()
    }

    commandLine(adbCommand("pull", "/sdcard/Download/entourage_snapshots/.", localDir.absolutePath))

    isIgnoreExitValue = true
    finalizedBy("clearSnapshots")
}

tasks.register<Exec>("clearE2EScreenshots") {
    group = "verification"
    description = "Vider les screenshots des scénarios E2E sur le device"
    commandLine(adbCommand("shell", "rm", "-rf", "/sdcard/Download/test_screenshot/*"))
    isIgnoreExitValue = true
}

// Run complet (sans filtre de classe) : on part d'un dossier de captures vide sur le device, sinon les
// captures d'un scénario sauté restent celles d'un run précédent. Un run filtré sur une classe ne vide rien
// (E2EScreenshot vide de toute façon le dossier de chaque scénario à sa première capture).
if (!project.hasProperty("android.testInstrumentationRunnerArguments.class")) {
    tasks.configureEach {
        if (name.startsWith("connected") && name.endsWith("AndroidTest")) dependsOn("clearE2EScreenshots")
    }
}

tasks.register<Exec>("pullE2EScreenshots") {
    group = "verification"
    description = "Transférer les screenshots des scénarios E2E vers test_screenshot/ à la racine du projet"

    val localDir = File(rootDir, "test_screenshot")
    doFirst {
        if (!localDir.exists()) localDir.mkdirs()
    }

    commandLine(adbCommand("pull", "/sdcard/Download/test_screenshot/.", localDir.absolutePath))

    isIgnoreExitValue = true
    finalizedBy("clearE2EScreenshots")
}

// Rapport de coverage des tests instrumentés, sans le code généré (databinding, R, BuildConfig).
// Lire les données déjà collectées : ./gradlew :app:createEntourageDebugCoverageReport puis :app:entourageDebugCoverageReport
tasks.register<JacocoReport>("entourageDebugCoverageReport") {
    group = "verification"
    description = "Rapport de coverage androidTest (entourageDebug) hors code généré"
    dependsOn("compileEntourageDebugKotlin", "compileEntourageDebugJavaWithJavac")
    mustRunAfter("connectedEntourageDebugAndroidTest")

    val excludes = listOf(
        "**/databinding/**",
        "**/DataBinderMapperImpl*",
        "**/DataBindingTriggerClass*",
        "**/BR.class",
        "**/R.class",
        "**/R$*.class",
        "**/BuildConfig.*",
        "com/bumptech/glide/**",
    )
    classDirectories.setFrom(
        fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/entourageDebug/compileEntourageDebugKotlin/classes")) { exclude(excludes) },
        fileTree(layout.buildDirectory.dir("intermediates/javac/entourageDebug/compileEntourageDebugJavaWithJavac/classes")) { exclude(excludes) },
    )
    sourceDirectories.setFrom(files("src/main/java", "src/main/kotlin"))
    executionData.setFrom(
        fileTree(layout.buildDirectory.dir("outputs/code_coverage/entourageDebugAndroidTest/connected")) { include("**/*.ec") }
    )
    reports {
        html.required.set(true)
        xml.required.set(true)
    }
}
