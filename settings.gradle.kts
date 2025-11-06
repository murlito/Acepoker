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
        maven {
            url = uri("https://jitpack.io")
        }
        maven {
            url = uri("http://raw.github.com/saki4510t/libcommon/master/repository/")
            isAllowInsecureProtocol = true
        }
    }
}

rootProject.name = "USBCameraStreamer"
include(":app")
// include(":opencv")  // Disabled - OpenCV module not imported yet
