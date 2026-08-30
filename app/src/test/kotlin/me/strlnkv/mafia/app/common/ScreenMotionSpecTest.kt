package me.strlnkv.mafia.app.common

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.theme.MafiaSpring

/**
 * §9б названа в коде, а не пересказана: пружины и расстояния переходов читаются **из самой
 * спеки** и сверяются с тем, что стоит в `ScreenTransitions`.
 *
 * Написано это потому, что расхождение спеки с кодом за проект случалось два десятка раз, и
 * почти всегда молча: документ и код правят разные руки, а число совпадает ровно до первой
 * правки. Движение к этому особенно уязвимо — его не видно ни в диффе, ни в стоп-кадре, и
 * приёмка требует записи 60 fps, то есть человека с телефоном.
 *
 * Проверка не решает, кто прав. Она только не даёт им разойтись **незаметно**.
 */
class ScreenMotionSpecTest {

    private val spec: String by lazy {
        var dir: File? = File(".").absoluteFile
        while (dir != null && !File(dir, SPEC).isFile) dir = dir.parentFile
        val file = File(dir ?: File("."), SPEC)
        assertTrue(file.isFile, "не найдена спека $SPEC — тест смотрит в пустоту")
        file.readText()
    }

    /** Раздел 9б целиком: от заголовка до следующего. */
    private val section: String by lazy {
        val from = spec.indexOf("## 9б.")
        val to = spec.indexOf("## 9в.", from + 1)
        assertTrue(from >= 0 && to > from, "раздела 9б в спеке больше нет — переходы описаны где-то ещё")
        spec.substring(from, to)
    }

    @Test
    fun `переходы вне партии идут пружиной, которую называет спека`() {
        assertTrue(
            "Shared axis X, `defaultSpatial`" in section,
            "§9б перестала называть общую ось X для экранов при свете",
        )
        assertEquals(MafiaSpring.DEFAULT_SPATIAL, ScreenMotion.FORWARD.spring)
        assertEquals(MafiaSpring.DEFAULT_SPATIAL, ScreenMotion.BACKWARD.spring)
    }

    @Test
    fun `вход в темноту и смена фазы идут пружиной, которую называет спека`() {
        assertTrue(
            "Кроссфейд через фон, `defaultEffects`" in section,
            "§9б перестала называть кроссфейд на входе в партию",
        )
        assertTrue(
            "плюс кроссфейд, `defaultEffects`" in section,
            "§9б перестала называть пружину смены фазы",
        )
        assertEquals(MafiaSpring.DEFAULT_EFFECTS, ScreenMotion.INTO_DARK.spring)
        assertEquals(MafiaSpring.DEFAULT_EFFECTS, ScreenMotion.PHASE.spring)
    }

    /**
     * Восемь dp — **число спеки**, а не подобранное на глаз, и держится оно тем, что читается
     * из неё же. Подберут другое — разойдутся текст и экран, и заметить это можно будет только
     * записью.
     */
    @Test
    fun `подъём между фазами равен тому, что написано в спеке`() {
        val written = Regex("""Сдвиг вверх на (\d+) dp""").find(section)
        assertTrue(written != null, "§9б больше не называет расстояние подъёма числом")
        assertEquals(
            written!!.groupValues[1].toInt(),
            PHASE_LIFT.value.toInt(),
            "спека обещает подъём ${written.groupValues[1]} dp, код двигает на ${PHASE_LIFT.value.toInt()}",
        )
    }

    /**
     * У общей оси X расстояния в спеке нет — оно взято у Material. Проверка держит **факт
     * отсутствия**: появится число в §9б, и молчаливое расхождение начнётся ровно тогда.
     */
    @Test
    fun `у общей оси расстояние приходит от Material, пока спека своего не назвала`() {
        assertTrue(
            Regex("""Shared axis X[^|]*\d+ dp""").find(section) == null,
            "§9б назвала своё расстояние для общей оси — сверьте с AXIS_SHIFT = ${AXIS_SHIFT.value.toInt()} dp",
        )
        assertEquals(30, AXIS_SHIFT.value.toInt(), "тридцать dp — число Material, менять его нужно с доводом")
    }

    /**
     * Обещание §9 про тёмную половину: **разрешено ровно то, что не умеет промахиваться мимо
     * цели.** Здесь оно проверяется не на списке пружин, а на самих переходах — так новый
     * переход, добавленный тёмной стороне с пространственной пружиной, упадёт сам.
     */
    @Test
    fun `ни один переход тёмной половины не перелетает цель`() {
        val dark = listOf(ScreenMotion.INTO_DARK, ScreenMotion.PHASE)
        for (motion in dark) {
            assertTrue(
                motion.allowedInTheDark,
                "$motion идёт пружиной ${motion.spring}, а она перелетает цель",
            )
        }
        assertEquals(
            dark.toSet(),
            ScreenMotion.entries.filter { it.allowedInTheDark }.toSet(),
            "список переходов, разрешённых в темноте, разошёлся с тем, что выводится из физики",
        )
    }

    private companion object {
        const val SPEC = "docs/superpowers/specs/2026-08-30-visual-system.md"
    }
}
