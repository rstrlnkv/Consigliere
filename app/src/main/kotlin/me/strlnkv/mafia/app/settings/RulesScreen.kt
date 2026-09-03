package me.strlnkv.mafia.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.BackArrow
import me.strlnkv.mafia.app.common.bottomInsets
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Правила игры — **внутри приложения и без сети**.
 *
 * Играют в мафию там, где интернета может не быть вовсе, а вопрос «сколько минут даётся
 * на речь» возникает ровно за столом и требует ответа за десять секунд. Ссылка наружу
 * этот вопрос не закрывает — она его откладывает.
 *
 * **Свод, а не учебник.** Здесь то, что ведущий сверяет, а не то, чему учат новичка:
 * порядок фаз, что делает каждая роль ночью, чем кончается день и как считаются фолы.
 * Правила клуба поверх этого свои, и приложение на них не покушается — оно называет
 * ту классику, от которой клубы отступают.
 *
 * **Ролей здесь ровно столько, сколько знает движок.** Своя роль ведущего в свод
 * не попадает и попасть не может: её правила знает он сам, а приложение — только
 * способность, которую он ей задал. За этим стоит карточка роли в библиотеке,
 * где та же тройка написана словами игрока.
 */
@Composable
fun RulesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current

    val bottom = bottomInsets()

    Column(
        modifier = modifier
            .fillMaxSize()
            // Снаружи прокрутки: полоса кнопок. Внутри — поле экрана и жестовый индикатор,
            // под который содержимому ходить можно (§7б, `bottomInsets`).
            .padding(bottom = bottom.outer)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp)
            .padding(bottom = 24.dp + bottom.underBar),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BackArrow(onClick = onBack, modifier = Modifier.padding(end = 8.dp))
            Text(text = "Правила игры", style = MafiaType.cue, color = colors.text)
        }

        RULES.forEach { (title, body) ->
            Text(
                text = title.uppercase(),
                style = MafiaType.micro,
                color = colors.textDim,
                modifier = Modifier.padding(top = 24.dp),
            )
            body.forEach { line ->
                Text(
                    text = line,
                    style = MafiaType.body,
                    color = colors.text,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        Text(
            text = "Клубы отступают от этой классики по-разному. Приложение спорить не будет: " +
                "стол собирается переключателями, а роли правятся в библиотеке.",
            style = MafiaType.micro,
            color = colors.textDim,
            modifier = Modifier.padding(top = 32.dp, bottom = 24.dp),
        )
    }
}

/**
 * Свод правил. Списком, а не вёрсткой: разделов немного, все одного устройства, и
 * разводить их по функциям значило бы завести шесть мест, где сегодня одно.
 */
private val RULES: List<Pair<String, List<String>>> = listOf(
    "Кто за столом" to listOf(
        "Десять мест. Семеро мирных, они же красные, и среди них шериф. Трое чёрных: двое " +
            "мафии и дон. Кто есть кто, знают только чёрные: их будят первыми и показывают " +
            "друг другу.",
        "Красные не знают ничего и добывают всё разговором. В этом и игра: чёрные знают " +
            "и молчат, красные не знают и говорят.",
    ),
    "Ночь" to listOf(
        "Город спит. Ведущий будит по очереди тех, у кого есть ход.",
        "Мафия стреляет: все чёрные вместе, в одного. Дон отдельно ищет шерифа. " +
            "Шериф проверяет одного игрока и узнаёт, мафия он или нет.",
        "Все ходы одной ночи считаются разом, а не по очереди: доктор, успевший на того же " +
            "игрока, поглощает выстрел, а блокировка снимает ход того, на кого наложена.",
    ),
    "День" to listOf(
        "Ведущий объявляет, кто погиб ночью. Погибший говорит последнее слово и уходит.",
        "Дальше круг речей: каждый живой говорит свою минуту и выставляет на голосование " +
            "не больше одного игрока.",
    ),
    "Голосование" to listOf(
        "Голосуют поднятием руки, по одному голосу на живого. Голос отдаётся один раз " +
            "и за одного.",
        "Кто набрал больше всех голосов, тот уходит. Поровну — перестрелка: выставленные " +
            "говорят ещё по полминуты, и город голосует заново. Поровну снова, и город решает, " +
            "поднимать ли всех сразу; не набралось большинства, значит день кончается без ухода.",
    ),
    "Фолы" to listOf(
        "Фол даётся за разговор не в свою очередь, за жест, за подсказку, за всё, что " +
            "передаёт стороне сведения мимо речи.",
        "Четвёртый фол значит удаление. Удалённый уходит молча, без последнего слова.",
    ),
    "Чем кончается" to listOf(
        "Чёрные побеждают, когда их становится столько же, сколько красных: голосование " +
            "с этого момента они решают сами.",
        "Красные побеждают, когда чёрных не остаётся ни одного.",
    ),
)
