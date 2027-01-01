package org.onedroid.radiowave.presentation.news

/**
 * Verbalizes numbers in Arabic news copy so the speech model reads them as
 * words instead of guessing digit by digit.
 *
 * Runs after the pronunciation dictionary in [NewsSpeechTextNormalizer]:
 * dictionary phrases that contain digits (for example "كوفيد-19" or
 * "رؤية مصر 2030") are consumed first, and dictionary output contains no
 * digits, so this stage only sees numbers the dictionary did not claim.
 *
 * Number words are emitted without diacritics; they are unambiguous standard
 * forms that Arabic speech models read reliably, unlike the proper names in
 * the dictionary that need full vocalization.
 */
internal object NewsSpeechNumberNormalizer {

    private val units = listOf(
        "صفر", "واحد", "اثنان", "ثلاثة", "أربعة",
        "خمسة", "ستة", "سبعة", "ثمانية", "تسعة"
    )
    private val teens = listOf(
        "عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر",
        "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر"
    )
    private val tens = listOf(
        "", "", "عشرون", "ثلاثون", "أربعون",
        "خمسون", "ستون", "سبعون", "ثمانون", "تسعون"
    )
    private val hundreds = listOf(
        "", "مئة", "مئتان", "ثلاثمئة", "أربعمئة",
        "خمسمئة", "ستمئة", "سبعمئة", "ثمانمئة", "تسعمئة"
    )

    // Oblique (genitive/accusative) forms used after عام/سنة and in years.
    private val unitsOblique = listOf(
        "صفر", "واحد", "اثنين", "ثلاثة", "أربعة",
        "خمسة", "ستة", "سبعة", "ثمانية", "تسعة"
    )
    private val tensOblique = listOf(
        "", "", "عشرين", "ثلاثين", "أربعين",
        "خمسين", "ستين", "سبعين", "ثمانين", "تسعين"
    )

    private val dayOrdinals = listOf(
        "", "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس",
        "السابع", "الثامن", "التاسع", "العاشر", "الحادي عشر", "الثاني عشر",
        "الثالث عشر", "الرابع عشر", "الخامس عشر", "السادس عشر",
        "السابع عشر", "الثامن عشر", "التاسع عشر", "العشرون",
        "الحادي والعشرون", "الثاني والعشرون", "الثالث والعشرون",
        "الرابع والعشرون", "الخامس والعشرون", "السادس والعشرون",
        "السابع والعشرون", "الثامن والعشرون", "التاسع والعشرون",
        "الثلاثون", "الحادي والثلاثون"
    )
    private val monthNames = listOf(
        "", "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    // Feminine forms for 3..10 minutes (خمس دقائق).
    private val minuteWords = listOf(
        "", "", "", "ثلاث", "أربع", "خمس", "ست", "سبع", "ثماني", "تسع", "عشر"
    )
    private val hourOrdinals = listOf(
        "الثانية عشرة", "الواحدة", "الثانية", "الثالثة", "الرابعة",
        "الخامسة", "السادسة", "السابعة", "الثامنة", "التاسعة",
        "العاشرة", "الحادية عشرة", "الثانية عشرة"
    )

    private data class Scale(val singular: String, val dual: String, val plural: String, val accusative: String)

    private val scales = listOf(
        Scale("ألف", "ألفان", "آلاف", "ألفًا"),
        Scale("مليون", "مليونان", "ملايين", "مليونًا"),
        Scale("مليار", "ملياران", "مليارات", "مليارًا")
    )

    /** Cardinal words for 0..999,999,999,999 (masculine, nominative). */
    fun cardinal(value: Long): String {
        if (value == 0L) return units[0]
        val parts = mutableListOf<String>()
        var remaining = value
        var scaleIndex = -1
        while (remaining > 0) {
            val group = (remaining % 1000).toInt()
            if (group != 0) {
                parts.add(0, groupWords(group, scaleIndex))
            }
            remaining /= 1000
            scaleIndex++
        }
        return parts.joinToString(" و")
    }

    private fun groupWords(group: Int, scaleIndex: Int): String {
        if (scaleIndex < 0) return belowThousand(group)
        val scale = scales[scaleIndex]
        return when {
            group == 1 -> scale.singular
            group == 2 -> scale.dual
            group in 3..10 -> "${belowThousand(group)} ${scale.plural}"
            group % 100 == 0 -> "${belowThousand(group)} ${scale.singular}"
            else -> "${belowThousand(group)} ${scale.accusative}"
        }
    }

    private fun belowThousand(value: Int): String {
        val parts = mutableListOf<String>()
        val hundred = value / 100
        val rest = value % 100
        if (hundred > 0) parts.add(hundreds[hundred])
        if (rest > 0) parts.add(belowHundred(rest))
        return parts.joinToString(" و")
    }

    private fun belowHundred(value: Int): String = when {
        value < 10 -> units[value]
        value < 20 -> teens[value - 10]
        value % 10 == 0 -> tens[value / 10]
        else -> "${units[value % 10]} و${tens[value / 10]}"
    }

    private fun belowHundredOblique(value: Int): String = when {
        value < 10 -> unitsOblique[value]
        value < 20 -> teens[value - 10]
        value % 10 == 0 -> tensOblique[value / 10]
        else -> "${unitsOblique[value % 10]} و${tensOblique[value / 10]}"
    }

    /** Year reading after عام/سنة: 2027 -> ألفين وسبعة وعشرين. */
    private fun yearWords(year: Int): String = when {
        // Hijri years, e.g. 1448 -> ألف وأربعمئة وثمانية وأربعين
        year in 1000..1899 -> {
            val parts = mutableListOf("ألف")
            val hundred = (year - 1000) / 100
            val rest = year % 100
            if (hundred > 0) parts.add(hundreds[hundred])
            if (rest > 0) parts.add(belowHundredOblique(rest))
            parts.joinToString(" و")
        }
        year == 1900 -> "ألف وتسعمئة"
        year in 1901..1999 -> "ألف وتسعمئة و${belowHundredOblique(year - 1900)}"
        year == 2000 -> "ألفين"
        year in 2001..2099 -> "ألفين و${belowHundredOblique(year - 2000)}"
        else -> cardinal(year.toLong())
    }

    private fun digitByDigit(digits: String): String =
        digits.map { units[it - '0'] }.joinToString(" ")

    /** Words for a plain integer token, with safe fallbacks for IDs/phones. */
    private fun integerToken(digits: String): String {
        val trimmed = digits.trimStart('0')
        return when {
            digits.length > 1 && digits.startsWith("0") -> digitByDigit(digits)
            trimmed.length > 12 -> digitByDigit(digits)
            else -> cardinal(digits.toLong())
        }
    }

    /** Words for "123", "1,234", "3.5" or "3,5" style tokens. */
    private fun numericToken(token: String): String {
        val normalized = token.replace("٬", ",").replace("٫", ".")
        val thousands = Regex("""\d{1,3}(,\d{3})+""")
        val cleaned = if (thousands.matches(normalized)) normalized.replace(",", "") else normalized
        val decimalParts = when {
            '.' in cleaned -> cleaned.split(".", limit = 2)
            Regex("""\d+,\d{1,2}""").matches(cleaned) -> cleaned.split(",", limit = 2)
            else -> null
        }
        if (decimalParts == null) return integerToken(cleaned)
        val (whole, fraction) = decimalParts
        val fractionWords = when {
            fraction.length > 2 || (fraction.length > 1 && fraction.startsWith("0")) ->
                digitByDigit(fraction)
            else -> cardinal(fraction.toLong())
        }
        return "${integerToken(whole)} فاصلة $fractionWords"
    }

    private fun normalizeDigits(text: String): String {
        val builder = StringBuilder(text.length)
        for (character in text) {
            builder.append(
                when (character) {
                    in '٠'..'٩' -> '0' + (character - '٠')
                    in '۰'..'۹' -> '0' + (character - '۰')
                    else -> character
                }
            )
        }
        return builder.toString()
    }

    private val isoDateRegex = Regex("""(?<!\d)(\d{4})-(\d{1,2})-(\d{1,2})(?!\d)""")
    private val dateRegex = Regex("""(?<!\d)(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})(?!\d)""")
    private val timeRegex = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?::\d{2})?(?!\d)""")
    private val percentAfterRegex = Regex("""(\d+(?:[.,٫]\d+)?)\s*[%٪]""")
    private val percentBeforeRegex = Regex("""[%٪]\s*(\d+(?:[.,٫]\d+)?)""")
    private val scoreRegex = Regex("""(?<!\d)(\d{1,2})\s*[-–—/]\s*(\d{1,2})(?!\d)""")
    private val yearRegex = Regex("""(عام|سنة|لعام|بعام|في|منذ|حتى)\s+(\d{4})(?!\d)""")
    private val currencySymbolRegex = Regex("""([$€£])\s*(\d{1,3}(?:[,٬]\d{3})+(?:[.,٫]\d+)?|\d+(?:[.,٫]\d+)?)|(\d{1,3}(?:[,٬]\d{3})+(?:[.,٫]\d+)?|\d+(?:[.,٫]\d+)?)\s*([$€£])""")
    private val currencyWordRegex = Regex(
        """(\d{1,3}(?:[,٬]\d{3})+(?:[.,٫]\d+)?|\d+(?:[.,٫]\d+)?)\s+(جنيهًا|جنيها|جنيهات|جنيه|دولارًا|دولارا|دولارات|دولار|يورو|ريالًا|ريالا|ريالات|ريال|درهمًا|درهما|دراهم|درهم)(?![\p{L}\p{M}])"""
    )
    private val negativeRegex = Regex("""(?<![\d\p{L}])-\s*(\d{1,3}(?:[,٬]\d{3})+(?:[.,٫]\d+)?|\d+(?:[.,٫]\d+)?)""")
    private val numberRegex = Regex("""\d{1,3}(?:[,٬]\d{3})+(?:[.,٫]\d+)?|\d+(?:[.,٫]\d+)?""")

    private val matchKeywords = listOf(
        "فاز", "فوز", "تعادل", "هدف", "أهداف", "مباراة", "نتيجة", "تغلب",
        "خسر", "هزم", "الدوري", "كأس", "منتخب", "فريق", "النادي",
        "الأهلي", "الزمالك", "انتهت", "حقق"
    )

    fun normalize(text: String): String {
        var result = normalizeDigits(text)

        // Dates first, so 1/1/2027 is never read as a score or fraction.
        result = isoDateRegex.replace(result) { match ->
            val year = match.groupValues[1].toInt()
            val month = match.groupValues[2].toInt()
            val day = match.groupValues[3].toInt()
            if (day in 1..31 && month in 1..12) {
                "${dayOrdinals[day]} من ${monthNames[month]} عام ${yearWords(year)}"
            } else {
                match.value
            }
        }
        result = dateRegex.replace(result) { match ->
            val day = match.groupValues[1].toInt()
            val month = match.groupValues[2].toInt()
            val year = match.groupValues[3].toInt()
            if (day in 1..31 && month in 1..12) {
                "${dayOrdinals[day]} من ${monthNames[month]} عام ${yearWords(year)}"
            } else {
                match.value
            }
        }

        // Times: 10:30 -> العاشرة والنصف (fits after الساعة in the copy).
        result = timeRegex.replace(result) { match ->
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            if (hour in 0..23 && minute in 0..59) {
                val hourWords = hourOrdinals[hour % 12]
                when (minute) {
                    0 -> "$hourWords تمامًا"
                    15 -> "$hourWords والربع"
                    30 -> "$hourWords والنصف"
                    1 -> "$hourWords ودقيقة واحدة"
                    2 -> "$hourWords ودقيقتان"
                    in 3..10 -> "$hourWords و${minuteWords[minute]} دقائق"
                    else -> "$hourWords و${cardinal(minute.toLong())} دقيقة"
                }
            } else {
                match.value
            }
        }

        result = percentAfterRegex.replace(result) { match ->
            "${numericToken(match.groupValues[1])} بالمئة"
        }
        result = percentBeforeRegex.replace(result) { match ->
            "${numericToken(match.groupValues[1])} بالمئة"
        }

        // Scores only with match context nearby; common fractions otherwise.
        result = scoreRegex.replace(result) { match ->
            val first = match.groupValues[1].toInt()
            val second = match.groupValues[2].toInt()
            val windowStart = maxOf(0, match.range.first - 48)
            val windowEnd = minOf(result.length, match.range.last + 49)
            val window = result.substring(windowStart, windowEnd)
            when {
                matchKeywords.any { it in window } ->
                    "${cardinal(first.toLong())} مقابل ${cardinal(second.toLong())}"
                first == 1 && second == 2 -> "نصف"
                first == 1 && second == 4 -> "ربع"
                first == 3 && second == 4 -> "ثلاثة أرباع"
                first == 1 && second == 3 -> "ثلث"
                first == 2 && second == 3 -> "ثلثان"
                else -> match.value
            }
        }

        // Year context: عام 2027 -> عام ألفين وسبعة وعشرين.
        result = yearRegex.replace(result) { match ->
            val year = match.groupValues[2].toInt()
            val prefix = match.groupValues[1]
            val inRange = if (prefix in listOf("في", "منذ", "حتى")) {
                year in 1900..2099
            } else {
                year in 1000..2099
            }
            if (inRange) {
                "${match.groupValues[1]} ${yearWords(year)}"
            } else {
                match.value
            }
        }

        result = currencySymbolRegex.replace(result) { match ->
            val symbol = match.groupValues[1].ifEmpty { match.groupValues[4] }
            val amount = match.groupValues[2].ifEmpty { match.groupValues[3] }
            val currency = when (symbol) {
                "$" -> "دولارًا"
                "€" -> "يورو"
                else -> "جنيهًا إسترلينيًا"
            }
            "${numericToken(amount)} $currency"
        }

        result = currencyWordRegex.replace(result) { match ->
            val amount = match.groupValues[1]
            val word = match.groupValues[2]
            val base = when {
                word.startsWith("جنيه") -> Triple("جنيه", "جنيهان", "جنيهات")
                word.startsWith("دولار") -> Triple("دولار", "دولاران", "دولارات")
                word.startsWith("يورو") -> Triple("يورو", "يوروان", "يورو")
                word.startsWith("ريال") -> Triple("ريال", "ريالان", "ريالات")
                else -> Triple("درهم", "درهمان", "دراهم")
            }
            val value = amount.replace(",", "").replace("٬", "").toLongOrNull()
            when {
                value == 1L -> "${base.first} واحد"
                value == 2L -> base.second
                value != null && value in 3..10 -> "${cardinal(value)} ${base.third}"
                value != null && value % 100 == 0L && value >= 100 ->
                    "${cardinal(value)} ${base.first}"
                base.first == "يورو" -> "${numericToken(amount)} يورو"
                else -> "${numericToken(amount)} ${base.first}ًا"
            }
        }

        result = negativeRegex.replace(result) { match ->
            "سالب ${numericToken(match.groupValues[1])}"
        }

        result = numberRegex.replace(result) { match ->
            numericToken(match.value)
        }

        return result
    }
}
