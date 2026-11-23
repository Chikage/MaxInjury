#!/usr/bin/env python3
"""Compare courses, visual effects, glass meshes and audio against a Max Injury 2 reference IPA."""

import argparse
import json
import math
import re
import struct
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


def verify_glass(ipa, group):
    glass = xml(ipa, "glass.xml")
    renders = glass.findall("ablock/render")[1:]
    geoms = glass.findall("ablock/anim/geom")
    check(len(renders) == 5, "five glass shards")
    for i, render in enumerate(renders):
        name = render.attrib["meshname"]
        check(name == "fx_glass" + chr(ord("A") + i) and render.get("texturename") == group["texture"], name)
        check(vector(geoms[i].find("rotxyz/v1")) == group["shapes"][i]["local"][9:], name + " pivot")

        # POD 2.0 tagged blocks. The glass meshes interleave position, normal and UVW.
        pod = ipa.read(BUNDLE + name + ".pod")
        fields, path, offset = {}, [], 0
        while offset < len(pod):
            tag, size = struct.unpack_from("<II", pod, offset)
            offset += 8
            if tag & 0x80000000:
                check(path.pop() == (tag & 0x7fffffff), name + " POD block")
            else:
                path.append(tag)
                if path[:2] == [1001, 2012] and size:
                    fields[tuple(path[2:])] = pod[offset:offset + size]
            offset += size
        count, = struct.unpack("<I", fields[6000,])
        indices = fields[6003, 9003]
        packed = fields[6014,]
        expected = bytearray(struct.pack("<4sII", b"MIM1", count, len(indices) // 2))
        for vertex in range(count):
            for attribute, length in ((6006, 12), (6007, 12), (6010, 8)):
                stride, = struct.unpack("<I", fields[attribute, 9002])
                start, = struct.unpack("<I", fields[attribute, 9003])
                start += vertex * stride
                expected.extend(packed[start:start + length])
        expected.extend(indices)
        check((GAME / (name + ".mesh")).read_bytes() == expected, name + " geometry, UVs and indices")


def verify_effects(ipa, props):
    effects = json.loads((GAME / "effects.json").read_bytes())
    names = {p[len(BUNDLE):-4] for p in ipa.namelist() if p.startswith(BUNDLE) and p.endswith(".xml")}
    for key, prefix in (("sprites", "sprite_"), ("streams", "particle_")):
        check(set(effects[key]) == {n for n in names if n.startswith(prefix)}, key + " inventory")
    for name, sprite in effects["sprites"].items():
        ref = xml(ipa, name + ".xml")
        check(sprite.get("alignmentAxis", 0) == int(ref.get("alignmentaxis", "0")), name + " image axis")
        check(sprite["texture"] == ref.get("texture") and (GAME / (sprite["texture"] + ".png")).is_file(),
              name + " texture")
    for name, stream in effects["streams"].items():
        ref = xml(ipa, name + ".xml")
        check(stream.get("aligned", False) == (ref.get("alignmenttype") == "1"), name + " alignment")
        check(stream["attach"] == (ref.get("attachtoemitter") == "1"), name + " attachment")
        check(all(stream[k] == float(ref.get(k, "1")) for k in ("life", "rate", "total")), name + " timing")
        check(stream["sprite"] == ref.find("sprite").get("name"), name + " sprite")
    mounts = {}
    for name in set(props) | {n for n in names if n.startswith("emitter_")}:
        if name not in names:
            continue
        emitters = xml(ipa, name + ".xml").findall("emitter")
        if emitters:
            mounts[name] = [[s.get("name") for s in e.findall("particle_streams/particle_stream")] for e in emitters]
    check({n: [m["streams"] for m in group] for n, group in effects["emitters"].items()} == mounts,
          "emitter groups and mounted streams")
    return len(effects["streams"]), len(effects["sprites"]), len(mounts)


def verify(ipa):
    data = json.loads((GAME / "levels.json").read_bytes())
    levels = iter(data["levels"])
    placements = slope_levels = slope_points = 0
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
                "introEye": vector(scene.find("eyeintro")),
            }
            for key, value in fields.items():
                check(level[key] == value, f"{name} {key}")
            points = [vector(pt) for pt in original.findall("slope/pt")]
            check(level.get("slope", []) == points, f"{name} slope control points")
            slope_levels += bool(points)
            slope_points += len(points)
            objects = original.findall("group")
            check(len(objects) == len(level["objects"]), f"{name} object count")
            for group, obj in zip(objects, level["objects"]):
                matrix = [v for i in range(4) for v in vector(group.find(f"trans/v{i}"))]
                check(obj["kind"] == group.attrib["name"] and obj["transform"] == matrix, f"{name} {obj['kind']}")
            placements += len(objects)
    check(next(levels, None) is None, "extra bundled levels")
    verify_glass(ipa, data["groups"]["glass"])
    streams, sprites, emitters = verify_effects(ipa, data["groups"])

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
    print(f"{len(data['levels'])} levels and intro cameras, {placements} placements, "
          f"{slope_points} slope points in {slope_levels} courses, ragdoll measurements, stair colliders, five glass shards, "
          f"{streams} particle streams, {sprites} sprite sheets, {emitters} emitter groups and "
          f"{len(sounds)} byte-identical WAVs match the IPA.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("ipa", type=Path)
    args = parser.parse_args()
    with ZipFile(args.ipa) as reference:
        verify(reference)
