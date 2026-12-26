package at.wortgitter

import at.wortgitter.core.ClueLanguage
import at.wortgitter.core.HintKind

class Strings(
    val today: String, val words: String, val settings: String, val across: String, val down: String,
    val hint: String, val reveal: String, val moreHints: String, val streak: (Int) -> String, val solved: (Int, Int) -> String,
    val whichArticle: String, val correct: String, val wrongArticle: (String) -> String, val next: String,
    val listen: String, val synonyms: String, val trending: String, val readMore: String, val done: String,
    val doneText: String, val another: String, val clueLanguage: String, val level: String, val start: String,
    val welcome: String, val intro: String, val noWords: String, val mastered: (Int, Int) -> String,
    val nextReview: (Long) -> String, val levelNote: String, val feed: (String?) -> String, val hints: Map<HintKind, String>,
)

val English = Strings(
    today = "Today", words = "My words", settings = "Settings", across = "across", down = "down",
    hint = "Hint", reveal = "Show answer", moreHints = "No more hints",
    streak = { if (it == 1) "1 day" else "$it days" }, solved = { a, b -> "$a of $b words" },
    whichArticle = "Which article?", correct = "Correct!", wrongArticle = { "It is “$it”. You will see this word again tomorrow." },
    next = "Continue", listen = "Listen", synonyms = "Synonyms", trending = "Trending in Austria", readMore = "Read the news story",
    done = "Grid complete!", doneText = "Words you needed help with come back tomorrow. The others return later.",
    another = "Play another grid", clueLanguage = "Clue language", level = "German level", start = "Start",
    welcome = "Learn German, one crossword a day", intro = "Every grid mixes new words with words you are about to forget.",
    noWords = "Words you solve appear here with the date of their next review.",
    mastered = { m, t -> "$m of $t words mastered" },
    nextReview = { if (it <= 0) "Review due" else if (it == 1L) "Review tomorrow" else "Review in $it days" },
    levelNote = "A change of level starts a new grid.",
    feed = { if (it == null) "No news words loaded" else "News words from $it" },
    hints = mapOf(HintKind.TRANSLATION to "Meaning", HintKind.GAP to "In a sentence", HintKind.DEFINITION to "In German",
        HintKind.SYNONYM to "Similar word", HintKind.FIRST_LETTER to "First letter"),
)

val Arabic = Strings(
    today = "اليوم", words = "كلماتي", settings = "الإعدادات", across = "أفقي", down = "عمودي",
    hint = "تلميح", reveal = "أظهر الحل", moreHints = "لا مزيد من التلميحات",
    streak = { "أيام متتالية: $it" }, solved = { a, b -> "الكلمات: $a من $b" },
    whichArticle = "ما أداة التعريف؟", correct = "صحيح!", wrongArticle = { "الأداة هي «$it». ستعود هذه الكلمة غدًا." },
    next = "متابعة", listen = "استمع", synonyms = "مرادفات", trending = "رائج في النمسا", readMore = "اقرأ الخبر",
    done = "اكتملت الشبكة!", doneText = "الكلمات التي احتجت فيها إلى مساعدة تعود غدًا، والباقي يعود لاحقًا.",
    another = "شبكة أخرى", clueLanguage = "لغة التلميحات", level = "مستوى الألمانية", start = "ابدأ",
    welcome = "تعلّم الألمانية بشبكة كلمات كل يوم", intro = "تجمع كل شبكة بين كلمات جديدة وكلمات أوشكت على نسيانها.",
    noWords = "تظهر هنا الكلمات التي تحلها مع موعد مراجعتها التالية.",
    mastered = { m, t -> "الكلمات المتقنة: $m من $t" },
    nextReview = { if (it <= 0) "حان وقت المراجعة" else if (it == 1L) "المراجعة غدًا" else "المراجعة بعد (بالأيام): $it" },
    levelNote = "تغيير المستوى يبدأ شبكة جديدة.",
    feed = { if (it == null) "لم تُحمّل كلمات من الأخبار" else "كلمات الأخبار بتاريخ $it" },
    hints = mapOf(HintKind.TRANSLATION to "المعنى", HintKind.GAP to "في جملة", HintKind.DEFINITION to "بالألمانية",
        HintKind.SYNONYM to "كلمة مشابهة", HintKind.FIRST_LETTER to "الحرف الأول"),
)

fun strings(l: ClueLanguage) = if (l == ClueLanguage.EN) English else Arabic
