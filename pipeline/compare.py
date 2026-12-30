import json, os, random, sys, time
import trends, grow
from trends import rows_of, ROOT
r = int(sys.argv[1]); topics = json.load(open("/tmp/topics.json"))
lex, col = rows_of(ROOT / "content/words.txt"), rows_of(grow.COLLECTION); known = lex + col
rnd = random.Random(r)
def part(name, f):
    t = time.time(); print(f"### {name}")
    try: res = f()
    except Exception as e: res = [f"FAILED {type(e).__name__}: {e}"]
    for x in (res if isinstance(res, list) else [res]): print("OUT", x if isinstance(x, str) else json.dumps(x, ensure_ascii=False))
    print(f"took {time.time() - t:.0f} s", flush=True)
part("news", lambda: trends.write_with_claude(topics, known))
part("short", lambda: trends.write_short_words("B1", 15, known))
part("text", lambda: trends.write_text(topics))
part("words", lambda: [f"{a} {x}" for a, x in grow.write_words(grow.areas_today(3 + r), known)])
every = [x.split("|") for x in rows_of(ROOT / "content/grammar.txt")]
def prep(): return ["|".join(x) for x in grow.write_prepositions("B1", {x[3] for x in every if x[1] == "PREPOSITION"})]
part("prepositions", prep)
def check():
    # 60 questions that are known to be good, and 30 whose "solution" is wrong
    words = [grow.word_of(x) for x in known]
    good = random.Random(5 + r).sample(every, 60); bad = []
    for x in random.Random(9 + r).sample([e for e in every if e not in good], 30):
        w = x[5].split(";"); bad.append([*x[:4], w[0], ";".join([x[4], *w[1:]]), *x[6:]])
    ok = grow.checked(good + bad, words, rnd); k = {(x[3], x[4]) for x in ok}
    return [f"good accepted {sum((x[3], x[4]) in k for x in good)}/60, wrong accepted {sum((x[3], x[4]) in k for x in bad)}/30"]
part("checker", check)
fam, src = grow.families_of(ROOT / "content/families.txt", grow.FAMILIES), grow.verbs_source()
levels = {l.split("|")[0]: l.split("|")[1] for l in known}
for bases, wanted in grow.family_jobs(fam, src, 11 + r):
    part("families " + ",".join(bases) + " wanted " + ",".join(wanted), lambda: ["|".join([b, h, x]) for b, h, x in grow.write_families(fam, bases, wanted, levels, src, rnd)])
