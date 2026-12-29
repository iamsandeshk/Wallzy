#!/usr/bin/env python3
"""Renders Wallzy's shader wallpapers. Original artwork, drawn entirely by the code in this folder.

Each wallpaper is two layers: a complete background and a transparent subject.

    pip install numpy scipy pillow
    npm install playwright                    # with its Chromium
    python3 tools/walls/make.py [id ...]      # all 100 take about an hour
    python3 tools/walls/make.py --catalog     # only the list of names
"""
import json
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, zoom

HERE = Path(__file__).resolve().parent
DEMO = HERE.parent.parent / "engine/src/main/assets/demo"
WALLS = []


def wall(id, name, category, tags, clock, scene, a, b, colors, **more):
    names = ("C0", "C1", "C2", "C3", "C4", "C5")
    extra = more.pop("light", {})
    WALLS.append(dict(id=id, name=name, category=category, tags=tags.split(), clockStyle=clock, scene=scene, A=a, B=b,
                      colors={**dict(zip(names, colors.split())), **extra}, seed=more.pop("seed", len(WALLS) % 17 + 1), **more))


# --- Heroes. Original characters: scene numbers are explained at the top of each scene file.
def hero(id, name, tags, clock, a, b, colors, **more):
    wall(id, name, "Heroes", "hero mask armour " + tags, clock, "helmet", a, b, colors, **more)


def figure(id, name, tags, clock, a, b, colors, **more):
    wall(id, name, more.pop("category", "Heroes"), tags, clock, "figure", a, b, colors, **more)


hero("sentinel", "Sentinel", "orange night", "blockbuster", [0, 1, 1, .28], [0, .5, 3, 0], "2c3440 d06a2a ffb45a 10121a 1c1a24 d8703a")
hero("cobalt", "Cobalt", "blue rain", "rimlight", [1, 3, 0, -.32], [0, .9, 2, 1], "24406a 9fb2c8 7fd8ff 060c18 0e1a30 3a78c8")
hero("wraith", "Wraith", "hood green rain dark", "noir", [0, 0, 0, .12], [1, 0, 0, 1], "1f3a30 2a2a2a b4ff6a 050a0a 0c1a16 2f7a5a")
hero("ivory", "Ivory Guard", "white gold", "title-card", [2, 0, 1, .22], [0, .15, 1, 0], "dcdce2 c8a04a 6ae0ff 2a3a5a 5a7ab0 bcd4ff", seed=4)
hero("violet-hour", "Violet Hour", "purple neon", "hologram", [1, 2, 1, .3], [0, .3, 3, 0], "4a2a7a 1c1c26 ff5ad0 0a0618 1a0e34 8a3ad8")
hero("ember-hood", "Ember", "hood red fire", "embers", [0, 0, 0, -.2], [1, 0, 0, 0], "5a1c14 2a1a1a ffb04a 120406 2a0c0a d84a20")
hero("jade-knight", "Jade Knight", "green knight", "chrome-title", [2, 3, 1, -.25], [0, .7, 2, 0], "1c6a54 b8c4bc d8ff7a 06120e 0e2a22 3ab088", pro=True)
hero("sandstorm", "Sandstorm", "desert gold dust", "monolith", [3, 1, 1, .3], [0, 1, 0, 0], "a8804a 4a3a2a ffe08a 8a5a30 c08a50 ffd08a", pro=True)
figure("rooftop", "City Watch", "hero cape city sunset", "skyfall", [1, 0, 1.25, .35], [2, .98, -.16, 0], "1e2a3a d87a20 ffe08a 1a1440 5a2a5a ff8a4a")
figure("moonwatch", "Moonwatch", "hero cape moon night", "eclipse", [0, 0, 1.5, 3.3], [1, .98, -.12, 1], "20242c 3a4a6a 8ad0ff 0a0f1e 1c2740 d8e2f2")
figure("ascent", "Ascent", "hero flying cape blue", "warp", [2, 0, 1.2, .3], [0, .84, -.12, 2], "d8dce4 e88a1a fff3b0 0a2a5a 1a5a9a bfe8ff")
figure("stormcaller", "Stormcaller", "hero lightning storm purple", "arc-light", [3, 0, 1., .4], [2, 1.12, -.12, 3], "3a2a5a 6a3ad0 c9a0ff 0c0a1e 241a40 b9a0ff")
figure("last-light", "Last Light", "hero cape sunset red", "long-shadow", [0, 0, 1.6, 2.9], [1, 1, -.12, 0], "2a2226 8a2a3a ffb07a 2a1030 b0443a ffb060", seed=7)
figure("velocity-hero", "Breakneck", "hero flying red speed", "meteor", [2, 0, 1.4, -.5], [0, .84, -.12, 2], "3a1a6a d02a6a ffd0f0 1a0630 6a1a6a ff9ad0", seed=5, pro=True)
figure("night-shift", "Night Shift", "hero city green night", "widescreen", [3, 0, 1.2, -.5], [2, 1.12, -.12, 0], "16302a 1aa078 b0ffd8 04100f 0a3a3a 5affc0", seed=9, pro=True)


# --- Space
def space(id, name, tags, clock, a, b, colors, **more):
    wall(id, name, "Space", "space stars " + tags, clock, "space", a, b, colors, **more)


space("event-horizon", "Event Horizon", "black hole orange", "orbit-ring", [0, .2, 1.3, 0], [], "ff8a3a 8a2a10 ffe6b0 020308 060508 4a2440")
space("singularity", "Singularity", "black hole blue", "eclipse", [0, -.25, 1.3, 0], [], "4aa0ff 1a2a8a e0f0ff 02030a 040818 2a3a8a", seed=6)
space("violet-abyss", "Violet Abyss", "black hole purple", "warp", [0, .5, 1.2, 0], [], "e05aff 4a1a8a ffe0ff 05020c 0c0618 6a2a9a", seed=11, pro=True)
space("jove", "Jove", "planet gas jupiter orange", "monolith", [1, .44, 0, .8], [0, .4, 1, 0], "c88a5a f0c890 fff0d0 05060f 140c22 6a4ab0")
space("ringmaster", "Ringmaster", "planet rings gold", "orbit-ring", [1, .36, -.36, .7], [0, .9, 0, 0], "b89a6a f0dcb0 fff4dc 03050c 0c1220 3a5a8a", seed=4)
space("luna", "Luna", "moon craters grey", "rimlight", [1, .62, 0, .4], [1, .3, 0, .05], "8a8a90 c8c4bc ffffff 030409 0a0c14 30405a")
space("blue-marble", "Homeworld", "planet ocean earth blue", "title-card", [1, .42, 0, .7], [2, 2, 1, 0], "1a4a9a 3a7a4a bfe8ff 02040c 081028 3a6ad0")
space("ember-world", "Ember World", "planet lava fire", "embers", [1, .47, 0, .7], [3, 1, 0, 0], "2a1a18 ff5a1a ffd27a 080306 1a0808 8a2a2a")
space("frostbound", "Frostbound", "planet ice rings cyan", "chrome-title", [1, .33, .42, .7], [4, 1.4, 0, 0], "3a6a8a b8dcec f0fcff 02060c 081a28 2a7a9a", seed=8)
space("tidelock", "Tidelock", "planet gas teal pink", "double-exposure", [1, .56, 0, .8], [0, 2., 1, -.12], "1a6a7a e08aa0 ffe0e8 040814 10142c 4a5ab0", seed=12, pro=True)
space("pillars", "Pillars", "nebula clouds teal", "skyfall", [2, 0, 0, 0], [], "5a3020 d87a3a ffd8a0 0a1a30 1a3a4a 2a8a9a")
space("rose-nebula", "Rose Nebula", "nebula clouds pink", "god-rays", [2, 0, 0, 0], [], "3a1a3a c04a7a ffd0c0 100a24 2a1440 b04a90", seed=9)
space("stargazer", "Stargazer", "galaxy night person", "constellation", [3, 0, 0, 0], [], "2a2a4a 5a4a8a cfd8ff 03040f 1a1440 7a4ad0")
space("orbital-dawn", "Orbital Dawn", "planet sunrise blue", "anamorphic", [4, 0, 0, 0], [], "1a2a4a 3a5a7a ffd8a0 03040a 0a1020 4a9aff")
space("red-dawn", "Red Dawn", "planet sunrise red", "anamorphic", [4, 0, 0, 0], [], "3a1a14 8a4a3a ffc0a0 080308 180a10 ff5a4a", seed=6, pro=True)
space("dust-sea", "Dust Sea", "comet dunes desert pink", "meteor", [8, 0, 0, 0], [], "8a3a4a e08a5a cff4ff 060a20 2a1a4a c05a8a")
figure("drifter", "Drifter", "space astronaut planet blue", "hud", [4, 1, 0, .4], [0, 1.02, -.08, 4], "e6e6ea d8662a 7fd4ff 04050c 0a1024 3a7ad0", category="Space")


# --- Anime
def anime(id, name, tags, clock, a, colors, **more):
    wall(id, name, "Anime", "anime illustration " + tags, clock, "anime", a, [], colors, **more)


anime("cherry-hill", "Cherry Hill", "sakura tree pink blue day", "double-exposure", [0, 0, .7, 0], "3a7a3a ff9ac0 fff6d0 2a7ae0 a8e0ff ffffff")
anime("maple-dusk", "Maple Dusk", "tree autumn orange sunset", "long-shadow", [0, 1, .6, 0], "5a3a30 f0602a ffd890 4a3a8a ffa06a ffc0a0", seed=6)
anime("moonlit-tree", "Moonlit", "tree night blue moon", "constellation", [0, 2, .4, 0], "16303a 5a8ad8 fff0c8 0a1240 3a5ab0 6a86d8", seed=9)
anime("water-gate", "Water Gate", "torii sea sunset red", "mirror", [1, 1, 0, 0], "2a2230 d83a2a ffd08a 3a3a8a ff9a6a ffc8a0")
anime("night-gate", "Night Gate", "torii sea night blue", "mirror", [1, 2, 0, 0], "10142a b83a5a fff0c8 081040 3a4a9a 6a7ac8", seed=5, pro=True)
anime("crimson-ronin", "Crimson Ronin", "samurai red moon katana", "katana-light", [2, 0, .4, 0], "140a12 c02a2a e83a2a 2a0a14 8a1a20 a03030")
anime("pale-ronin", "Pale Ronin", "samurai moon katana blue", "katana-light", [2, 2, .3, 0], "0a1020 c8d8f0 7088b0 06102a 2a4a7a 4a6a9a", seed=8)
anime("sea-line", "Sea Line", "train sea summer blue", "blockbuster", [3, 0, 0, 0], "2a4a6a e85a4a fff4d0 1a7ad8 b0e8ff ffffff")
anime("evening-line", "Evening Line", "train sea sunset", "long-shadow", [3, 1, 0, 0], "3a2a4a e8604a ffd890 3a3a90 ff9a70 ffc0a0", seed=4, clockY=0.35)
anime("five-roofs", "Five Roofs", "pagoda blossom mountains", "title-card", [4, 1, .6, 0], "3a2a3a f07a8a ffd890 6a5ab0 ffc0a8 ffd8d0")
anime("winter-pagoda", "Winter Pagoda", "pagoda snow blue", "frost-line", [4, 2, .9, 0], "1a2a40 b8d0e8 ffe0a0 0a1840 5a80b8 a8c4e4", seed=7, pro=True)
anime("way-home", "The Way Home", "sunset wires person", "horizon-line", [5, 1, 0, 0], "2a2a4a 6a5a5a ffc070 3a3a90 ff8a5a ff9a80")
anime("sky-garden", "Sky Garden", "floating island clouds green", "skyfall", [6, 0, 0, 0], "8a6a5a 5ac06a ff7a5a 2a8ae8 c0f0ff ffffff")
anime("colossus", "Colossus", "robot mecha city night", "hud", [7, 2, 0, 0], "1a2238 5a7ab0 7ff0ff 0a0a2a 4a2a7a 7a4ab0")
anime("rooftop-wind", "Rooftop Wind", "person night moon rooftop", "constellation", [8, 2, 0, 0], "1c2440 8a7ab0 fff0c0 0a1240 3a4aa0 6a7ad0")


# --- Machines
def machine(id, name, tags, clock, a, b, colors, **more):
    wall(id, name, "Machines", "machine metal " + tags, clock, "machine", a, b, colors, **more)


machine("clockwork", "Clockwork", "gears brass steampunk", "blockbuster", [0, .25, 0, 0], [.02, 1.22, 1, .5], "c08a4a f0c070 ffb45a 120c08 2a1c12 c07a3a", light={"RIM": "ffb070"})
machine("turbofan", "Turbofan", "jet engine blue", "warp", [1, .42, -.05, 0], [-.12, 1.02, 0, .15], "7a8aa0 c8d4e4 6fd0ff 080c14 101826 3a6aa0")
machine("aperture", "Aperture", "camera lens purple", "anamorphic", [2, -.32, .08, 0], [-.12, 1.0, 1, 0], "2a2a30 b0b6c2 b070ff 0a0810 161222 6a4ab0")
machine("pixel-pal", "Pixel Pal", "robot cute teal", "hologram", [3, .25, .05, 1], [.02, 1.02, 0, 0], "e8e4da e0803a 7fe8ff 1a4a52 3a8a8a bfeae0")
machine("rusty", "Rusty", "robot old orange", "film-leader", [3, -.3, .05, 0], [.02, 1.02, 3, 1], "a86a3a 5a6a6a ffd05a 8a4a2a c0764a ffd09a", seed=5)
machine("nightbot", "Nightbot", "robot dark pink neon", "hud", [3, .35, .05, 2], [.02, 1.02, 2, .1], "2a2c38 6a6e80 ff5ab0 0a0812 1a1028 a03a90", seed=8)
machine("strider", "Strider", "mech desert walker", "monolith", [4, .55, .12, 0], [.1, 1.06, 3, .9], "7a7a56 8a8a80 ff5a3a b07a4a b0784a ffd08a")
machine("frost-strider", "Frost Strider", "mech snow walker blue", "frost-line", [4, -.6, .12, 0], [.1, 1.06, 3, .3], "a8b4c4 5a6a80 5ad0ff 5a7a9a 8aa8c4 eaf4ff", seed=6, pro=True, light={"KEY": "e0f0ff"})
machine("reactor", "Reactor", "energy teal rings", "arc-light", [5, 0, .12, 0], [.06, 1.05, 2, 0], "40506a a0b0c8 5affea 04100f 0a2226 2aa89a")
machine("fusion", "Fusion", "energy orange rings", "orbit-ring", [5, .8, .2, 0], [.06, 1.05, 2, .2], "5a4a40 c0a890 ff9a3a 100806 241410 c0602a", seed=7)
machine("armillary", "Armillary", "globe brass rings purple", "chrome-title", [6, .3, .15, 0], [.1, 1.02, 0, 0], "d09a4a f0d090 ffd27a 0c0a14 1e182e 7a5ab0")
machine("movement", "Movement", "watch gears silver", "rimlight", [8, .3, .12, 0], [-.08, 1.0, 0, 0], "b8bcc4 c89a4a 7fffd4 0a0f14 141e28 4a7a9a")
machine("midnight-movement", "Midnight Movement", "watch gears black gold", "title-card", [8, -.35, -.05, 0], [-.08, 1.0, 1, 0], "2a2a30 e0b050 ffd98a 08070a 14100c b0803a", seed=6, pro=True)
machine("ignition", "Ignition", "rocket engine fire", "embers", [9, .2, 0, 0], [.1, 1.08, 1, .25], "8a8f9a c07a3a ff9a3a 0a0a10 1a1420 7a4a6a")


# --- Grain
def shape(id, name, category, tags, clock, a, b, colors, **more):
    wall(id, name, category, tags, clock, "shape", a, b, colors, **more)


def grain(id, name, tags, clock, a, b, colors, **more):
    shape(id, name, "Grain", "grain texture abstract " + tags, clock, a, b, colors, finish="grain", **more)


grain("afterglow", "Afterglow", "orange spheres", "horizon-line", [0, .3, .1, .15], [.02, 1.15, 0, 0], "ff7a3a 8a1a4a ffffff 1a0a2a f08a5a d06a5a")
grain("knotted", "Knotted", "blue knot", "double-exposure", [1, .4, .7, .3], [-.06, 1.15, 1, 0], "6ab0ff 2a1a9a ffffff 0a0a2a 3a3a9a 5a7ad8")
grain("stillwater", "Stillwater", "ripple teal", "mirror", [2, 0, 0, .3], [-.2, 1, 1, 0], "1a8a90 031a2c ffffff 04202a 0c3a4a e8a87a")
grain("lotus", "Lotus", "flower pink", "title-card", [3, .2, -.75, .15], [-.06, 1.12, 0, 0], "ff9ab0 8a1a5a ffffff 3a1040 d8607a ffb08a")
grain("balance", "Balance", "stones sand", "monolith", [4, .3, .2, .05], [-.05, 1.05, 2, 0], "e8b080 7a3a2a ffffff c89a70 e8d0b0 d86a3a")
grain("silk", "Silk", "ribbon red", "long-shadow", [5, .5, .1, .35], [-.02, 1.08, 0, 0], "ff5a4a 5a0a3a ffffff 14060e 4a0e24 b03a3a")
grain("mercury", "Mercury", "blob violet", "chrome-title", [6, .4, .1, .6], [-.02, 1.15, 0, 0], "b08aff 1a1a8a ffffff 08061a 3a1a6a d05ab0", seed=5)
grain("the-thinker", "Quiet Mind", "head statue orange", "noir", [7, .5, 0, .1], [-.16, 1.22, 2, 0], "ffa05a 5a1a4a ffffff 0e1a2a 2a5a6a f0b05a")
grain("uptown", "Uptown", "city blocks sunset", "skyfall", [8, .65, 0, .05], [-.12, 1.1, 1, 0], "ffb05a 9a2a6a ffffff 1a0e3a c04a7a ffc08a", seed=6)
grain("heartbeat", "Heartbeat", "heart red love", "film-leader", [9, .35, .1, .3], [-.04, 1.25, 0, 0], "ff4a5a 6a0a3a ffffff 10040c 5a0e28 e05a5a")
grain("tumble-blocks", "Loose Blocks", "cubes green", "widescreen", [10, .3, .2, .1], [-.05, 1.1, 1, 0], "9ae06a 0a5a4a ffffff 04201c 1a6a5a f0e08a", seed=7)
grain("ammonite", "Ammonite", "shell fossil cream", "double-exposure", [11, .15, .1, .1], [-.04, .92, 0, 0], "f0c890 8a3a4a ffffff 10202a 3a5a6a e0a080")
grain("ink-drop", "Ink Drop", "blob black white", "eclipse", [6, 1.4, .4, .5], [-.02, 1.15, 2, 0], "e8e8ec 1a1a1e ffffff 2a2a2e a8a8ac e8e8ea", seed=9, pro=True)
grain("solstice", "Solstice", "ribbon gold blue", "god-rays", [5, -.4, .15, .2], [-.02, 1.08, 2, 0], "ffd05a c0401a ffffff 0a1a4a 2a4a8a ff9a4a", seed=4, pro=True)


# --- Dot Matrix
def dots(id, name, tags, clock, scene, a, b, colors, f=(72, 1.25, 1.0, 0), paper="050506", ink="f4f4f4", **more):
    more["light"] = {**more.get("light", {}), "PAPER": paper, "INK": ink}
    wall(id, name, "Dot Matrix", "dots mono black minimal " + tags, clock, scene, a, b, colors, finish="dots", F=list(f), **more)


MONO = "e8e8e8 8a8a8a 000000 000000 101010 2a2a2a"
dots("dot-mind", "Dot Mind", "head face", "led-wall", "shape", [7, .5, 0, .1], [-.16, 1.22, 0, 0], MONO)
dots("dot-heart", "Dot Heart", "heart red love", "led-wall", "shape", [9, .35, .1, .2], [-.04, 1.25, 0, 0], "ff2020 a00a0a 000000 000000 101010 2a2a2a")
dots("dot-moon", "Dot Moon", "moon space", "countdown-dots", "space", [1, .55, 0, 0], [1, .3, 0, .05], "8a8a8a c8c8c8 ffffff 000000 080808 101010", (84, 1.35, 1.2, 0))
dots("dot-world", "Dot World", "planet rings space", "orbit-ring", "space", [1, .33, -.36, 0], [0, .9, 0, 0], "9a9a9a f0f0f0 ffffff 000000 060606 101010", (84, 1.3, 1.1, 0))
dots("dot-knot", "Dot Knot", "knot", "hud", "shape", [1, .4, .7, .3], [-.06, 1.15, 0, 0], MONO)
dots("dot-shell", "Dot Shell", "shell spiral", "countdown-dots", "shape", [11, .15, .1, .1], [-.04, .92, 0, 0], MONO)
dots("dot-wave", "Dot Wave", "ripple water", "led-wall", "shape", [2, 0, 0, .2], [-.2, 1, 0, 0], "585858 060606 000000 000000 0a0a0a 161616", (66, .9, 1.7, 0))
dots("dot-bot", "Dot Bot", "robot", "led-wall", "machine", [3, .25, .05, 1], [.02, 1.02, 0, 0], "e8e8e8 a0a0a0 ff2020 000000 0c0c0c 202020", (84, 1.2, 1.1, 0))
dots("dot-guard", "Dot Guard", "hero mask", "widescreen", "helmet", [0, 1, 1, .28], [0, 0, 3, 0], "c8c8c8 e8e8e8 ff1a1a 000000 0a0a0a 303030", (84, 1.5, .9, 0))
dots("dot-gears", "Dot Gears", "gears machine", "countdown-dots", "machine", [0, .25, 0, 0], [.02, 1.22, 0, 0], "d0d0d0 e8e8e8 ff2020 000000 0a0a0a 1c1c1c", (90, 1.7, .9, 0), pro=True)
dots("dot-flower", "Dot Flower", "flower white", "led-wall", "shape", [3, .2, -.75, .1], [-.06, 1.12, 0, 0], "ffffff c0c0c0 000000 000000 0a0a0a 1c1c1c", (78, 2.2, .8, 0))
dots("paper-blob", "Paper Blob", "white light blob", "countdown-dots", "shape", [6, .4, .1, .4], [-.02, 1.15, 0, 0], MONO, (72, 1.25, 1.0, 0), paper="ececea", ink="121214")
dots("square-cubes", "Bit Blocks", "cubes square pixel", "hud", "shape", [10, .3, .2, .1], [-.05, 1.1, 0, 0], MONO, (62, 1.2, 1.1, 1), seed=7, pro=True)


# --- Half Glass
def pane(id, name, tags, clock, scene, a, b, colors, f=(.062, 0, 0, 0), **more):
    wall(id, name, "Half Glass", "glass reeded ribbed " + tags, clock, scene, a, b, colors, finish="glass", F=list(f), **more)


pane("half-jove", "Half Jove", "planet space orange", "split-glass", "space", [1, .45, 0, .7], [0, 1.4, 0, 0], "c86a4a f0b880 fff0d0 05060f 1a0c22 8a4ab0", seed=3)
pane("half-moon", "Half Moon", "moon night", "rimlight", "space", [1, .5, 0, .4], [1, .9, 0, 0], "8a8a90 c8c4bc ffffff 030409 0a1020 30508a", (.05, 0, 0, 0))
pane("half-tide", "Half Tide", "torii sea sunset", "split-glass", "anime", [1, 1, 0, 0], [], "2a2230 d83a2a ffd08a 3a3a8a ff9a6a ffc8a0", (.055, 1, -.1, 1))
pane("half-bloom", "Half Bloom", "sakura tree pink", "split-glass", "anime", [0, 0, .5, 0], [], "3a7a3a ff9ac0 fff6d0 2a7ae0 a8e0ff ffffff", (.06, 0, .02, 0), seed=5)
pane("half-knot", "Half Knot", "knot blue", "chrome-title", "shape", [1, .4, .7, .5], [-.06, 1.15, 0, 0], "8ac8ff 3a1ab0 ffffff 060a24 1a2a7a 5a6ae0", (.055, 0, 0, 1))
pane("half-silk", "Half Silk", "ribbon orange", "split-glass", "shape", [5, .5, .1, .4], [-.02, 1.08, 0, 0], "ff9a4a 9a1a5a ffffff 140a24 5a1e4a f0805a", (.07, 2, 0, 0))
pane("half-pal", "Half Pal", "robot teal", "hologram", "machine", [3, .25, .05, 1], [.02, 1.02, 0, 0], "e8e4da e0803a 7fe8ff 1a4a52 3a8a8a bfeae0", (.058, 0, 0, 0))
pane("half-magma", "Half Magma", "planet lava fire", "embers", "space", [1, .47, 0, .7], [3, 2, 0, 0], "2a1a18 ff5a1a ffd27a 080306 1a0808 8a2a2a", (.05, 2, 0, 1), seed=6)
pane("half-hero", "Half Hero", "hero mask blue", "split-glass", "helmet", [1, 2, 0, .3], [0, .3, 2, 0], "3a5a7a d0d8e4 8ae8ff 0a1626 1c3a5a 5a9ad8", (.055, 0, .0, 0))
pane("half-void", "Half Void", "black hole space", "eclipse", "space", [0, .2, 1.3, 0], [], "ff7a5a 8a1a4a ffe6d0 040208 0c0614 6a2a6a", (.05, 1, -.04, 1), seed=5)
pane("half-pagoda", "Half Pagoda", "pagoda pink", "god-rays", "anime", [4, 1, .5, 0], [], "3a2a3a f07a8a ffd890 6a5ab0 ffc0a8 ffd8d0", (.06, 0, .03, 1), seed=4, pro=True)
pane("half-shell", "Half Shell", "shell cream", "double-exposure", "shape", [11, .15, .1, .15], [-.04, .92, 0, 0], "f0d0a0 a04a5a ffffff 14202e 3a5a70 d8a088", (.065, 2, .04, 0), pro=True)


def finish(wall, folder):
    """Bloom, vignette and grain, then the two layers as WebP."""
    w, h = map(int, (folder / f"{wall['id']}.size").read_text().split())
    bg, fg = (np.fromfile(folder / f"{wall['id']}.{k}.raw", np.uint8).reshape(h, w, 4).astype(np.float32) / 255 for k in (0, 1))
    bg, colour, alpha = bg[..., :3], fg[..., :3], fg[..., 3:]
    kind = wall.get("finish")
    if kind != "dots":
        # Light spills from the brightest parts over both layers, as it would in a lens.
        small = (bg * (1 - alpha) + colour * alpha)[::4, ::4]
        hot = np.clip(small - 0.72, 0, 1) * 1.6
        spill = sum(gaussian_filter(hot, (s, s, 0)) for s in (w / 260, w / 90, w / 36)) / 3
        spill = np.dstack([zoom(spill[..., i], (h / spill.shape[0], w / spill.shape[1]), order=1) for i in range(3)]) * 0.75
        bg, colour = (1 - (1 - np.clip(x, 0, 1)) * (1 - np.clip(spill, 0, 1)) for x in (bg, colour))
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    shade = 1 - 0.22 * np.clip(((x / w - .5) ** 2 * 1.5 + (y / h - .5) ** 2 * 1.9) * 1.6, 0, 1) ** 1.3
    r = np.random.default_rng(wall["seed"])
    noise = r.normal(0, 1, (h, w)).astype(np.float32)
    if kind == "grain":
        # Coarser and strongest in the mid tones, like pushed film.
        noise = gaussian_filter(noise, 0.75) * 2.2
        amount = 0.085
    else:
        amount = 0 if kind == "dots" else 0.007
    out = DEMO / wall["id"]
    out.mkdir(parents=True, exist_ok=True)

    def u8(a):
        return (np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8)

    def graded(c):
        c = c * shade[..., None]
        mid = 0.35 + 2.6 * (g := np.clip(c.mean(-1, keepdims=True), 0, 1)) * (1 - g)
        return c + noise[..., None] * amount * (mid if kind == "grain" else 1)

    quality = 62 if kind == "grain" else 82
    Image.fromarray(u8(graded(bg))).save(out / "background.webp", quality=quality, method=5)
    colour = np.where(alpha > 0, graded(colour), 0)
    Image.fromarray(np.dstack([u8(colour), u8(alpha[..., 0])])).save(out / "subject.webp", quality=quality, method=5)


def clock_height(id, layout):
    """The highest place for the clock where the subject covers a good piece of it, but not too much."""
    alpha = np.asarray(Image.open(DEMO / id / "subject.webp").convert("RGBA").resize((180, 390), Image.BOX))[..., 3] / 255
    box = next(e["box"] for e in layout["elements"] if e["part"] == "TIME")
    # The digits, in screen heights, around the clock's centre.
    up = (layout["anchor"] - box[1]) * 0.88 * 1296 / 2808
    down = (box[1] + box[3] - layout["anchor"]) * 0.88 * 1296 / 2808
    best = None
    for step in range(41):
        y = 0.2 + step * 0.005
        covered = alpha[int((y - up) * 390):int((y + down) * 390), 11:169].mean()
        miss = abs(covered - 0.13) + abs(y - 0.25) * 0.12
        if best is None or miss < best[0]:
            best = (miss, y)
    return round(best[1], 3)


def write_catalog():
    clock = DEMO.parent / "clock"
    layouts = json.loads((clock / "layouts.json").read_text())
    used = {s["id"]: layouts[s["layout"]] for s in json.loads((clock / "styles.json").read_text())}
    path = DEMO / "catalog.json"
    mine = {w["id"] for w in WALLS}
    kept = [w for w in json.loads(path.read_text()) if w["id"] not in mine]
    new = [dict(id=w["id"], name=w["name"], category=w["category"], tags=w["tags"], isPro=w.get("pro", False),
                clockY=w.get("clockY") or clock_height(w["id"], used[w["clockStyle"]]), clockStyle=w["clockStyle"]) for w in WALLS
           if (DEMO / w["id"] / "subject.webp").exists()]
    # The newest categories come first on Home.
    path.write_text("[\n" + ",\n".join("  " + json.dumps(w, ensure_ascii=False) for w in new + kept) + "\n]\n")


def main(ids):
    assert len({w["id"] for w in WALLS}) == len(WALLS), "two wallpapers share an id"
    walls = [w for w in WALLS if not ids or w["id"] in ids]
    with tempfile.TemporaryDirectory() as folder, ThreadPoolExecutor(2) as pool:
        folder = Path(folder)
        (folder / "walls.json").write_text(json.dumps(walls))
        render = subprocess.Popen(["node", HERE / "render.js", folder / "walls.json", folder, "1", "2"], stdout=subprocess.PIPE, text=True)
        by_id, jobs = {w["id"]: w for w in walls}, []

        def save(wall):
            finish(wall, folder)
            for f in folder.glob(f"{wall['id']}.*"):
                f.unlink()

        for line in render.stdout:
            print(line.strip(), flush=True)
            jobs.append(pool.submit(save, by_id[line.split()[0]]))
        for job in jobs:
            job.result()
        if render.wait():
            sys.exit("rendering failed")


if __name__ == "__main__":
    if sys.argv[1:] != ["--catalog"]:
        main(sys.argv[1:])
    write_catalog()
