package at.wortgitter

import at.wortgitter.core.ClueLanguage

/** The rule shown after each answer, in the language words are explained in: English, Arabic, Ukrainian, Indonesian. */
object GrammarRules {
    // Arabic rules can begin with a German word; the invisible mark keeps the whole text right to left.
    fun text(rule: String, l: ClueLanguage): String = (if (l == ClueLanguage.AR) "\u200F" else "") + rules.getValue(rule)[l.ordinal]

    internal val rules: Map<String, List<String>> = mapOf(
        "ART" to listOf(
            "There is no sure rule for this noun. Always learn it together with its article.",
            "لا توجد قاعدة مؤكدة لهذا الاسم. تعلّم الاسم دائمًا مع أداة التعريف.",
            "Для цього іменника немає надійного правила. Завжди вчіть його разом з артиклем.",
            "Tidak ada aturan pasti untuk kata benda ini. Selalu hafalkan bersama artikelnya."),
        "ART_END" to listOf(
            "The ending helps: nouns with this ending usually have the same article.",
            "النهاية تساعدك: الأسماء التي لها هذه النهاية تأخذ عادةً الأداة نفسها.",
            "Підказує закінчення: іменники з таким закінченням зазвичай мають той самий артикль.",
            "Akhirannya membantu: kata benda dengan akhiran ini biasanya memakai artikel yang sama."),
        "PL_E" to listOf(
            "Plural with -e. Many der nouns do this, and a, o, u often become ä, ö, ü.",
            "الجمع بإضافة ‎-e‎. هذا شائع مع أسماء der، وكثيرًا ما تتحول a وo وu إلى ä وö وü.",
            "Множина на -e. Так роблять багато іменників з der, і a, o, u часто стають ä, ö, ü.",
            "Jamak dengan -e. Banyak kata benda der seperti ini, dan a, o, u sering menjadi ä, ö, ü."),
        "PL_ER" to listOf(
            "Plural with -er. Many short das nouns do this, and a, o, u become ä, ö, ü.",
            "الجمع بإضافة ‎-er‎. هذا شائع مع أسماء das القصيرة، وتتحول a وo وu إلى ä وö وü.",
            "Множина на -er. Так роблять багато коротких іменників з das, і a, o, u стають ä, ö, ü.",
            "Jamak dengan -er. Banyak kata benda das yang pendek seperti ini, dan a, o, u menjadi ä, ö, ü."),
        "PL_N" to listOf(
            "Plural with -n or -en. Most die nouns do this. Nouns with -in get -innen.",
            "الجمع بإضافة ‎-n‎ أو ‎-en‎. هذا ينطبق على معظم أسماء die. والأسماء المنتهية بـ ‎-in‎ تأخذ ‎-innen‎.",
            "Множина на -n або -en. Так робить більшість іменників з die. Іменники на -in отримують -innen.",
            "Jamak dengan -n atau -en. Kebanyakan kata benda die seperti ini. Kata berakhiran -in menjadi -innen."),
        "PL_S" to listOf(
            "Plural with -s. Many words from other languages and words ending in a, i, o, u, y do this.",
            "الجمع بإضافة ‎-s‎. هذا شائع مع الكلمات الأجنبية والكلمات المنتهية بـ a أو i أو o أو u أو y.",
            "Множина на -s. Так роблять багато запозичених слів і слова на -a, -i, -o, -u, -y.",
            "Jamak dengan -s. Banyak kata serapan dan kata berakhiran a, i, o, u, y seperti ini."),
        "PL_0" to listOf(
            "No new ending. Many nouns with -er, -en, -el do this. Sometimes a, o, u become ä, ö, ü.",
            "بدون نهاية جديدة. هذا شائع مع الأسماء المنتهية بـ ‎-er‎ أو ‎-en‎ أو ‎-el‎. وأحيانًا تتحول a وo وu إلى ä وö وü.",
            "Без нового закінчення. Так роблять багато іменників на -er, -en, -el. Іноді a, o, u стають ä, ö, ü.",
            "Tanpa akhiran baru. Banyak kata benda berakhiran -er, -en, -el seperti ini. Kadang a, o, u menjadi ä, ö, ü."),
        "PL_X" to listOf(
            "A special plural: the ending -um or -a is replaced. Learn it by heart.",
            "جمع خاص: تُستبدل النهاية ‎-um‎ أو ‎-a‎. احفظه عن ظهر قلب.",
            "Особлива множина: закінчення -um або -a замінюється. Вивчіть напам’ять.",
            "Jamak khusus: akhiran -um atau -a diganti. Hafalkan."),
        "PRES_T" to listOf(
            "er, sie, es: the verb ends in -t. After t, d and some consonant groups it is -et.",
            "مع er وsie وes ينتهي الفعل بـ ‎-t‎. وبعد t وd وبعض مجموعات الحروف الساكنة يصبح ‎-et‎.",
            "er, sie, es: дієслово має закінчення -t. Після t, d і деяких груп приголосних — -et.",
            "er, sie, es: kata kerja berakhiran -t. Setelah t, d, dan beberapa gugus konsonan menjadi -et."),
        "PRES_VOWEL" to listOf(
            "This verb changes its vowel with du and er, sie, es. Learn this form with the verb.",
            "يتغير حرف العلة في هذا الفعل مع du ومع er وsie وes. تعلّم هذه الصيغة مع الفعل.",
            "У цьому дієслові голосний змінюється з du та er, sie, es. Вчіть цю форму разом із дієсловом.",
            "Vokal kata kerja ini berubah untuk du dan er, sie, es. Hafalkan bentuk ini bersama kata kerjanya."),
        "PRES_SEP" to listOf(
            "The first part (auf, ein, an …) separates and goes to the end: Sie steht um sieben Uhr auf.",
            "ينفصل الجزء الأول (auf، ein، an …) ويأتي في نهاية الجملة: Sie steht um sieben Uhr auf.",
            "Перша частина (auf, ein, an …) відокремлюється і стоїть у кінці: Sie steht um sieben Uhr auf.",
            "Bagian pertama (auf, ein, an …) terpisah dan berada di akhir: Sie steht um sieben Uhr auf."),
        "PERF_T" to listOf(
            "Regular verb: hat + ge…t.",
            "فعل منتظم: hat + ge…t.",
            "Правильне дієслово: hat + ge…t.",
            "Kata kerja beraturan: hat + ge…t."),
        "PERF_EN" to listOf(
            "Irregular verb: often ge…en, and the vowel can change. Learn the three forms together.",
            "فعل غير منتظم: غالبًا ge…en، وقد يتغير حرف العلة. تعلّم الصيغ الثلاث معًا.",
            "Неправильне дієслово: часто ge…en, голосний може змінюватися. Вчіть три форми разом.",
            "Kata kerja tak beraturan: sering ge…en, dan vokalnya bisa berubah. Hafalkan ketiga bentuknya bersama."),
        "PERF_SEIN" to listOf(
            "With ist, not hat: for movement to another place, for a change, and for bleiben and passieren.",
            "مع ist وليس hat: للحركة إلى مكان آخر، وللتغيّر، ومع bleiben وpassieren.",
            "З ist, а не hat: для руху до іншого місця, для зміни стану, а також з bleiben і passieren.",
            "Dengan ist, bukan hat: untuk gerakan ke tempat lain, untuk perubahan, serta untuk bleiben dan passieren."),
        "PERF_NOGE" to listOf(
            "No extra ge-: verbs with be-, ge-, ver-, er-, ent-, emp-, zer-, some with über-, and all verbs ending in -ieren.",
            "بدون إضافة ge-: الأفعال التي تبدأ بـ be-، ge-، ver-، er-، ent-، emp-، zer-، وبعض أفعال über-، وكل الأفعال المنتهية بـ ‎-ieren‎.",
            "Без додаткового ge-: дієслова з be-, ge-, ver-, er-, ent-, emp-, zer-, деякі з über- та всі дієслова на -ieren.",
            "Tanpa tambahan ge-: kata kerja dengan be-, ge-, ver-, er-, ent-, emp-, zer-, sebagian dengan über-, dan semua yang berakhiran -ieren."),
        "PERF_SEP" to listOf(
            "Separable verb: ge comes after the first part: ein-ge-kauft, an-ge-rufen.",
            "فعل قابل للفصل: تأتي ge بعد الجزء الأول: ein-ge-kauft، an-ge-rufen.",
            "Дієслово з відокремлюваною частиною: ge стоїть після неї: ein-ge-kauft, an-ge-rufen.",
            "Kata kerja terpisah: ge berada setelah bagian pertama: ein-ge-kauft, an-ge-rufen."),
        "PAST_TE" to listOf(
            "Regular verb: the Präteritum has -te: er machte, sie arbeitete.",
            "فعل منتظم: الماضي Präteritum ينتهي بـ ‎-te‎: er machte، sie arbeitete.",
            "Правильне дієслово: Präteritum має -te: er machte, sie arbeitete.",
            "Kata kerja beraturan: Präteritum berakhiran -te: er machte, sie arbeitete."),
        "PAST_X" to listOf(
            "Irregular verb: the vowel changes, and er, sie, es usually has no ending. Learn the three forms together.",
            "فعل غير منتظم: يتغير حرف العلة، وعادةً لا توجد نهاية مع er وsie وes. تعلّم الصيغ الثلاث معًا.",
            "Неправильне дієслово: голосний змінюється, а з er, sie, es закінчення зазвичай немає. Вчіть три форми разом.",
            "Kata kerja tak beraturan: vokalnya berubah, dan er, sie, es biasanya tanpa akhiran. Hafalkan ketiga bentuknya bersama."),
        "COMP_ER" to listOf(
            "Add -er. German does not use mehr for this.",
            "أضف ‎-er‎. لا تستخدم الألمانية كلمة mehr هنا.",
            "Додайте -er. У німецькій тут не вживають mehr.",
            "Tambahkan -er. Bahasa Jerman tidak memakai mehr di sini."),
        "COMP_UML" to listOf(
            "Add -er. In many short adjectives a, o, u also become ä, ö, ü.",
            "أضف ‎-er‎. وفي كثير من الصفات القصيرة تتحول a وo وu إلى ä وö وü.",
            "Додайте -er. У багатьох коротких прикметниках a, o, u також стають ä, ö, ü.",
            "Tambahkan -er. Pada banyak kata sifat pendek a, o, u juga menjadi ä, ö, ü."),
        "COMP_E" to listOf(
            "Adjectives ending in -el, and in -er after au or eu, lose an e: teuer – teurer, dunkel – dunkler.",
            "الصفات المنتهية بـ ‎-el‎، أو بـ ‎-er‎ بعد au أو eu، تفقد حرف e: teuer – teurer، dunkel – dunkler.",
            "Прикметники на -el, а також на -er після au чи eu, втрачають e: teuer – teurer, dunkel – dunkler.",
            "Kata sifat berakhiran -el, dan -er setelah au atau eu, kehilangan satu e: teuer – teurer, dunkel – dunkler."),
        "COMP_X" to listOf(
            "Irregular: learn the three forms together.",
            "شاذ: تعلّم الصيغ الثلاث معًا.",
            "Виняток: вчіть три форми разом.",
            "Tidak beraturan: hafalkan ketiga bentuknya bersama."),
        "SUP" to listOf(
            "am + -sten. After t, d, s, ß, z it is usually -esten. Words with ä, ö, ü in the second form keep it.",
            "am + ‎-sten‎. وبعد t وd وs وß وz تكون عادةً ‎-esten‎. والكلمات التي فيها ä أو ö أو ü في الصيغة الثانية تحتفظ بها.",
            "am + -sten. Після t, d, s, ß, z зазвичай -esten. Якщо в другій формі є ä, ö, ü, вони залишаються.",
            "am + -sten. Setelah t, d, s, ß, z biasanya -esten. Kata dengan ä, ö, ü pada bentuk kedua tetap memakainya."),
        "SUP_X" to listOf(
            "Irregular: learn the three forms together.",
            "شاذ: تعلّم الصيغ الثلاث معًا.",
            "Виняток: вчіть три форми разом.",
            "Tidak beraturan: hafalkan ketiga bentuknya bersama."),
        "CASE_N" to listOf(
            "Nominativ: who or what does or is something? This is the subject of the sentence.",
            "Nominativ (الرفع): من أو ما الذي يفعل شيئًا أو يكون شيئًا؟ هذا هو الفاعل أو المبتدأ.",
            "Nominativ: хто або що щось робить чи чимось є? Це підмет речення.",
            "Nominativ: siapa atau apa yang melakukan atau adalah sesuatu? Ini subjek kalimat."),
        "CASE_A" to listOf(
            "Akkusativ: the direct object (I see whom or what?), time like einen Monat, always after für, durch, gegen, ohne, um, and after in, an, auf, über with a direction.",
            "Akkusativ (النصب): المفعول به المباشر (أرى من أو ماذا؟)، والمدة مثل einen Monat، ودائمًا بعد für، durch، gegen، ohne، um، وبعد in، an، auf، über عند وجود اتجاه.",
            "Akkusativ: прямий додаток (бачу кого або що?), тривалість (einen Monat), завжди після für, durch, gegen, ohne, um, а після in, an, auf, über — коли є напрямок (куди?).",
            "Akkusativ: objek langsung (saya melihat siapa atau apa?), lama waktu seperti einen Monat, selalu setelah für, durch, gegen, ohne, um, dan setelah in, an, auf, über jika ada arah (ke mana?)."),
        "CASE_D" to listOf(
            "Dativ: always after aus, bei, mit, nach, seit, von, zu, and after in, an, auf, vor, unter when it is about a place (where?) or a time (when?).",
            "Dativ (الجر): دائمًا بعد aus، bei، mit، nach، seit، von، zu، وبعد in، an، auf، vor، unter عند الحديث عن مكان (أين؟) أو وقت (متى؟).",
            "Dativ: завжди після aus, bei, mit, nach, seit, von, zu, а після in, an, auf, vor, unter — коли йдеться про місце (де?) або час (коли?).",
            "Dativ: selalu setelah aus, bei, mit, nach, seit, von, zu, dan setelah in, an, auf, vor, unter jika menyatakan tempat (di mana?) atau waktu (kapan?)."),
        "CASE_G" to listOf(
            "Genitiv: whose or of what? Also after während, wegen, trotz. der and das nouns usually get -s or -es: des Hauses.",
            "Genitiv (الإضافة): لمن أو لأي شيء؟ وأيضًا بعد während، wegen، trotz. وأسماء der وdas تأخذ عادةً ‎-s‎ أو ‎-es‎: des Hauses.",
            "Genitiv: чий, чого? Також після während, wegen, trotz. Іменники з der і das зазвичай отримують -s або -es: des Hauses.",
            "Genitiv: milik siapa atau dari apa? Juga setelah während, wegen, trotz. Kata benda der dan das biasanya mendapat -s atau -es: des Hauses."),
        "PREP_ACC" to listOf(
            "After für, um, durch, gegen and ohne the Akkusativ always follows: für den Mann, ohne meine Tasche.",
            "بعد für وum وdurch وgegen وohne يأتي دائمًا Akkusativ (النصب): für den Mann، ohne meine Tasche.",
            "Після für, um, durch, gegen, ohne завжди стоїть Akkusativ: für den Mann, ohne meine Tasche.",
            "Setelah für, um, durch, gegen, dan ohne selalu dipakai Akkusativ: für den Mann, ohne meine Tasche."),
        "PREP_DAT" to listOf(
            "After aus, bei, mit, nach, seit, von and zu the Dativ always follows: mit dem Bus, bei der Post.",
            "بعد aus وbei وmit وnach وseit وvon وzu يأتي دائمًا Dativ (الجر): mit dem Bus، bei der Post.",
            "Після aus, bei, mit, nach, seit, von, zu завжди стоїть Dativ: mit dem Bus, bei der Post.",
            "Setelah aus, bei, mit, nach, seit, von, dan zu selalu dipakai Dativ: mit dem Bus, bei der Post."),
        "PREP_WHERE" to listOf(
            "Where? These say where something is. After in, an, auf, über, unter, vor, hinter, neben, zwischen: Dativ.",
            "أين؟ (Wo?) تدل على مكان الشيء. بعد in وan وauf وüber وunter وvor وhinter وneben وzwischen يأتي Dativ.",
            "Де? (Wo?) Вони показують місце. Після in, an, auf, über, unter, vor, hinter, neben, zwischen — Dativ.",
            "Di mana? (Wo?) Menunjukkan letak sesuatu. Setelah in, an, auf, über, unter, vor, hinter, neben, zwischen: Dativ."),
        "PREP_WHERETO" to listOf(
            "Where to? If something moves to a new place, the same prepositions take the Akkusativ: auf den Tisch, in die Schule.",
            "إلى أين؟ (Wohin?) عند الحركة إلى مكان جديد تأخذ حروف الجر نفسها Akkusativ: auf den Tisch، in die Schule.",
            "Куди? (Wohin?) Коли є рух до нового місця, ті самі прийменники потребують Akkusativ: auf den Tisch, in die Schule.",
            "Ke mana? (Wohin?) Jika ada gerakan ke tempat baru, preposisi yang sama memakai Akkusativ: auf den Tisch, in die Schule."),
        "PREP_GO" to listOf(
            "Where to? nach for cities, countries without an article, directions and nach Hause; zu for people and many places: zum Arzt, zur Post.",
            "إلى أين؟ nach للمدن والبلدان بلا أداة والاتجاهات وnach Hause؛ وzu للأشخاص ولأماكن كثيرة: zum Arzt، zur Post.",
            "Куди? nach — для міст, країн без артикля, напрямків і nach Hause; zu — для людей і багатьох місць: zum Arzt, zur Post.",
            "Ke mana? nach untuk kota, negara tanpa artikel, arah, dan nach Hause; zu untuk orang dan banyak tempat: zum Arzt, zur Post."),
        "PREP_TIME" to listOf(
            "Time: um for the clock, am for days, im for months and seasons, seit for what still goes on, vor for what is over, in for the future.",
            "الوقت: um للساعة، وam للأيام، وim للأشهر والفصول، وseit لما زال مستمرًا، وvor لما انتهى، وin للمستقبل.",
            "Час: um — для годин, am — для днів, im — для місяців і пір року, seit — що ще триває, vor — що минуло, in — майбутнє.",
            "Waktu: um untuk jam, am untuk hari, im untuk bulan dan musim, seit untuk yang masih berlangsung, vor untuk yang sudah lewat, in untuk masa depan."),
        "PREP_GEN" to listOf(
            "After während, wegen, trotz, statt, innerhalb and außerhalb the Genitiv follows: wegen des Regens. In everyday speech you often hear the Dativ.",
            "بعد während وwegen وtrotz وstatt وinnerhalb وaußerhalb يأتي Genitiv (الإضافة): wegen des Regens. وفي الكلام اليومي تسمع Dativ كثيرًا.",
            "Після während, wegen, trotz, statt, innerhalb, außerhalb стоїть Genitiv: wegen des Regens. У розмові часто чути Dativ.",
            "Setelah während, wegen, trotz, statt, innerhalb, dan außerhalb dipakai Genitiv: wegen des Regens. Dalam percakapan sehari-hari sering terdengar Dativ."),
        "PREP_VERB" to listOf(
            "Many verbs and adjectives have a fixed preposition. Learn them together, with the case: warten auf + Akkusativ.",
            "لكثير من الأفعال والصفات حرف جر ثابت. تعلّمها معًا مع الحالة الإعرابية: warten auf + Akkusativ.",
            "Багато дієслів і прикметників мають сталий прийменник. Вчіть їх разом, з відмінком: warten auf + Akkusativ.",
            "Banyak kata kerja dan kata sifat punya preposisi tetap. Hafalkan bersama kasusnya: warten auf + Akkusativ."),
        "FAM_SPLIT" to listOf(
            "Prefixes like auf-, zu- and an- split off and go to the end: ich mache auf. In the Perfekt, ge stands in between: aufgemacht. They are stressed when you speak.",
            "البادئات مثل ‎auf-‎ و‎zu-‎ و‎an-‎ تنفصل وتنتقل إلى آخر الجملة: ich mache auf. وفي Perfekt تأتي ge في الوسط: aufgemacht. ويقع النبر عليها عند النطق.",
            "Префікси auf-, zu-, an- та подібні відокремлюються і стоять у кінці: ich mache auf. У Perfekt посередині стоїть ge: aufgemacht. На них падає наголос.",
            "Awalan seperti auf-, zu-, dan an- terpisah dan pindah ke akhir kalimat: ich mache auf. Dalam Perfekt, ge berada di tengah: aufgemacht. Awalan ini mendapat tekanan."),
        "FAM_FIXED" to listOf(
            "The prefixes be-, ver-, er-, ent-, ge- and zer- never split off: ich verstehe. The Perfekt gets no extra ge: verstanden.",
            "البادئات ‎be-‎ و‎ver-‎ و‎er-‎ و‎ent-‎ و‎ge-‎ و‎zer-‎ لا تنفصل أبدًا: ich verstehe. ولا تُضاف ge في Perfekt: verstanden.",
            "Префікси be-, ver-, er-, ent-, ge- і zer- ніколи не відокремлюються: ich verstehe. У Perfekt ge не додається: verstanden.",
            "Awalan be-, ver-, er-, ent-, ge-, dan zer- tidak pernah terpisah: ich verstehe. Dalam Perfekt tidak ditambahkan ge: verstanden."),
        "FAM_BOTH" to listOf(
            "über, unter, um and wieder can do both. Learn them with the verb: ich unterschreibe, but die Sonne geht unter.",
            "أما über وunter وum وwieder فقد تنفصل أو لا تنفصل. تعلّمها مع الفعل: ich unterschreibe، ولكن die Sonne geht unter.",
            "über, unter, um і wieder бувають і такими, і такими. Вчіть їх разом із дієсловом: ich unterschreibe, але die Sonne geht unter.",
            "über, unter, um, dan wieder bisa terpisah atau tidak. Hafalkan bersama kata kerjanya: ich unterschreibe, tetapi die Sonne geht unter."),
        "DIA_OFFICIAL" to listOf(
            "This is standard German in Austria. You can use it at work, at school and in letters.",
            "هذه كلمة من الألمانية الفصحى في النمسا. يمكنك استخدامها في العمل والمدرسة والرسائل.",
            "Це стандартна німецька мова в Австрії. Це слово можна вживати на роботі, у школі та в листах.",
            "Ini bahasa Jerman baku di Austria. Kamu bisa memakainya di tempat kerja, di sekolah, dan dalam surat."),
        "DIA_FRIENDLY" to listOf(
            "Dialect or everyday speech, friendly. Good with friends and family, not in letters or exams.",
            "كلمة من اللهجة أو الكلام اليومي، ودّية. تناسب الأصدقاء والعائلة، لا الرسائل أو الامتحانات.",
            "Діалект або розмовне слово, дружнє. Добре для друзів і родини, не для листів чи іспитів.",
            "Dialek atau bahasa sehari-hari, ramah. Cocok untuk teman dan keluarga, bukan untuk surat atau ujian."),
        "DIA_NEUTRAL" to listOf(
            "Dialect or everyday speech. You will hear it often; in letters and exams use the standard German word.",
            "كلمة من اللهجة أو الكلام اليومي. ستسمعها كثيرًا، أما في الرسائل والامتحانات فاستخدم الكلمة الفصحى.",
            "Діалект або розмовне слово. Ви часто його чутимете; у листах і на іспитах вживайте стандартне слово.",
            "Dialek atau bahasa sehari-hari. Kamu akan sering mendengarnya; dalam surat dan ujian pakai kata bakunya."),
        "DIA_RUDE" to listOf(
            "Careful, this can sound rude. It is good to understand it, but better not to say it.",
            "انتبه، قد تبدو هذه الكلمة وقحة. من المفيد أن تفهمها، لكن الأفضل ألا تقولها.",
            "Обережно, це може звучати грубо. Добре розуміти це слово, але краще його не казати.",
            "Hati-hati, ini bisa terdengar kasar. Baik untuk dipahami, tetapi sebaiknya jangan diucapkan."),
    )
}
