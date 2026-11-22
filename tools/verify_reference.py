#!/usr/bin/env python3
"""Compare the shipped gameplay catalog and audio against a Max Injury 2 reference IPA."""

import argparse
import json
import math
import re
from pathlib import Path
from xml.etree import ElementTree
from zipfile import ZipFile


GAME = Path(__file__).resolve().parents[1] / "assets" / "game"
BUNDLE = "Payload/maxinjury2.app/"


def xml(ipa, name):
    text = ipa.read(BUNDLE + name).decode("utf-8-sig")
    text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
    # The game's own XML reader also accepts unquoted numeric attributes.
    text = re.sub(r"""(=\s*)([^\s"'<>/=]+)""", r'\1"\2"', text)
    return ElementTree.fromstring(text)


def check(match, what):
    if not match:
        raise ValueError(f"Reference mismatch: {what}")


def vector(element):
    return [float(element.attrib[axis].rstrip("fF")) for axis in "xyz"]


def verify(ipa):
    data = json.loads((GAME / "levels.json").read_bytes())
    levels = iter(data["levels"])
    placements = 0
    for mode in ("tutorial", "challenge", "fun"):
        for meta in xml(ipa, mode + "_level_infos.xml").findall("level"):
            name = meta.attrib["name"]
            level = next(levels, {})
            check((level.get("mode"), level.get("name")) == (mode, name), name)
            original = xml(ipa, name)
            scene = original.find("scene")
            fields = {
                "gravity": float(scene.attrib["gravity"]),
                "swipes": int(scene.attrib["numswipes"]),
                "firstPower": scene.get("isfirstswipepower") == "1",
                "automaticFire": scene.get("autofireon") == "1",
                "minimum": int(meta.get("minscore", 0)),
                "silver": int(meta.get("silverscore", 0)),
                "gold": int(meta.get("goldscore", 0)),
                "eye": vector(scene.find("eye")),
                "look": vector(scene.find("lookat")),
            }
            for key, value in fields.items():
                check(level[key] == value, f"{name} {key}")
            objects = original.findall("group")
            check(len(objects) == len(level["objects"]), f"{name} object count")
            for group, obj in zip(objects, level["objects"]):
                matrix = [v for i in range(4) for v in vector(group.find(f"trans/v{i}"))]
                check(obj["kind"] == group.attrib["name"] and obj["transform"] == matrix, f"{name} {obj['kind']}")
            placements += len(objects)
    check(next(levels, None) is None, "extra bundled levels")

    ragdoll = xml(ipa, "ragdoll_max.xml")
    check(ragdoll.get("blockcount") == "15" and ragdoll.get("jointcount") == "14", "ragdoll layout")
    for name, value in ragdoll.find("ragdoll").attrib.items():
        check(data["doll"].get(name) == float(value.rstrip("fF")), f"ragdoll {name}")
    for name, group in data["groups"].items():
        if not name.startswith("stairs"):
            continue
        stairs = xml(ipa, name + ".xml").find("stair")
        check(len(group["shapes"]) == int(stairs.attrib["numSteps"]), name)
        size = [float(stairs.attrib["step" + a]) for a in ("Width", "Height", "Depth")]
        rise = float(stairs.attrib["nextStepUp"])
        run = float(stairs.attrib["nextStepAcross"]) * (1 if stairs.get("flip") == "1" else -1)
        for i, shape in enumerate(group["shapes"]):
            pos = shape["local"][9:]
            expected = [0, i * rise, i * run]
            check(shape["size"] == size and all(math.isclose(a, b, abs_tol=1e-5) for a, b in zip(pos, expected)),
                  f"{name} tread {i}")

    sounds = {p[len(BUNDLE):] for p in ipa.namelist() if p.startswith(BUNDLE) and p.endswith(".wav")}
    check(sounds == {p.name for p in GAME.glob("*.wav")}, "WAV inventory")
    keys = (GAME / "audio.txt").read_text().splitlines()
    check(len(keys) == len(sounds) and {k + ".wav" for k in keys} == sounds, "audio preload list")
    for name in sounds:
        check((GAME / name).read_bytes() == ipa.read(BUNDLE + name), name)
    print(f"{len(data['levels'])} levels, {placements} placements, ragdoll measurements, stair colliders, "
          f"and {len(sounds)} byte-identical WAVs match the IPA.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("ipa", type=Path)
    args = parser.parse_args()
    with ZipFile(args.ipa) as reference:
        verify(reference)
