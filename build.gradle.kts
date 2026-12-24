import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.4.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        val localStudio = providers.gradleProperty("localAndroidStudioPath").orNull?.trim().orEmpty()
        if (localStudio.isNotEmpty() && file(localStudio).exists()) {
            local(localStudio)
        } else {
            androidStudio(providers.gradleProperty("androidStudioVersion").get())
        }
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

intellijPlatform {
    pluginConfiguration {
        id = "com.rajkiran20.agymeter"
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")
        description = """
            Monitors Antigravity AI usage quotas directly from the Android Studio status bar (macOS):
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

    buildSearchableOptions = false
}

tasks {
    test {
        useJUnitPlatform()
    }
}
