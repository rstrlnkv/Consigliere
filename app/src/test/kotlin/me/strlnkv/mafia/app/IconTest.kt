package me.strlnkv.mafia.app

import java.io.File
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Иконка почти не проверяется автоматически, но два её отказа не видно и на скриншоте:
 * они вылезают на чужом устройстве — грязный монохром на Android 13+ и знак, срезанный
 * маской лаунчера. Ровно их этот тест и держит.
 *
 * Числа взяты из `docs/design/icon.html` §02–03, а не из общих рекомендаций: холст 108 dp,
 * гарантированный круг 66 dp, то есть радиус 33 от центра.
 */
class IconTest {

    private val res = File("src/main/res")

    private fun drawable(name: String) = res.resolve("drawable/$name.xml").readText()

    @Test
    fun `монохромный слой ровно одноцветный`() {
        // В тематическом режиме система берёт силуэт и красит его сама. Второй цвет здесь
        // не станет вторым цветом на экране — он станет грязью в одном.
        val colors = COLOR.findAll(drawable("ic_launcher_monochrome"))
            .map { it.groupValues[1] }
            .toSet()

        assertEquals(setOf("#FF000000"), colors)
    }

    @Test
    fun `монохром повторяет знак переднего плана`() {
        // Тематическая иконка обязана быть тем же знаком, а не похожим: слои правят порознь,
        // и разъехаться они могут молча.
        assertEquals(
            paths(drawable("ic_launcher_foreground")).map { it.data },
            paths(drawable("ic_launcher_monochrome")).map { it.data },
        )
    }

    @Test
    fun `знак умещается в безопасный круг adaptive-иконки`() {
        for (layer in listOf("ic_launcher_foreground", "ic_launcher_monochrome")) {
            val reach = paths(drawable(layer)).maxOf { it.radialReach() }
            assertTrue(reach <= SAFE_RADIUS, "$layer уходит от центра на $reach при пределе $SAFE_RADIUS")
        }
    }

    @Test
    fun `обе adaptive-иконки объявляют все три слоя`() {
        for (icon in listOf("ic_launcher", "ic_launcher_round")) {
            val xml = res.resolve("mipmap-anydpi-v26/$icon.xml").readText()
            for (layer in listOf("background", "foreground", "monochrome")) {
                assertTrue("<$layer " in xml, "$icon не объявляет <$layer>")
            }
        }
    }

    @Test
    fun `манифест ссылается на обе иконки`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue("android:icon=\"@mipmap/ic_launcher\"" in manifest)
        assertTrue("android:roundIcon=\"@mipmap/ic_launcher_round\"" in manifest)
    }

    private class VectorPath(val data: String, private val strokeWidth: Double) {

        /** Насколько далеко путь уходит от центра холста; обводка растёт в обе стороны от линии. */
        fun radialReach(): Double = extents().max() + strokeWidth / 2

        /**
         * Разбор понимает ровно те команды, что в этих файлах есть. Незнакомая — повод упасть,
         * а не молча измерить половину фигуры: тест, не понявший путь, проверяет уже не тот знак,
         * который едет в APK.
         */
        private fun extents(): List<Double> {
            val out = mutableListOf<Double>()
            val scan = Scanner(data)
            var current = 0.0 to 0.0

            while (scan.hasNext()) {
                when (val command = scan.command()) {
                    'M', 'L' -> {
                        val x = scan.number()
                        val y = scan.number()
                        current = x to y
                        out += radius(x, y)
                    }
                    'A' -> {
                        val rx = scan.number()
                        val ry = scan.number()
                        repeat(3) { scan.number() } // поворот и два флага
                        val x = scan.number()
                        val y = scan.number()
                        val (px, py) = current
                        check(rx == ry) { "дуга не круговая: $data" }
                        // Хорда во всю ширину диаметра — дуга ровно полукруглая, её центр лежит
                        // на середине хорды. Другого случая в этом знаке нет.
                        check(hypot(x - px, y - py) == 2 * rx) { "дуга не полукруг: $data" }
                        check(radius((x + px) / 2, (y + py) / 2) == 0.0) {
                            "дуга построена не вокруг центра холста: $data"
                        }
                        current = x to y
                        out += rx
                    }
                    'Z' -> Unit
                    else -> error("незнакомая команда '$command' в pathData: $data")
                }
            }
            return out
        }

        private fun radius(x: Double, y: Double) = hypot(x - CENTER, y - CENTER)
    }

    /** Минимальный лексер pathData: команда — буква, число — всё до следующего разделителя. */
    private class Scanner(private val s: String) {
        private var i = 0

        fun hasNext(): Boolean {
            skipSeparators()
            return i < s.length
        }

        fun command(): Char = s[i++]

        fun number(): Double {
            skipSeparators()
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == '-')) i++
            check(i > start) { "ожидал число в позиции $start: $s" }
            return s.substring(start, i).toDouble()
        }

        private fun skipSeparators() {
            while (i < s.length && (s[i] == ' ' || s[i] == ',')) i++
        }
    }

    private companion object {
        const val CENTER = 54.0
        const val SAFE_RADIUS = 33.0

        val COLOR = Regex("""(?:fill|stroke)Color="([^"]+)"""")
        val PATH = Regex("""<path\b.*?/>""", RegexOption.DOT_MATCHES_ALL)
        val PATH_DATA = Regex("""pathData="([^"]+)"""")
        val STROKE_WIDTH = Regex("""strokeWidth="([^"]+)"""")

        fun paths(xml: String): List<VectorPath> = PATH.findAll(xml).map { match ->
            VectorPath(
                data = PATH_DATA.find(match.value)!!.groupValues[1],
                strokeWidth = STROKE_WIDTH.find(match.value)?.groupValues?.get(1)?.toDouble() ?: 0.0,
            )
        }.toList()
    }
}
