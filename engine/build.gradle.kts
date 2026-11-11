plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    // Sources are declared an input, not merely read: `PurityTest` walks `src/main/kotlin`
    // off disk, and without this line an edit under it does not invalidate the cache — the
    // task stays UP-TO-DATE and the check green, having never run. The same argument is
    // recorded in the `tasks.withType<Test>` block of `app/build.gradle.kts`.
    inputs.dir("src/main/kotlin").withPropertyName("engineSources")
    // The build file is an input because `PurityTest` reads it as text off disk, not through
    // the classpath: with the build cache on, a dependency added here leaves this task
    // UP-TO-DATE and then FROM-CACHE after `rm -rf engine/build`, and the check never runs.
    inputs.file("build.gradle.kts").withPropertyName("engineBuildFile")
}

/**
 * Сыграть партию на стенде и напечатать расшифровку — `./gradlew :engine:play`.
 *
 * Стенд живёт в тестовых исходниках намеренно: он ничего не добавляет движку и никуда
 * не уезжает в сборку приложения. Задача существует затем, что половина вопросов о правилах
 * начинается словами «а что будет, если» — на такой вопрос `assertEquals` не отвечает,
 * потому что ожидаемое ещё неизвестно.
 */
tasks.register<JavaExec>("play") {
    group = "verification"
    description = "Сыграть партию на стенде движка и напечатать расшифровку"
    mainClass.set("me.strlnkv.mafia.engine.play.PlaygroundKt")
    classpath = sourceSets["test"].runtimeClasspath
}

/**
 * Пополнить корпус записанных партий — `./gradlew :engine:record`.
 *
 * Руками и осознанно: корпус существует затем, что он **не меняется** вместе с движком.
 * Пополнять его каждой сборкой значит потерять весь смысл слоя.
 *
 * `-Prerecord=<seed>[,<seed>]` вместо пополнения переписывает ожидаемый итог партии по ленте,
 * что уже лежит в корпусе: единственная дверь к осознанной пересборке ожидаемого.
 */
tasks.register<JavaExec>("record") {
    group = "verification"
    description = "Сыграть партии и записать их в корпус архивов"
    mainClass.set("me.strlnkv.mafia.engine.ArchiveCorpusTestKt")
    classpath = sourceSets["test"].runtimeClasspath
    if (project.hasProperty("rerecord")) args(project.property("rerecord").toString())
}
