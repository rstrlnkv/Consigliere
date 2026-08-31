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
