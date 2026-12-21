import com.android.build.api.artifact.SingleArtifact
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.phonelimit"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "app.phonelimit"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// 인터넷 권한 검사. 라이브러리가 끌고 들어온 권한도 잡도록 소스가 아니라 병합된 매니페스트를 본다.
abstract class CheckNoInternetPermission : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val variantName: Property<String>

    @TaskAction
    fun check() {
        val root = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(mergedManifest.get().asFile)
            .documentElement
        // uses-permission과 uses-permission-sdk-23을 모두 본다.
        val elements = root.getElementsByTagName("*")
        val declared = (0 until elements.length)
            .map { elements.item(it) as Element }
            .filter { it.tagName.startsWith("uses-permission") }
            .any { it.getAttributeNS(ANDROID_NAMESPACE, "name") == INTERNET_PERMISSION }
        if (declared) {
            throw GradleException(
                "${variantName.get()} 변형의 병합된 매니페스트에 $INTERNET_PERMISSION 권한이 있다. " +
                    "이 앱은 인터넷 권한을 선언하지 않는다. 어디서 들어왔는지는 " +
                    "app/build/outputs/logs/manifest-merger-${variantName.get()}-report.txt에 있다.",
            )
        }
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
        const val INTERNET_PERMISSION = "android.permission.INTERNET"
    }
}

val checkNoInternetPermission = tasks.register("checkNoInternetPermission") {
    group = "verification"
    description = "모든 빌드 변형의 병합된 매니페스트에 인터넷 권한이 없는지 확인한다."
}

androidComponents {
    onVariants { variant ->
        val checkVariant = tasks.register<CheckNoInternetPermission>(
            "check${variant.name.replaceFirstChar(Char::uppercase)}NoInternetPermission",
        ) {
            variantName = variant.name
            mergedManifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        }
        checkNoInternetPermission.configure { dependsOn(checkVariant) }
    }
}

// 어느 변형의 단위 테스트를 돌리든 모든 변형을 검사한다.
tasks.withType<Test>().configureEach { dependsOn(checkNoInternetPermission) }
