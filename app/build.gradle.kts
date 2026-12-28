plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.vendika77.droidjump"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.vendika77.droidjump"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-stage2-dev"
        ndk {
            abiFilters += providers.gradleProperty("rdpAbi").getOrElse("arm64-v8a")
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("main") {
        jniLibs.srcDir(layout.buildDirectory.dir("generated/rdpNative/jniLibs"))
        assets.srcDir(layout.buildDirectory.dir("generated/rdpNative/assets"))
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

val verifyNativeInputs by tasks.registering {
    doLast {
        val abi = providers.gradleProperty("rdpAbi").getOrElse("arm64-v8a")
        require(abi == "arm64-v8a" || abi == "x86_64") { "Unsupported RDP ABI" }
        val dir = layout.buildDirectory.dir("generated/rdpNative/jniLibs/$abi").get().asFile
        listOf("libdroidjump_rdp.so", "libfreerdp3.so", "libwinpr3.so").forEach {
            check(dir.resolve(it).isFile) { "Missing $it; run scripts/build-native.sh $abi before building" }
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyNativeInputs) }
