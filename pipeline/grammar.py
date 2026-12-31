"""Builds content/grammar.txt: 40 grammar questions for each of 6 topics per level, from the forms in content/words.txt
and the sentences in content/prepositions.txt.

Words and sentences are picked by hand below, so that each question has exactly one right answer. Left out are nouns with two
genders or two common plurals, and sentences in which two cases are possible (Wir wandern auf den/dem Berg).
Row: level|topic|word|question|right answer|wrong;wrong;wrong|rule|detail|en|ar|uk|id   (the last four only for sentences not in words.txt)
"""
import collections
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PER_TOPIC = 40
UMLAUT = str.maketrans("aouAOU", "äöüÄÖÜ")

ARTICLE = {
    "A1": "Tisch Berg Kopf Brief Käse Löffel Garten Baum Schuh Mantel Zug Film Monat Schule Tür Straße Stadt Küche Milch Uhr Gabel Zeit Hand "
          "Nacht Lampe Übung Station Brot Haus Kind Auto Fenster Messer Bett Glas Buch Ei Mädchen Hemd Wochenende",
    "A2": "Termin Preis Unfall Flughafen Schlüssel Ausweis Wald Himmel Teppich Vorhang Honig Urlaub Müll Wohnung Prüfung Nachricht Nuss Kuh "
          "Insel Reise Operation Garantie Qualität Bibliothek Mannschaft Haut Reparatur Rezept Spital Zeugnis Geschenk Medikament Museum "
          "Gepäck Gemüse Dach Licht Herz Märchen Gewitter",
    "B1": "Antrag Vertrag Erfolg Grund Beweis Einfluss Vorteil Anspruch Nachweis Strom Frieden Lehrling Betrieb Regierung Behörde Freiheit "
          "Fähigkeit Landschaft Opposition Industrie Frist Auskunft Gewalt Gebühr Kritik Herkunft Republik Gesetz Urteil Gericht Ergebnis "
          "Ereignis Parlament Recht Klima Organ Einkommen Vermögen Symptom Publikum",
}
ENDINGS = {"ung": "die", "heit": "die", "keit": "die", "schaft": "die", "ion": "die", "tät": "die", "ik": "die", "chen": "das", "ment": "das", "um": "das", "ling": "der"}

PLURAL = {
    "A1": "Apfel Buch Haus Tür Tisch Zug Stadt Arzt Kind Brief Paket Koch Fahrrad Ei Kuchen Semmel Mutter Bruder Schwester Zimmer Bett Fenster "
          "Auto Bus Baum Blume Hund Uhr Hand Auge Glas Bild Kleid Schuh Mann Frau Tochter Baby Freundin Zahn",
    "A2": "Wohnung Nachbar Preis Firma Unfall Flughafen Erdapfel Spiel Rezept Kollege Werkstatt Zeugnis Prüfung Spital Medikament Ausweis Wald "
          "Kuh Gewitter Lied Geschenk Kunde Museum Verein Rätsel Nuss Topf Vorhang Dach Patient Herz Ausflug Strand Insel Praktikum Student "
          "Verkäufer Fach Wörterbuch Stein",
}
PLURAL_WRONG = {"Baby": "Babies Babyen Babye", "Auto": "Auten Autoe Auto", "Firma": "Firmas Firma Firmae", "Museum": "Museums Museume Museum",
                "Praktikum": "Praktikums Praktikume Praktikum", "Bus": "Buse Büsse Bussen", "Mutter": "Mutters Mutter Müttern", "Mann": "Manner Männe Manns",
                "Freundin": "Freundins Freundine Freundinen", "Ei": "Eis Eien Ei", "Zeugnis": "Zeugnise Zeugnis Zeugnissen", "Kuchen": "Küchen Kuchens Kuchene",
                "Wörterbuch": "Wörterbucher Wörterbüche Wörterbuchs", "Verkäufer": "Verkäufern Verkäufers Verkäuferen", "Herz": "Herze Herzer Herzens", "Nuss": "Nusse Nussen Nüssen", "Frau": "Fraue Fräue Fraus", "Werkstatt": "Werkstatts Werkstatte Werkstättens"}

PRESENT = ("gehen essen kaufen helfen warten trinken lesen schreiben sprechen lernen schlafen wohnen arbeiten kommen machen sehen hören fahren fliegen "
           "laufen spielen geben nehmen suchen finden öffnen schließen stehen sitzen liegen bringen bleiben kennen heißen lachen tanzen waschen "
           "aufstehen einkaufen verstehen")
PERFECT = {
    "A1": "gehen essen kaufen helfen warten trinken lesen schreiben sprechen lernen schlafen wohnen arbeiten kommen machen sehen hören kochen fahren "
          "fliegen laufen spielen sagen fragen geben nehmen suchen finden öffnen bringen bleiben lachen singen brauchen waschen aufstehen einkaufen "
          "beginnen besuchen verstehen",
    "A2": "gewinnen verlieren bezahlen erklären umziehen reparieren kündigen einladen vergessen anrufen feiern abholen ausfüllen bestellen empfehlen "
          "erzählen gefallen gehören leihen mieten mitnehmen passieren schneiden tragen treffen verkaufen verpassen wandern zuhören aufräumen "
          "aussteigen einsteigen vorstellen bitten ändern anziehen abwaschen braten danken fehlen",
    "B1": "steigen sinken schützen warnen berichten vermeiden erreichen verbieten erlauben verändern streiten ablehnen abstimmen annehmen behandeln "
          "beweisen entstehen entlassen entwickeln erhöhen genehmigen leiden retten stehlen verhindern verzichten wachsen zerstören zunehmen "
          "betreffen beantragen verlängern bewerben renovieren überweisen umtauschen teilnehmen zustimmen überzeugen messen",
}
PAST = ("gehen kommen fahren sehen geben nehmen finden schreiben sprechen lesen bringen bleiben stehen beginnen helfen verlieren vergessen tragen "
        "treffen einladen anrufen umziehen bitten schneiden steigen sinken vermeiden verbieten streiten annehmen beweisen entstehen leiden wachsen "
        "bewerben betreffen messen fordern berichten entwickeln")
# "hat gefahren" exists too (Er hat mich gefahren), so the other helper verb is no wrong answer there.
BOTH_HELPERS = "fahren fliegen laufen umziehen".split()
# Without an object, so "ist geschlafen" is always wrong. Not here: ist gefallen (fallen), ist gewohnt (used to). "ist verkauft" would be a correct sentence, only not the Perfekt.
NO_OBJECT = "schlafen arbeiten lachen helfen warten gehören danken zuhören fehlen leiden streiten zustimmen teilnehmen verzichten zunehmen".split()

COMPARATIVE = ("groß alt jung kurz lang warm kalt krank gut hoch stark schwach hart scharf teuer dunkel gefährlich pünktlich günstig laut sauber "
               "langweilig breit eng hell ehrlich faul fleißig freundlich früh ruhig spannend stolz tief bunt schnell schön billig langsam schwer")
SUPERLATIVE = ("beliebt wichtig öffentlich nachhaltig gerecht schwierig abhängig aktuell bekannt deutlich dringend ernst geheim gering häufig künstlich "
               "mutig notwendig offiziell persönlich politisch ordentlich sinnvoll sozial streng vernünftig vorsichtig wirksam heftig gründlich gut "
               "hoch groß jung alt kurz stark hart heiß teuer")

CASES = {
    "A1": {"A": "Apfel Brief Kaffee Monat Semmel Sohn Mund Weg Stift Euro Ball Konto Ei Glas Handtuch Bild Taxi Formular Fahrkarte Birne Tasse Tür Frage Karte Flasche",
           "N": "Kopf Herd Fuß Bauch Ausgang Satz Mond Zug Hund Markt Haar Schiff Land Sonne Toilette"},
    "A2": {"D": "Kassa Verein Dach Garage Streit Spritze Operation Autobahn Abfahrt Seilbahn Bibliothek Wiese Bühne Webseite Werkstatt Mahlzeit "
                "Tisch Küche Arbeit Fahrrad Gabel Sofa Boden Tasche",
           "A": "Termin Unfall Erdapfel Sieg Müll Pfanne Licht Haut Parkplatz Ausflug Stein Blitz Gutschein Rollstuhl Handschuh Wanderung"},
    "B1": {"D": "Streik Grenze Krise Krieg Vorfall Konkurrenz Verpackung Sucht Niederlage Umgebung Bedingung Facharzt Rollator Theke",
           "A": "Vertrag Forschung Kredit Vorschlag Brand Verlust Nachweis Labor Erde Befund Kompromiss Kritik Erwärmung Ambulanz"},
}
GENITIVE = """Prüfung|Während [der] Prüfung dürfen Sie nicht sprechen.|You must not talk during the exam.|لا يجوز لك التحدث أثناء الامتحان.|Під час іспиту не можна розмовляти.|Selama ujian Anda tidak boleh berbicara.
Sturm|Wegen [des] Sturms fahren heute keine Züge.|Because of the storm there are no trains today.|بسبب العاصفة لا تسير القطارات اليوم.|Через бурю сьогодні не їздять поїзди.|Karena badai hari ini tidak ada kereta.
Monat|Am Ende [des] Monats kommt der Lohn.|The wages come at the end of the month.|يأتي الراتب في نهاية الشهر.|Зарплата приходить наприкінці місяця.|Upah datang pada akhir bulan.
Regen|Trotz [des] Regens gehen wir spazieren.|We go for a walk in spite of the rain.|نذهب للتنزه رغم المطر.|Попри дощ ми йдемо гуляти.|Meskipun hujan kami berjalan-jalan.
Haus|Das Dach [des] Hauses ist kaputt.|The roof of the house is broken.|سقف البيت متضرر.|Дах будинку пошкоджений.|Atap rumah itu rusak.
Wand|Die Farbe [der] Wand gefällt mir.|I like the colour of the wall.|يعجبني لون الجدار.|Мені подобається колір стіни.|Saya suka warna dinding itu.
Fahrkarte|Der Preis [der] Fahrkarte ist gestiegen.|The price of the ticket has gone up.|ارتفع سعر التذكرة.|Ціна квитка зросла.|Harga tiket itu naik.
Firma|Die Chefin [der] Firma kommt aus Tirol.|The boss of the company comes from Tyrol.|مديرة الشركة من تيرول.|Керівниця фірми родом із Тіролю.|Bos perusahaan itu berasal dari Tirol.
Unfall|Wegen [eines] Unfalls gibt es heute Stau.|There is a traffic jam today because of an accident.|يوجد ازدحام اليوم بسبب حادث.|Через аварію сьогодні затор.|Karena kecelakaan hari ini ada kemacetan.
Freundin|Das ist das Auto [einer] Freundin von mir.|That is the car of a friend of mine.|هذه سيارة صديقة لي.|Це машина моєї подруги.|Itu mobil seorang teman perempuan saya.
Gespräch|Während [des] Gesprächs läutet sein Handy.|His mobile rings during the conversation.|يرن هاتفه أثناء الحديث.|Під час розмови дзвонить його телефон.|Ponselnya berdering selama percakapan itu.
Museum|Der Eingang [des] Museums ist links.|The entrance of the museum is on the left.|مدخل المتحف على اليسار.|Вхід до музею ліворуч.|Pintu masuk museum itu ada di sebelah kiri."""

FORMS = {  # nominative, accusative, dative, genitive
    ("der", 1): "der den dem des", ("das", 1): "das das dem des", ("die", 1): "die die der der",
    ("der", 0): "ein einen einem eines", ("das", 0): "ein ein einem eines", ("die", 0): "eine eine einer einer",
}


def others(right, candidates, n=3):
    out = []
    for c in candidates:
        if c != right and c not in out:
            out.append(c)
    assert len(out) >= n, (right, out)
    return out[:n]


def article(w):
    tip = next((e for e, a in ENDINGS.items() if w["word"].endswith(e) and a == w["article"]), "")
    return f"___ {w['word']}", w["article"], others(w["article"], ["der", "die", "das"], 2), "ART_END" if tip else "ART", f"-{tip} → {w['article']}" if tip else ""


def plural(w):
    s, right = w["word"], w["form"][4:].split(" ")[0]
    head = s[:-1] if s.endswith("e") else s
    # Umlaut on the last a, o, u (au counts as a): Apfel - Äpfel, Baum - Bäum
    m = [x for x in re.finditer("[ae]u|[AE]u|[aouAOU]", s) if x[0].lower() != "eu"]
    uml = s[:m[-1].start()] + s[m[-1].start()].translate(UMLAUT) + s[m[-1].start() + 1:] if m else s
    toggled = right.translate(str.maketrans("äöüÄÖÜ", "aouAOU")) if right.startswith(uml[:len(uml) - 1]) and uml != s else ""
    if s in PLURAL_WRONG:
        wrong = PLURAL_WRONG[s].split()
    else:
        cands = [toggled, uml + ("" if uml.endswith("e") else "e") if uml != s else "", head + "en", s + "s", head + "er", head + "e", s]
        wrong = [c for c in cands if c]
    ending = right[len(s):]
    rule = "PL_X" if s in ("Museum", "Firma", "Praktikum") else "PL_0" if len(right) == len(s) else "PL_N" if ending in ("n", "en", "nen") else "PL_S" if ending == "s" else "PL_ER" if ending == "er" else "PL_E"
    return f"{w['article']} {s} → die ___", right, others(right, wrong), rule, ""


def verb(w):
    pres, past, perf = re.sub(r" \(.*", "", w["form"]).split(", ")
    prefix = pres.split(" ")[1] if " " in pres else ""
    core = w["word"][len(prefix):]
    stem = core[:-2] if core.endswith("en") else core[:-1]
    aux, part = perf.split(" ")
    no_ge = (re.match("be|ver|er|ent|emp|zer|ge|über", core) or core.endswith("ieren")) and core not in ("geben", "gehen")
    e = "e" if re.search("[td]$|[^aeiouhlrmn]n$|[^aeiouhlrmn]m$", stem) else ""
    return dict(pres=pres, past=past, prefix=prefix, core=core, stem=stem, aux=aux, part=part, no_ge=bool(no_ge), e=e)


def present(w):
    v = verb(w); p = v["pres"].split(" ")[0]; stem = v["stem"]
    du = p[:-1] + "st"
    regular = stem + v["e"] + "t"
    if v["prefix"]:
        wrong, rule = [v["prefix"] + p, f"{du} {v['prefix']}", w["word"]], "PRES_SEP"
    else:
        wrong = [regular, w["word"], du, v["part"], "ge" + p]
        if re.search("[sßz]st$", du) and p != regular:  # du isst = er isst
            wrong.remove(du)
        rule = "PRES_T" if p == regular else "PRES_VOWEL"
    return f"{w['word']} → er/sie/es ___", v["pres"], others(v["pres"], wrong), rule, ""


def perfect(w):
    v = verb(w); aux, part, pre = v["aux"], v["part"], v["prefix"]
    other = "hat" if aux == "ist" else "ist"
    core = part[len(pre):]
    weak = ("" if v["no_ge"] else "ge") + v["stem"] + v["e"] + "t"
    strong = ("" if v["no_ge"] else "ge") + v["core"]
    fake = pre + (strong if core == weak else weak)
    if w["word"] == "wachsen":
        fake = "gewuchsen"  # gewachst means waxed
    typical = "ge" + part if v["no_ge"] else "ge" + pre + core[2:] if pre else fake
    swap = w["word"] not in BOTH_HELPERS and (aux == "ist" or w["word"] in NO_OBJECT)
    wrong = ([f"{other} {part}"] if swap else []) + [f"{aux} {typical}", f"{aux} {fake}", f"{other} {fake}", f"{aux} {w['word']}"]
    rule = "PERF_SEIN" if aux == "ist" else "PERF_SEP" if pre else "PERF_NOGE" if v["no_ge"] else "PERF_T" if core == weak else "PERF_EN"
    return f"{w['word']} → er/sie/es ___", f"{aux} {part}", others(f"{aux} {part}", wrong), rule, f"{w['word']} – {v['past']} – {aux} {part}"


def past(w):
    v = verb(w); right = v["past"]; weak = v["stem"] + v["e"] + "te"
    if v["prefix"]:
        wrong = [v["prefix"] + right.split(" ")[0], v["pres"], v["part"]]
    else:
        wrong = ["wuchste" if w["word"] == "wachsen" else weak if right != weak else right + "n", v["pres"], v["part"], "ge" + v["part"]]
    return f"{w['word']} → er/sie/es ___", right, others(right, wrong), "PAST_TE" if right == weak else "PAST_X", f"{w['word']} – {right} – {v['aux']} {v['part']}"


def comparative(w):
    s = w["word"]; right, sup = w["form"].split(", ")
    plain = {"hoch": "hocher", "gut": "guter", "teuer": "", "dunkel": ""}.get(s, s + "er")
    fake = s.translate(UMLAUT) + "er" if s in ("laut", "faul", "stolz", "bunt") else ""
    fake = {"laut": "läuter", "faul": "fäuler"}.get(s, fake)
    wrong = [plain, fake, f"mehr {s}", sup, f"mehr {right}"]
    rule = "COMP_X" if s in ("gut", "hoch") else "COMP_E" if s in ("teuer", "dunkel") else "COMP_UML" if right != s + "er" else "COMP_ER"
    return f"{s} → ___ als …", right, others(right, [c for c in wrong if c]), rule, f"{s} – {right} – {sup}"


def superlative(w):
    s = w["word"]; comp, right = w["form"].split(", ")
    stem = right[3:-4]
    toggled = {"gut": "am gutesten", "hoch": "am hochsten", "groß": "am größesten"}.get(s, f"am {stem[:-1]}sten" if stem.endswith("e") else f"am {stem}esten")
    wrong = [f"am {comp}", toggled if s != "politisch" else "", f"am mehr {s}", comp]
    return f"{s} – {comp} – ___", right, others(right, [c for c in wrong if c]), "SUP_X" if s in ("gut", "hoch", "groß") else "SUP", f"{s} – {comp} – {right}"


def case(w, c, sentence):
    """sentence has the article in [brackets]."""
    shown = re.search(r"\[(\w+)\]", sentence)[1]
    right = shown.lower()
    fit = str.capitalize if shown != right else str  # at the start of a sentence
    forms = FORMS[(w["article"], int(right[0] == "d"))].split()
    assert forms["NADG".index(c)] == right, (w["word"], c, right)
    pool = [*forms, *("der die das den dem".split() if right[0] == "d" else "ein eine einen einem einer".split())]
    if c != "G":
        pool.remove(forms[3]) if forms[3] in ("des", "eines") else None
    return f"{re.sub(r'\[\w+\]', '___', sentence)} ({w['article']} {w['word']})", shown, [fit(o) for o in others(right, pool)], f"CASE_{c}", " · ".join(f"{n} {f}" for n, f in zip(("Nominativ", "Akkusativ", "Dativ", "Genitiv"), forms))


def build():
    words = {}
    for line in (ROOT / "content/words.txt").read_text("utf-8").splitlines():
        c = line.split("|")
        if len(c) == 19:
            words[c[0]] = dict(word=c[0], level=c[1], article=c[3], form=c[4], sentence=c[9])
    rows = []

    def add(level, topic, names, f):
        names = names.split() if isinstance(names, str) else names
        for n in names:
            q, right, wrong, rule, detail = f(words[n])
            rows.append([level, topic, n, q, right, ";".join(wrong), rule, detail, "", "", "", ""])

    for level in ("A1", "A2", "B1"):
        add(level, "ARTICLE", ARTICLE[level], article)
        if level in PLURAL:
            add(level, "PLURAL", PLURAL[level], plural)
        if level == "A1":
            add(level, "PRESENT", PRESENT, present)
        add(level, "PERFECT", PERFECT[level], perfect)
        if level == "B1":
            add(level, "PAST", PAST, past)
        if level != "A1":
            add(level, "COMPARISON", COMPARATIVE if level == "A2" else SUPERLATIVE, comparative if level == "A2" else superlative)
        for c, names in CASES[level].items():
            add(level, "CASES", names, lambda w: case(w, c, re.sub(r"(\w+) \[(\w+)\]", r"[\1] \2", w["sentence"])))
        if level == "B1":
            for line in GENITIVE.splitlines():
                n, sentence, *translations = line.split("|")
                q, right, wrong, rule, detail = case(words[n], "G", sentence)
                rows.append([level, "CASES", n, q, right, ";".join(wrong), rule, detail, *translations])
        count = collections.Counter()
        for line in (ROOT / "content/prepositions.txt").read_text("utf-8").splitlines():
            if line.startswith(level + "|"):
                _, sentence, wrong, rule, detail, *translations = line.split("|")
                right = re.search(r"\[(\w+)\]", sentence)[1]
                count[right] += 1
                rows.append([level, "PREPOSITION", f"{right}{count[right]}", sentence.replace(f"[{right}]", "___"), right, wrong, "PREP_" + rule, detail, *translations])
    return rows


if __name__ == "__main__":
    rows = build()
    (ROOT / "content/grammar.txt").write_text("# Made by pipeline/grammar.py. level|topic|word|question|right|wrong;wrong|rule|detail|en|ar|uk|id\n" + "\n".join("|".join(r) for r in rows) + "\n", "utf-8")
    print(f"Wrote {len(rows)} questions")
