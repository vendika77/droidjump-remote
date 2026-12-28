plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.vendika77.droidjump"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "io.github.vendika77.droidjump.lab"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-rdp-lab"
        ndk {
            abiFilters += providers.gradleProperty("rdpAbi").getOrElse("arm64-v8a")
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("main") {
        java.directories.add(rootProject.file("app/src/main/java").absolutePath)
        res.directories.add(rootProject.file("app/src/main/res").absolutePath)
        // Native build runs before Gradle; register concrete paths, not Providers.
        jniLibs.directories.add(layout.buildDirectory.dir("generated/rdpNative/jniLibs").get().asFile.absolutePath)
        assets.directories.add(layout.buildDirectory.dir("generated/rdpNative/assets").get().asFile.absolutePath)
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

val verifyNativeInputs = tasks.register("verifyNativeInputs") {
    doLast {
        val abi = providers.gradleProperty("rdpAbi").getOrElse("arm64-v8a")
        require(abi == "arm64-v8a" || abi == "x86_64") { "Unsupported RDP ABI" }
        val dir = layout.buildDirectory.dir("generated/rdpNative/jniLibs/$abi").get().asFile
        listOf("libdroidjump_rdp.so", "libfreerdp3.so", "libwinpr3.so").forEach {
            check(dir.resolve(it).isFile) { "Missing $it; run scripts/build-native.sh $abi lab before building" }
        }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(verifyNativeInputs) }

// No release variant: experimental networking must not ship as the main APK.
androidComponents.beforeVariants(androidComponents.selector().withBuildType("release")) { it.enable = false }
