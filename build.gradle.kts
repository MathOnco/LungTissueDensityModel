plugins {
    kotlin("jvm") version "2.3.0"
    application
}

kotlin {
    jvmToolchain(25)
}

sourceSets {
    main {
        java {
            srcDir(".")
            include("_Raf/_Thesis/**")
            include("HAL/**")
        }
        kotlin {
            srcDir(".")
            include("_Raf/_Thesis/**")
        }
//        java {
//            srcDir(".")
//            exclude("build/**")
//            exclude(".gradle/**")
//            exclude(".idea/**")
//            exclude("_Raf/")
//        }
//        kotlin {
//            srcDir("_Raf/_Thesis")
//        }
    }
}

dependencies {
    val lwjglVersion = "3.3.6"

    implementation(platform("org.lwjgl:lwjgl-bom:$lwjglVersion"))

    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-opengl")
    implementation("org.lwjgl:lwjgl-glfw")

    runtimeOnly("org.lwjgl:lwjgl::natives-windows")
    runtimeOnly("org.lwjgl:lwjgl-opengl::natives-windows")
    runtimeOnly("org.lwjgl:lwjgl-glfw::natives-windows")

    runtimeOnly("org.lwjgl:lwjgl::natives-macos")
    runtimeOnly("org.lwjgl:lwjgl-opengl::natives-macos")
    runtimeOnly("org.lwjgl:lwjgl-glfw::natives-macos")

    runtimeOnly("org.lwjgl:lwjgl::natives-macos-arm64")
    runtimeOnly("org.lwjgl:lwjgl-opengl::natives-macos-arm64")
    runtimeOnly("org.lwjgl:lwjgl-glfw::natives-macos-arm64")
}

application {
    mainClass.set("RunnerKt")
}

tasks.withType<JavaExec>().configureEach {
    standardOutput = System.out
    errorOutput = System.err
    isIgnoreExitValue = false
    workingDir = project.projectDir
}