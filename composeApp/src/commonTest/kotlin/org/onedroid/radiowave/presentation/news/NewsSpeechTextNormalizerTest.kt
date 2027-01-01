package org.onedroid.radiowave.presentation.news

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewsSpeechTextNormalizerTest {

    private fun prepare(text: String) = NewsSpeechTextNormalizer.prepare(text)

    // --- مسيرة: drone contexts vs march contexts ---

    @Test
    fun `drone phrases are vocalized as musayyara`() {
        assertTrue(prepare("أسقطت الطائرات المسيرة").contains("الطَّائِرَات الْمُسَيَّرَة"))
        assertTrue(prepare("طائرات مسيرة فوق المدينة").contains("مُسَيَّرَة"))
        assertTrue(prepare("طائرة مسيرة").contains("مُسَيَّرَة"))
        assertTrue(prepare("الطائرة المسيرة").contains("الْمُسَيَّرَة"))
        assertTrue(prepare("مسيرة بدون طيار").contains("مُسَيَّرَة بِدُون طَيَّار"))
        assertTrue(prepare("مسيرات بدون طيار").contains("مُسَيَّرَات بِدُون طَيَّار"))
        assertTrue(prepare("اعتراض المسيرات").contains("الْمُسَيَّرَات"))
    }

    @Test
    fun `march phrases keep the masira reading`() {
        assertTrue(prepare("مسيرة احتجاجية في العاصمة").contains("مَسِيرَة احْتِجَاجِيَّة"))
        assertTrue(prepare("المسيرات الاحتجاجية").contains("الْمَسِيرَات"))
        assertTrue(prepare("مسيرة شعبية حاشدة").contains("مَسِيرَة شَعْبِيَّة"))
    }

    @Test
    fun `standalone masira is left untouched`() {
        assertEquals("انطلقت مسيرة اليوم", prepare("انطلقت مسيرة اليوم"))
    }

    // --- Integers ---

    @Test
    fun `integers become Arabic words`() {
        assertEquals("صفر", prepare("0"))
        assertEquals("واحد", prepare("1"))
        assertEquals("اثنان", prepare("2"))
        assertEquals("عشرة", prepare("10"))
        assertEquals("أحد عشر", prepare("11"))
        assertEquals("واحد وعشرون", prepare("21"))
        assertEquals("مئة", prepare("100"))
        assertEquals("مئة وخمسة عشر", prepare("115"))
        assertEquals("ألف", prepare("1000"))
        assertEquals("ألفان", prepare("2000"))
        assertEquals("ثلاثة آلاف", prepare("3000"))
        assertEquals("مليون", prepare("1000000"))
        assertEquals("مليون", prepare("1,000,000"))
        assertEquals("ملياران", prepare("2000000000"))
        assertEquals("خمسة ملايين", prepare("5000000"))
    }

    @Test
    fun `arabic-indic digits are verbalized`() {
        assertEquals("خمسة وعشرون", prepare("٢٥"))
        assertEquals("مئة", prepare("۱۰۰"))
    }

    @Test
    fun `phone-like and huge numbers are read digit by digit`() {
        assertEquals(
            "صفر واحد صفر واحد اثنان ثلاثة أربعة خمسة ستة سبعة ثمانية",
            prepare("01012345678")
        )
    }

    @Test
    fun `negative numbers`() {
        assertEquals("سالب خمسة", prepare("-5"))
    }

    // --- Years, dates, times ---

    @Test
    fun `year context uses the oblique year reading`() {
        assertEquals("عام ألفين وسبعة وعشرين", prepare("عام 2027"))
        assertEquals("في عام ألفين وثلاثين", prepare("في عام 2030"))
        assertEquals("سنة ألف وتسعمئة وتسعة وتسعين", prepare("سنة 1999"))
    }

    @Test
    fun `dates are read with month names`() {
        assertEquals(
            "الأول من يناير عام ألفين وسبعة وعشرين",
            prepare("1/1/2027")
        )
        assertEquals(
            "الخامس والعشرون من ديسمبر عام ألفين وستة وعشرين",
            prepare("2026-12-25")
        )
    }

    @Test
    fun `times use ordinal hours`() {
        assertEquals("الساعة العاشرة والنصف", prepare("الساعة 10:30"))
        assertEquals("الساعة التاسعة والربع", prepare("الساعة 9:15"))
        assertEquals("الساعة الثامنة تمامًا", prepare("الساعة 8:00"))
        assertEquals("الساعة العاشرة وخمس دقائق", prepare("الساعة 10:05"))
    }

    // --- Percentages, decimals, scores, currency ---

    @Test
    fun `percentages both sign positions`() {
        assertEquals("خمسة عشر بالمئة", prepare("15%"))
        assertEquals("خمسة عشر بالمئة", prepare("٪15"))
        assertEquals("خمسة عشر بالمئة", prepare("15٪"))
        assertEquals("ثلاثة فاصلة خمسة بالمئة", prepare("3.5%"))
        assertEquals("خمسة عشر بالمئة", prepare("15 بالمئة"))
    }

    @Test
    fun `decimals and thousands separators`() {
        assertEquals("ثلاثة فاصلة خمسة", prepare("3.5"))
        assertEquals("ثلاثة فاصلة خمسة", prepare("٣٫٥"))
        assertEquals("ألف ومئتان وأربعة وثلاثون", prepare("1,234"))
        assertEquals("ألف", prepare("١٬٠٠٠"))
    }

    @Test
    fun `scores in match context`() {
        assertEquals(
            "فاز الْأَهْلِي ثلاثة مقابل واحد",
            prepare("فاز الأهلي 3-1")
        )
        assertEquals(
            "انتهت المباراة اثنان مقابل اثنان",
            prepare("انتهت المباراة 2/2")
        )
    }

    @Test
    fun `fractions outside match context`() {
        assertEquals("نصف", prepare("1/2"))
        assertEquals("ثلاثة أرباع", prepare("3/4"))
    }

    @Test
    fun `currency agreement`() {
        assertEquals("جنيه واحد", prepare("1 جنيه"))
        assertEquals("جنيهان", prepare("2 جنيه"))
        assertEquals("خمسة جنيهات", prepare("5 جنيه"))
        assertEquals("خمسون جنيهًا", prepare("50 جنيهًا"))
        assertEquals("مئة جنيه", prepare("100 جنيه"))
        assertEquals("خمسون دولارًا", prepare("$50"))
        assertEquals("عشرون يورو", prepare("20 يورو"))
    }

    // --- End to end ---

    @Test
    fun `mixed headline end to end`() {
        val result = prepare(
            "ارتفع التضخم إلى 15% في عام 2027 وبلغ سعر الدولار 50 جنيهًا"
        )
        assertTrue(result.contains("خمسة عشر بالمئة"))
        assertTrue(result.contains("عام ألفين وسبعة وعشرين"))
        assertTrue(result.contains("خمسون جنيهًا"))
    }

    @Test
    fun `hijri year context`() {
        assertEquals("لعام ألف وأربعمئة وثمانية وأربعين", prepare("لعام 1448"))
    }

    @Test
    fun `seoul versus floods context`() {
        assertEquals("سِيُول", prepare("سيول"))
        assertTrue(prepare("سيول جارفة").contains("سُيُول"))
    }

    @Test
    fun `dictionary phrases still replace inside headlines`() {
        val result = prepare("قال البيت الأبيض إن حلف شمال الأطلسي اجتمع في بروكسل")
        assertTrue(result.contains("الْبَيْت الْأَبْيَض"))
        assertTrue(result.contains("حِلْف شَمَال الْأَطْلَسِي"))
        assertTrue(result.contains("بْرُوكْسِل"))
    }

    @Test
    fun `dictionary digit phrases still win over number stage`() {
        assertTrue(prepare("كوفيد-19").contains("كُوفِيد"))
        assertTrue(prepare("رؤية مصر 2030").contains("أَلْفَيْن وَثَلَاثِينَ"))
    }
}
