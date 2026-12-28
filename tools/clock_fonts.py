#!/usr/bin/env python3
"""Builds Wallzy's clock fonts from a checkout of github.com/google/fonts.

    git clone --depth 1 --filter=blob:none --sparse https://github.com/google/fonts gf
    pip install fonttools
    python3 tools/clock_fonts.py gf

Only SIL OFL fonts are used. A trimmed font is a modified font, and the OFL forbids giving a modified
font a Reserved Font Name, so any family that reserves its name is skipped.
"""
import json
import re
import subprocess
import sys
from concurrent.futures import ProcessPoolExecutor
from io import BytesIO
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FAMILIES = {
    "Sans": """manrope outfit sora urbanist plusjakartasans dmsans figtree lexend rubik worksans montserrat
        raleway poppins publicsans redhatdisplay spacegrotesk syne epilogue bevietnampro onest unbounded
        instrumentsans hankengrotesk schibstedgrotesk familjengrotesk kumbhsans jost albertsans geologica
        gabarito wixmadefordisplay afacad funneldisplay hostgrotesk""",
    "Rounded": """nunito quicksand fredoka varelaround comfortaa baloo2 mplusrounded1c dongle
        sniglet mali itim sourgummy coiny gluten grandstander madimione dynapuff""",
    "Condensed": """bebasneue oswald anton barlowcondensed sairacondensed bigshouldersdisplay teko
        leaguegothic sofiasansextracondensed antonio pathwaygothicone fjallaone archivonarrow
        robotocondensed staatliches sixcaps khand smoochsans saira""",
    "Serif": """playfairdisplay fraunces dmserifdisplay cormorantgaramond bodonimoda instrumentserif
        lora cinzel marcellus gloock youngserif abrilfatface ebgaramond newsreader prata literata vollkorn alegreya spectral shrikhand yesevaone
        playfair gildadisplay italiana bitter robotoslab zillaslab rozhaone gupter chonburi""",
    "Mono": """jetbrainsmono spacemono ibmplexmono robotomono dmmono majormonodisplay sharetechmono
        azeretmono martianmono redhatmono syncopate vt323 doto handjet jersey10 nanummyeongjo xanhmono b612mono""",
    "Display": """orbitron audiowide michroma monoton righteous bungee bungeeinline blackopsone
        russoone limelight poiretone federo megrim gruppo syncopate pressstart2p silkscreen
        pixelifysans rubikmonoone titanone lilitaone bangers climatecrisis tiltneon tiltprism
        kumarone kronaone squadaone wallpoet stalinistone zendots tourney fasterone
        bowlbyone alfaslabone passionone ultra chango delagothicone rammettoone
        rubikglitch codystar bytesized oi ranchers rubikbubbles rubikwetpaint bigshouldersstencil turretroad iceland nosifer sarpanch""",
    "Script": """pacifico caveat dancingscript permanentmarker satisfy greatvibes lobster kaushanscript
        indieflower kalam patrickhand handlee playpensans shadowsintolight amaticsc gochihand sacramento reeniebeanie rocksalt""",
}
UNICODES = [*range(0x20, 0x7F), *range(0xA0, 0x180), 0x2013, 0x2019, 0x2032, 0x20AC]
PREFERRED = ["Bold", "SemiBold", "Regular", "Medium", "Black"]
OUT = Path(__file__).resolve().parent.parent / "engine/src/main/assets/fonts"


def build(job):
    try:
        return convert(job)
    except (KeyError, AttributeError, ValueError) as e:
        return ("broken", f"{job[0].name}: {e!r}")


def convert(job):
    folder, category = job
    info = (folder / "METADATA.pb").read_text()
    licence = (folder / "OFL.txt").read_text()
    head = licence.split("-----")[0]
    if re.search(r"reserved\s+font\s+name", head, re.I):
        return ("reserved", folder.name)
    name = re.search(r'^name: "(.+)"', info, re.M).group(1)
    files = [f for f in re.findall(r'filename: "(.+)"', info) if "Italic" not in f]
    file = min(files, key=lambda f: next((i for i, p in enumerate(PREFERRED) if p in f), 99))
    font = TTFont(folder / file)
    if any(ord(c) not in font.getBestCmap() for c in "0123456789:"):
        return ("digits", folder.name)
    # Trim first: a few fonts carry variation data for glyphs that the instancer cannot follow.
    options = subset.Options(layout_features=["kern", "mark", "tnum", "lnum"], hinting=False, notdef_outline=True)
    options.name_IDs = [0, 1, 2, 3, 4, 6, 13, 14]
    options.drop_tables += ["DSIG", "FFTM", "meta"]
    trimmer = subset.Subsetter(options)
    trimmer.populate(unicodes=UNICODES)
    trimmer.subset(font)
    low = high = font["OS/2"].usWeightClass
    if "fvar" in font:
        # Round-trip so the instancer starts from a clean, fully loaded font.
        buffer = BytesIO()
        font.save(buffer)
        font = TTFont(buffer)
        pins = {a.axisTag: None for a in font["fvar"].axes if a.axisTag != "wght"}
        if pins:
            font = instancer.instantiateVariableFont(font, pins)
        if "fvar" in font:
            axis = font["fvar"].axes[0]
            low, high = int(axis.minValue), int(axis.maxValue)
    target = OUT / "clock" / f"{folder.name}.ttf"
    font.save(target)
    notice = " ".join(head.split("This Font Software")[0].split())
    return ("ok", dict(id=folder.name, name=name, category=category, minWeight=low, maxWeight=high), notice)


def main():
    repo = Path(sys.argv[1]).resolve()
    wanted = {}
    for category, names in FAMILIES.items():
        for n in names.split():
            wanted.setdefault(n, category)
    subprocess.run(["git", "sparse-checkout", "set", *[f"ofl/{n}" for n in wanted]], cwd=repo, check=True)
    jobs = [(repo / "ofl" / n, c) for n, c in wanted.items() if (repo / "ofl" / n / "OFL.txt").exists()]
    (OUT / "clock").mkdir(parents=True, exist_ok=True)
    for old in (OUT / "clock").glob("*.ttf"):
        old.unlink()
    with ProcessPoolExecutor(3) as pool:
        results = list(pool.map(build, jobs))
    fonts = [r for r in results if r[0] == "ok"]
    order = list(FAMILIES)
    fonts.sort(key=lambda r: (order.index(r[1]["category"]), r[1]["name"]))
    lines = ",\n".join("  " + json.dumps(r[1], ensure_ascii=False) for r in fonts)
    (OUT / "clock_fonts.json").write_text(f"[\n{lines}\n]\n")
    body = (OUT / "Inter-OFL.txt").read_text().split("\n", 1)[1].strip()
    notices = "\n".join(f"{r[1]['name']}: {r[2]}" for r in fonts)
    (OUT / "clock-OFL.txt").write_text(
        "The clock fonts below were trimmed to the characters a clock needs.\n\n" + notices + "\n\n" + body + "\n")
    print(len(fonts), "fonts")
    print("skipped, reserved name:", [r[1] for r in results if r[0] == "reserved"])
    print("skipped, no digits:", [r[1] for r in results if r[0] == "digits"])
    print("skipped, fontTools cannot process:", [r[1] for r in results if r[0] == "broken"])
    print("not found:", [n for n in wanted if not (repo / "ofl" / n / "OFL.txt").exists()])


if __name__ == "__main__":
    main()
