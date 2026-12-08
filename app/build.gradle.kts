import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.remoteplus"
    compileSdk = 36
    ndkVersion = "28.0.13004108"
    defaultConfig {
        applicationId = "com.remoteplus"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.8.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk.abiFilters += setOf("arm64-v8a", "x86_64")
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    buildFeatures.compose = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)

abstract class BuildRustJni @Inject constructor(private val processes: ExecOperations) : DefaultTask() {
    @get:Internal
    abstract val workspace: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val sources: FileTree
        get() = workspace.get().asFileTree.matching { exclude("target/**") }

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    val ndkVersionFile: RegularFile
        get() = ndkDirectory.file("source.properties").get()

    @get:Internal
    abstract val ndkDirectory: DirectoryProperty

    @get:LocalState
    abstract val cargoTarget: DirectoryProperty

    @get:OutputDirectory
    abstract val libraries: DirectoryProperty

    @TaskAction
    fun build() {
        processes.exec {
            workingDir(workspace.get().asFile)
            // cargo-ndk can print its process environment on panic.
            val toolchainEnvironment = setOf(
                "PATH", "PATHEXT", "SYSTEMROOT", "SYSTEMDRIVE", "WINDIR", "COMSPEC",
                "TEMP", "TMP", "TMPDIR", "HOME", "USERPROFILE", "LOCALAPPDATA", "APPDATA",
                "CARGO_HOME", "RUSTUP_HOME",
            )
            setEnvironment(System.getenv().filterKeys { it.uppercase() in toolchainEnvironment })
            environment("ANDROID_NDK_HOME", ndkDirectory.get().asFile)
            environment("CARGO_TARGET_DIR", cargoTarget.get().asFile)
            commandLine(
                "cargo", "ndk", "-t", "arm64-v8a", "-t", "x86_64", "--platform", "26",
                "-o", libraries.get().asFile.absolutePath, "build", "-p", "ir-jni", "--release", "--locked",
            )
        }
    }
}

val rustJni = tasks.register<BuildRustJni>("buildRustJni") {
    workspace.set(rootProject.layout.projectDirectory.dir("native"))
    ndkDirectory.set(androidComponents.sdkComponents.ndkDirectory)
    cargoTarget.set(layout.buildDirectory.dir("rust-target"))
    libraries.set(layout.buildDirectory.dir("generated/rustJniLibs"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(rustJni, BuildRustJni::libraries)
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:remote"))
    implementation(project(":core:nativebridge"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ai"))
    implementation(project(":core:speech"))
    implementation(project(":core:iot"))
    implementation(project(":feature:devices"))
    implementation(project(":feature:remote"))
    implementation(project(":feature:energy"))
    implementation(project(":feature:automation"))
    implementation(project(":feature:assistant"))
    implementation(project(":feature:settings"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.compose.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
