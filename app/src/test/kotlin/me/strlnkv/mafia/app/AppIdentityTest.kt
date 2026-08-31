package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Имя приложения живёт в одном месте.
 *
 * Проверок здесь две, и вторая важнее первой. Первая: манифест и экраны называют
 * приложение одним и тем же словом. Вторая: слово это **не рассыпано литералами** —
 * иначе следующее переименование сделают дважды и найдут это на витрине магазина.
 *
 * Отдельная ловушка: «Мафия» — ещё и название фракции (`FactionText`). Замена по всем
 * файлам сломала бы речь ночи, поэтому здесь стоит проверка, что фракция цела.
 */
class AppIdentityTest {

    @Test
    fun `имя и подпись не пусты`() {
        assertTrue(AppIdentity.NAME.isNotBlank(), "у приложения нет имени")
        assertTrue(AppIdentity.TAGLINE.isNotBlank(), "у приложения нет подписи")
    }

    @Test
    fun `манифест называет приложение тем же именем`() {
        val manifest = AppSourceTree.file("app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            manifest.contains("android:label=\"${AppIdentity.NAME}\""),
            "манифест и AppIdentity называют приложение по-разному",
        )
    }

    /**
     * Имя приложения встречается в исходниках ровно один раз — в самом [AppIdentity].
     * Всё остальное обязано читать его оттуда.
     */
    @Test
    fun `имя не рассыпано литералами`() {
        val offenders = AppSourceTree.files()
            .filter { it.name != "AppIdentity.kt" }
            .filter { it.readText().contains("\"${AppIdentity.NAME}\"") }
            .map { it.name }
        assertEquals(emptyList(), offenders, "имя приложения записано литералом мимо AppIdentity")
    }

    /**
     * «Мафия» осталась названием фракции. Проверка стоит затем, что переименование
     * приложения — самый частый способ случайно переименовать фракцию.
     */
    @Test
    fun `фракция по-прежнему называется Мафией`() {
        val faction = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/common/FactionText.kt")
            .readText()
        assertTrue(faction.contains("\"Мафия\""), "фракция потеряла имя вместе с приложением")
    }
}
