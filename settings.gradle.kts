pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://raw.githubusercontent.com/saki4510t/libcommon/master/repository") }
        maven { url = uri("http://raw.github.com/saki4510t/libcommon/master/repository/") }
    }
}

rootProject.name = "USBCameraStreamer"
include(":app")
// include(":opencv")  // Using AAR instead of module
