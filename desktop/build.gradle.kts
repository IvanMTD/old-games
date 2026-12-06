plugins {
    application
}

val lwjglVersion = libs.versions.lwjgl.get()
val osName = System.getProperty("os.name").lowercase()

val nativeClassifier = when {
    osName.contains("win") -> "natives-windows"
    osName.contains("mac") -> "natives-macos"
    else -> "natives-linux"
}

dependencies {
    implementation(project(":core"))

    implementation("org.lwjgl:lwjgl:$lwjglVersion")
    implementation("org.lwjgl:lwjgl-glfw:$lwjglVersion")
    implementation("org.lwjgl:lwjgl-opengl:$lwjglVersion")
    implementation("org.lwjgl:lwjgl-openal:$lwjglVersion")
    implementation("org.lwjgl:lwjgl-stb:$lwjglVersion")
    implementation("org.lwjgl:lwjgl-assimp:$lwjglVersion")

    runtimeOnly("org.lwjgl:lwjgl:$lwjglVersion:$nativeClassifier")
    runtimeOnly("org.lwjgl:lwjgl-glfw:$lwjglVersion:$nativeClassifier")
    runtimeOnly("org.lwjgl:lwjgl-opengl:$lwjglVersion:$nativeClassifier")
    runtimeOnly("org.lwjgl:lwjgl-openal:$lwjglVersion:$nativeClassifier")
    runtimeOnly("org.lwjgl:lwjgl-stb:$lwjglVersion:$nativeClassifier")
    runtimeOnly("org.lwjgl:lwjgl-assimp:$lwjglVersion:$nativeClassifier")

    implementation(libs.h2)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

// Миграции лежат в общем каталоге db/migration и попадают в classpath как migration/*.sql.
sourceSets["main"].resources.srcDir(rootProject.file("db"))

application {
    mainClass.set("ru.morgan.oldgames.desktop.DesktopLauncher")
    applicationDefaultJvmArgs = listOf(
        "-Dfile.encoding=UTF-8",
        "-Dsun.stdout.encoding=UTF-8",
        "-Dsun.stderr.encoding=UTF-8"
    )
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}

// Скриншоты для приёмки рендера: ./gradlew :desktop:run --args="--screenshot ..."
tasks.withType<JavaExec>().configureEach {
    systemProperty("java.awt.headless", "false")
}
