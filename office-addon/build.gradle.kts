plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "org.libreoffice.androidlib"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.flux.docs.office"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.2.0"
        manifestPlaceholders["callerPermission"] = "com.flux.docs.permission.OFFICE_EDIT"
        resValue("string", "app_name", "Flux Docs Office")
        buildConfigField("String", "GIT_COMMIT", "\"83914ad49fd69f354adfcf0e218f4043d199a7bd\"")
        buildConfigField("boolean", "GOOGLE_PLAY_ENABLED", "false")
        buildConfigField("int", "MIN_WEBVIEW_VERSION", "92")
        buildConfigField("String[]", "DOCUMENT_MIME_TYPES",
            "{\"application/vnd.openxmlformats-officedocument.wordprocessingml.document\",\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet\",\"application/vnd.openxmlformats-officedocument.presentationml.presentation\",\"application/msword\",\"application/vnd.ms-excel\",\"application/vnd.ms-powerpoint\",\"application/vnd.oasis.opendocument.text\",\"application/vnd.oasis.opendocument.spreadsheet\",\"application/vnd.oasis.opendocument.presentation\"}")
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".preview"
            manifestPlaceholders["callerPermission"] = "com.flux.docs.preview.permission.OFFICE_EDIT"
        }
        release {
            // JNI callback names must remain intact.
            isMinifyEnabled = false
        }
    }
    buildFeatures { resValues = true; buildConfig = true }
    sourceSets["main"].apply {
        java.srcDir(layout.buildDirectory.dir("prepared/java"))
        res.srcDir(layout.buildDirectory.dir("prepared/res"))
        assets.srcDir(layout.buildDirectory.dir("prepared/assets"))
        jniLibs.srcDir(layout.buildDirectory.dir("prepared/jni"))
    }
    packaging {
        jniLibs.useLegacyPackaging = true
        resources.pickFirsts += setOf("META-INF/LICENSE","META-INF/LICENSE.txt","META-INF/NOTICE","META-INF/NOTICE.txt","META-INF/DEPENDENCIES")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("com.google.android.material:material:1.12.0")
    compileOnly(files(layout.buildDirectory.file("prepared/keepanno-annotations.jar")))
}
tasks.matching { it.name == "preBuild" }.configureEach {
    doFirst {
        check(layout.buildDirectory.file("prepared/.prepared").get().asFile.isFile) {
            "Prepare verified upstream Office engine first: python3 office-addon/tools/prepare_engine.py --abi x86_64"
        }
    }
}

// Release packaging must never silently reuse an upstream snapshot.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        val prepared = layout.buildDirectory.file("prepared/.prepared").get().asFile
        check(prepared.isFile && prepared.readLines().getOrNull(3) == "source-built" &&
            prepared.readLines().getOrNull(2) == "com.flux.docs.office") {
            "Release requires the locally compiled unbranded source engine and production package ID."
        }
    }
}
