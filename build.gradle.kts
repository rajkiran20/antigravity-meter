import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.4.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

kotlin {
    jvmToolchain(21)
    compilerOptions {
        // Match bundled Kotlin runtime in oldest supported platform (253 / 2025.3 bundles Kotlin 2.2.20)
        apiVersion.set(KotlinVersion.KOTLIN_2_2)
        languageVersion.set(KotlinVersion.KOTLIN_2_2)
    }
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        val localIde = providers.gradleProperty("localIdePath").orNull?.trim().orEmpty()
        if (localIde.isNotEmpty() && file(localIde).exists()) {
            local(localIde)
        } else {
            intellijIdea(providers.gradleProperty("intellijPlatformVersion").get())
        }
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Required by IntelliJ 2025.3+ JUnit5TestSessionListener on test classpath
    testRuntimeOnly("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        id = "com.rajkiran20.agymeter"
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")
        description = """
            Monitors Antigravity AI usage quotas directly from the IntelliJ IDEA and Android Studio status bar (macOS):
            <ul>
              <li>Gemini — Remaining 5-hour &amp; Weekly quota bars with IST reset times</li>
              <li>Claude / OpenAI — Remaining 5-hour &amp; Weekly quota bars with IST reset times</li>
              <li>Minimalist Antigravity monochrome status bar icon with warning/critical badge dot</li>
              <li>Auto-refreshes quota when clicking the status bar icon</li>
              <li>Per-cycle threshold notifications at 20%, 10%, and 5%</li>
            </ul>
        """.trimIndent()

        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            untilBuild = provider { null }
        }
    }

    pluginVerification {
        ides {
            recommended()
        }
    }

    buildSearchableOptions = false
}

tasks {
    test {
        useJUnitPlatform()
    }
}
