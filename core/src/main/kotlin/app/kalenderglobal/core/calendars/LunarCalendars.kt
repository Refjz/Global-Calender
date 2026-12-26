package app.kalenderglobal.core.calendars

import java.time.LocalDate

/** Chinese zodiac (shio) and heavenly-stem element of a lunar year. */
object Zodiac {
    private val ANIMALS_ZH = listOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")
    private val ANIMALS_ID = listOf("Tikus", "Kerbau", "Macan", "Kelinci", "Naga", "Ular", "Kuda", "Kambing", "Monyet", "Ayam", "Anjing", "Babi")
    private val ANIMALS_EN = listOf("Rat", "Ox", "Tiger", "Rabbit", "Dragon", "Snake", "Horse", "Goat", "Monkey", "Rooster", "Dog", "Pig")
    /** Vietnam has the Cat instead of the Rabbit and the Buffalo for the Ox. */
    private val ANIMALS_VI = listOf("Tý", "Sửu", "Dần", "Mão", "Thìn", "Tỵ", "Ngọ", "Mùi", "Thân", "Dậu", "Tuất", "Hợi")
    private val ANIMALS_VI_EN = listOf("Rat", "Buffalo", "Tiger", "Cat", "Dragon", "Snake", "Horse", "Goat", "Monkey", "Rooster", "Dog", "Pig")
    private val STEMS = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val ELEMENTS_ID = listOf("Kayu", "Api", "Tanah", "Logam", "Air")
    private val ELEMENTS_EN = listOf("Wood", "Fire", "Earth", "Metal", "Water")
    private val STEMS_VI = listOf("Giáp", "Ất", "Bính", "Đinh", "Mậu", "Kỷ", "Canh", "Tân", "Nhâm", "Quý")

    fun animalIndex(lunarYear: Int) = Math.floorMod(lunarYear - 4, 12)
    fun stemIndex(lunarYear: Int) = Math.floorMod(lunarYear - 4, 10)

    fun animal(lunarYear: Int, lang: String): String = when (lang) {
        "id" -> ANIMALS_ID; "zh" -> ANIMALS_ZH; "vi" -> ANIMALS_VI; else -> ANIMALS_EN
    }[animalIndex(lunarYear)]

    /** "Kambing Api" / "Fire Goat" / "丁未羊". */
    fun describe(lunarYear: Int, lang: String): String {
        val e = stemIndex(lunarYear) / 2
        return when (lang) {
            "id" -> "${ANIMALS_ID[animalIndex(lunarYear)]} ${ELEMENTS_ID[e]}"
            "zh" -> STEMS[stemIndex(lunarYear)] + ANIMALS_ZH[animalIndex(lunarYear)]
            else -> "${ELEMENTS_EN[e]} ${ANIMALS_EN[animalIndex(lunarYear)]}"
        }
    }

    fun vietnamese(lunarYear: Int, lang: String): String =
        if (lang == "vi") "${STEMS_VI[stemIndex(lunarYear)]} ${ANIMALS_VI[animalIndex(lunarYear)]}"
        else ANIMALS_VI_EN[animalIndex(lunarYear)]
}

/** 农历 shown next to the Gregorian date, with the year's shio. */
object ChineseLunarCalendar : AltCalendar {
    override val id = "chinese_lunar"
    private val table = LunisolarTable.CHINA
    private val MONTHS = listOf("正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
    private val TENS = listOf("初", "十", "廿", "三")
    private val DIGITS = listOf("十", "一", "二", "三", "四", "五", "六", "七", "八", "九")

    fun convert(date: LocalDate) = table.convert(date)

    fun dayName(day: Int): String = when (day) {
        10 -> "初十"; 20 -> "二十"; 30 -> "三十"
        else -> TENS[day / 10] + DIGITS[day % 10]
    }

    fun monthName(month: Int, leap: Boolean) = (if (leap) "闰" else "") + MONTHS[month - 1] + "月"

    override fun label(date: LocalDate, lang: String): AltDateLabel? {
        val d = table.convert(date) ?: return null
        val short = if (d.day == 1) monthName(d.month, d.leap) else dayName(d.day)
        val zh = "农历" + monthName(d.month, d.leap) + dayName(d.day)
        val long = when (lang) {
            "id" -> "Imlek ${d.day}/${d.month}${if (d.leap) " (kabisat)" else ""} · Shio ${Zodiac.describe(d.year, "id")} · $zh"
            "zh" -> "$zh · ${Zodiac.describe(d.year, "zh")}年"
            else -> "Lunar ${d.month}${if (d.leap) " (leap)" else ""}/${d.day} · Year of the ${Zodiac.describe(d.year, "en")} · $zh"
        }
        return AltDateLabel(id, short, long)
    }
}

/** Âm lịch (Vietnamese lunar calendar, computed for UTC+7). */
object VietnameseLunarCalendar : AltCalendar {
    override val id = "vietnamese_lunar"
    private val table = LunisolarTable.VIETNAM

    fun convert(date: LocalDate) = table.convert(date)

    override fun label(date: LocalDate, lang: String): AltDateLabel? {
        val d = table.convert(date) ?: return null
        val short = if (d.day == 1) "${d.day}/${d.month}" else "${d.day}"
        val long = when (lang) {
            "vi" -> "Âm lịch ${d.day}/${d.month}${if (d.leap) " (nhuận)" else ""} · năm ${Zodiac.vietnamese(d.year, "vi")}"
            "id" -> "Âm lịch ${d.day}/${d.month}${if (d.leap) " (kabisat)" else ""} · ${Zodiac.vietnamese(d.year, "vi")}"
            else -> "Lunar ${d.month}${if (d.leap) " (leap)" else ""}/${d.day} · Year of the ${Zodiac.vietnamese(d.year, "en")}"
        }
        return AltDateLabel(id, short, long)
    }
}

/**
 * Rokuyō (六曜), the six-day cycle of lucky and unlucky days printed on Japanese
 * calendars, from the old lunar calendar (旧暦, UTC+9): (month + day) mod 6.
 */
object RokuyoCalendar : AltCalendar {
    override val id = "rokuyo"
    private val table = LunisolarTable.JAPAN
    val NAMES = listOf("大安", "赤口", "先勝", "友引", "先負", "仏滅")
    private val ROMAJI = listOf("Taian", "Shakkō", "Senshō", "Tomobiki", "Senbu", "Butsumetsu")
    private val MEANING_EN = listOf(
        "lucky all day", "unlucky except around noon", "good in the morning",
        "avoid funerals", "good in the afternoon", "unlucky all day",
    )

    fun rokuyo(date: LocalDate): Int? = table.convert(date)?.let { (it.month + it.day) % 6 }

    override fun label(date: LocalDate, lang: String): AltDateLabel? {
        val i = rokuyo(date) ?: return null
        val long = if (lang == "ja") NAMES[i] else "${NAMES[i]} ${ROMAJI[i]} (${MEANING_EN[i]})"
        return AltDateLabel(id, NAMES[i], long)
    }
}
