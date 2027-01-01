"""Finds grammar mistakes in new sentences with LanguageTool (https://languagetool.org, license LGPL 2.1), which runs on this computer.

Install it once: gradle -p pipeline/languagetool installDist
Without it, or if it fails, nothing is found and everything else goes on. Only its clear rules count. Its hints on style and commas are mostly
wrong for short explanations, and spelling is checked by dictionary.py, which knows more Austrian words and names.
"""
import atexit, re, select, subprocess, sys
from pathlib import Path

PROGRAM = Path(__file__).resolve().parent / "languagetool/build/install/languagetool/bin/languagetool"
CATEGORIES, RULES = {"GRAMMAR", "CONFUSED_WORDS"}, {"KOMP_WIE"}  # KOMP_WIE: älter wie ich
SECONDS = 60  # for one answer; the first one takes about ten
_process, _off = None, False


def _answer(text):
    global _process
    if _process is None:
        _process = subprocess.Popen([PROGRAM], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        atexit.register(_process.kill)
    _process.stdin.write(text.encode() + b"\n"); _process.stdin.flush()
    if not select.select([_process.stdout], [], [], SECONDS)[0]:
        raise TimeoutError("no answer")
    line = _process.stdout.readline()
    if not line:
        raise EOFError("it has stopped")
    return line.decode().rstrip("\n")


def mistakes(text):
    """What is wrong in the text, for example ["den (DEN_DEM)"]. The gap of a sentence may still be in [brackets]."""
    global _off
    if _off:
        return []
    try:
        found = [m.split("|", 2) for m in _answer(re.sub(r"[\[\]]", "", " ".join(text.split()))).split("\t") if m]
    except Exception as e:
        _off = True
        if _process:
            _process.kill()
        print(f"::warning::Grammar is not checked, LanguageTool is not available: {e}")
        return []
    return [f"{words} ({rule})" for category, rule, words in found if category in CATEGORIES or rule in RULES]
