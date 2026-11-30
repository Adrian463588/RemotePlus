#!/usr/bin/env python3
"""
RemotePlus Unified IR Database Builder (Sprint 06)

Recursively scans license-audited open-source IR repositories, normalizes categories,
brands, aliases, and remote models, validates 100% of signals through the compiled
Rust `ir-core` (`validate_catalog`) engine, deduplicates by normalized payload
fingerprint, builds a compact indexed SQLite database (`unified_ir_catalog.db.gz`),
and emits complete audit reports under `output/sprint-06/`.
"""

from __future__ import annotations

import argparse
import base64
import csv
import gzip
import hashlib
import json
import os
import re
import sqlite3
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:
    yaml = None


# ---------------------------------------------------------------------------
# Audited Source Registry (License & Provenance)
# ---------------------------------------------------------------------------

ELIGIBLE_SOURCES = [
    {
        "repo_key": "flipperdevices_irdb",
        "dir_name": "flipperdevices_IRDB",
        "repo_name": "flipperdevices/IRDB",
        "repo_url": "https://github.com/flipperdevices/IRDB",
        "license_spdx": "MIT",
        "priority": 1,
        "attribution": "Flipper Devices official maintained IR database (MIT License).",
    },
    {
        "repo_key": "lucaslhm_flipper_irdb",
        "dir_name": "Lucaslhm_Flipper-IRDB",
        "repo_name": "Lucaslhm/Flipper-IRDB",
        "repo_url": "https://github.com/Lucaslhm/Flipper-IRDB",
        "license_spdx": "CC0-1.0",
        "priority": 2,
        "attribution": "Community Flipper-IRDB curated infrared collection (CC0-1.0).",
    },
    {
        "repo_key": "natrinicle_remote_codes",
        "dir_name": "Natrinicle_remote_codes",
        "repo_name": "Natrinicle/remote_codes",
        "repo_url": "https://github.com/Natrinicle/remote_codes",
        "license_spdx": "CC0-1.0",
        "priority": 3,
        "attribution": "Natrinicle verified infrared device dumps (CC0-1.0).",
    },
    {
        "repo_key": "uberguidoz_flipper_infrared",
        "dir_name": "UberGuidoZ_Flipper_Infrared",
        "repo_name": "UberGuidoZ/Flipper",
        "repo_url": "https://github.com/UberGuidoZ/Flipper",
        "license_spdx": "GPL-3.0-or-later",
        "priority": 4,
        "attribution": "UberGuidoZ Flipper curated Infrared captures (GPL-3.0).",
    },
    {
        "repo_key": "jfletchernsi_flipper_irdb",
        "dir_name": "jfletchernsi_flipper-irdb",
        "repo_name": "jfletchernsi/flipper-irdb",
        "repo_url": "https://github.com/jfletchernsi/flipper-irdb",
        "license_spdx": "CC0-1.0",
        "priority": 5,
        "attribution": "Forked community Flipper IRDB additions (CC0-1.0).",
    },
    {
        "repo_key": "uberguidoz_flipper_irdb",
        "dir_name": "UberGuidoZ_Flipper-IRDB",
        "repo_name": "UberGuidoZ/Flipper-IRDB",
        "repo_url": "https://github.com/UberGuidoZ/Flipper-IRDB",
        "license_spdx": "CC0-1.0",
        "priority": 6,
        "attribution": "UberGuidoZ Flipper-IRDB fork delta additions (CC0-1.0).",
    },
    {
        "repo_key": "smarthomehub_smartir",
        "dir_name": "smartHomeHub_SmartIR",
        "repo_name": "smartHomeHub/SmartIR",
        "repo_url": "https://github.com/smartHomeHub/SmartIR",
        "license_spdx": "MIT",
        "priority": 7,
        "attribution": "SmartIR community climate, fan, media player, and light codes (MIT).",
    },
    {
        "repo_key": "tonyperkins_smartir",
        "dir_name": "tonyperkins_smartir",
        "repo_name": "tonyperkins/smartir",
        "repo_url": "https://github.com/tonyperkins/smartir",
        "license_spdx": "MIT",
        "priority": 8,
        "attribution": "tonyperkins/smartir fork extended IR JSON codes (MIT).",
    },
    {
        "repo_key": "ianchi_remotecodes",
        "dir_name": "ianchi_remotecodes",
        "repo_name": "ianchi/remotecodes",
        "repo_url": "https://github.com/ianchi/remotecodes",
        "license_spdx": "MIT",
        "priority": 9,
        "attribution": "ianchi/remotecodes normalized YAML IR schema (MIT).",
    },
    {
        "repo_key": "bengtmartensson_girrlib",
        "dir_name": "bengtmartensson_GirrLib",
        "repo_name": "bengtmartensson/GirrLib",
        "repo_url": "https://github.com/bengtmartensson/GirrLib",
        "license_spdx": "CC0-1.0",
        "priority": 10,
        "attribution": "GirrLib IrScrutinizer General IR Remote captures (CC0-1.0).",
    },
]

REFERENCE_REPOS = [
    {
        "repo_name": "crankyoldgit/IRremoteESP8266",
        "repo_url": "https://github.com/crankyoldgit/IRremoteESP8266",
        "license_spdx": "LGPL-2.1",
        "role": "Clean-room stateful AC protocol timings, checksum, and bit-layout reference (Rust `ac_protocols.rs`).",
    },
    {
        "repo_name": "rdevz-ph/IR-Remote",
        "repo_url": "https://github.com/rdevz-ph/IR-Remote",
        "license_spdx": "MIT",
        "role": "Android ConsumerIrManager encoder reference (Rust engine owns encoding in RemotePlus).",
    },
    {
        "repo_name": "remote-ledger/SwiftRemote",
        "repo_url": "https://github.com/remote-ledger/SwiftRemote",
        "license_spdx": "GPL-3.0-or-later",
        "role": "Architecture & IR importer reference only (test/fixtures/ledger_api excluded for unverified upstream SQL dump mix).",
    },
]

EXCLUDED_SOURCES_REGISTRY = [
    ("0xMartin/IRShark", "PolyForm-Noncommercial-1.0.0", "GPL-3.0-or-later incompatible (noncommercial clause)."),
    ("probonopd/irdb", "Custom-Restricted", "Non-free custom conditions #1 (mandatory notification) & #3 (hardware unit cap) incompatible with GPL-3.0."),
    ("probonopd/lirc-remotes", "NO_TOP_LICENSE_FILE", "No repository-level license declaring redistribution grant."),
    ("albertnis/stateful-ir-codes", "NO_LICENSE_FILE", "No license file present in repository."),
    ("openinfrared/database", "GPL-2.0-only-ambiguous", "README states 'GPLv2' without 'or any later version' + Windows reserved path Other/rca/aux.json."),
    ("remote-ledger/SwiftRemote/test/fixtures/ledger_api", "Unverified-Mixed-Dump", "Derived from legacy irblaster.sqlite dump without per-record open license audit."),
    ("remote-ledger.github.io/app/v1/", "HTTP-404", "Published static JSON endpoint unavailable (404 Not Found)."),
    ("hifi-remote.com/forums/", "HTTP-403", "Anti-bot / access restriction blocking automated retrieval."),
    ("irdb.tih.tw / irdb.globalcache.com / remotecentral.com", "Proprietary / Unlicensed", "Commercial ToS or missing permissive/copyleft open distribution license."),
]

# Core DeviceCategory definitions synced with Kotlin `DeviceCategory`
CATEGORIES_META = {
    "MI_TV_BOX": ("Mi TV / Mi Box", "Mi TV / Mi Box", 1, 1),
    "TV": ("Television", "Televisi", 1, 2),
    "AC": ("Air Conditioner", "AC / Pendingin Udara", 1, 3),
    "SET_TOP_BOX": ("Set-top Box", "Set-top Box / Receiver", 1, 4),
    "FAN": ("Electric Fan", "Kipas Angin", 1, 5),
    "SMART_BOX": ("Smart Box", "Smart TV Box", 1, 6),
    "AV_RECEIVER": ("A/V Receiver", "AV Receiver", 1, 7),
    "DVD_BLURAY": ("DVD / Blu-ray", "Pemutar DVD / Blu-ray", 1, 8),
    "PROJECTOR": ("Projector", "Proyektor", 1, 9),
    "CHINESE_SATELLITE_TV": ("Satellite TV", "TV Satelit", 1, 10),
    "CAMERA": ("Camera", "Kamera", 1, 11),
    "SOUNDBAR": ("Soundbar", "Soundbar", 1, 12),
    "HOME_THEATER": ("Home Theater", "Home Theater", 1, 13),
    "HDMI_SWITCH": ("HDMI Switch", "HDMI Switch / KVM", 1, 14),
    "LIGHTING": ("Lighting", "Lampu", 1, 15),
    "AIR_PURIFIER": ("Air Purifier", "Pemurni Udara", 1, 16),
    "WATER_HEATER": ("Heater / Water Heater", "Pemanas / Water Heater", 1, 17),
    # Dynamic extended categories preserved from community repositories
    "EXT_VACUUM": ("Robot Vacuum", "Penyedot Debu Robot", 0, 18),
    "EXT_HUMIDIFIER": ("Humidifier", "Pelembap Udara", 0, 19),
    "EXT_FIREPLACE": ("Fireplace", "Perapian Elektronik", 0, 20),
    "EXT_SPEAKER": ("Speakers / Audio", "Speaker / Sistem Audio", 0, 21),
    "EXT_MONITOR": ("Monitor / Display", "Monitor / Layar Digital", 0, 22),
    "EXT_VCR": ("VCR / Legacy Tape", "VCR / Pemutar Kaset", 0, 23),
    "EXT_GAME_CONSOLE": ("Game Console", "Konsol Game", 0, 24),
    "EXT_CAR_AUDIO": ("Car Multimedia", "Audio & Head Unit Mobil", 0, 25),
    "CUSTOM": ("Other & Misc IR", "Perangkat IR Lainnya", 1, 26),
}

MANUAL_PROTOCOL_IDS = {
    "NEC": 0,
    "NECext": 1,
    "Samsung32": 2,
    "SIRC": 3,
    "SIRC15": 4,
    "SIRC20": 5,
    "RC5": 6,
    "RC6": 7,
    "JVC": 8,
    "NEC42": 10,
    "NEC42ext": 11,
    "RC5X": 12,
    "RCA": 13,
    "Pioneer": 14,
}

BRAND_CANONICAL_MAP = {
    "lg": "LG",
    "lg electronics": "LG",
    "goldstar": "LG",
    "samsung": "Samsung",
    "samsung electronics": "Samsung",
    "sony": "Sony",
    "panasonic": "Panasonic",
    "matsushita": "Panasonic",
    "daikin": "Daikin",
    "gree": "Gree",
    "midea": "Midea",
    "toshiba": "Toshiba",
    "sharp": "Sharp",
    "philips": "Philips",
    "hisense": "Hisense",
    "tcl": "TCL",
    "xiaomi": "Xiaomi",
    "mi": "Xiaomi",
    "redmi": "Xiaomi",
    "mitsubishi": "Mitsubishi",
    "mitsubishi electric": "Mitsubishi",
    "mitsubishi heavy": "Mitsubishi",
    "fujitsu": "Fujitsu",
    "fujitsu general": "Fujitsu",
    "haier": "Haier",
    "kelvinator": "Kelvinator",
    "carrier": "Carrier",
    "york": "York",
    "electrolux": "Electrolux",
    "hitachi": "Hitachi",
    "pioneer": "Pioneer",
    "denon": "Denon",
    "yamaha": "Yamaha",
    "onkyo": "Onkyo",
    "marantz": "Marantz",
    "bose": "Bose",
    "jbl": "JBL",
    "vizio": "Vizio",
    "roku": "Roku",
    "apple": "Apple",
    "epson": "Epson",
    "benq": "BenQ",
    "optoma": "Optoma",
    "canon": "Canon",
    "nikon": "Nikon",
    "fujifilm": "Fujifilm",
    "olympus": "Olympus",
    "dyson": "Dyson",
    "honeywell": "Honeywell",
    "kdk": "KDK",
    "sanyo": "Sanyo",
    "polytron": "Polytron",
    "changhong": "Changhong",
    "coocaa": "Coocaa",
    "aqua": "Aqua",
    "jvc": "JVC",
    "insignia": "Insignia",
    "element": "Element",
    "sceptre": "Sceptre",
    "westinghouse": "Westinghouse",
    "rca": "RCA",
    "magnavox": "Magnavox",
    "motorola": "Motorola",
    "cisco": "Cisco",
    "humax": "Humax",
    "harmankardon": "Harman Kardon",
    "harman kardon": "Harman Kardon",
    "harman-kardon": "Harman Kardon",
    "sonos": "Sonos",
    "polk": "Polk Audio",
    "klipsch": "Klipsch",
    "kaysun": "Midea",
    "aux": "AUX",
    "chigo": "Chigo",
    "olympia splendid": "Olimpia Splendid",
    "olimpia splendid": "Olimpia Splendid",
    "airwell": "Airwell",
    "trane": "Trane",
}

BRAND_ALIASES = {
    "LG": "LG Electronics, GoldStar, ThinQ, Dual Inverter",
    "Xiaomi": "Mi, Mi TV, Mi Box, Redmi",
    "Mitsubishi": "Mitsubishi Electric, Mitsubishi Heavy",
    "Midea": "Kaysun, Coolix, Comfee, Inventor",
    "Panasonic": "Viera, Matsushita, National",
    "Sony": "Bravia, SIRC",
    "Samsung": "SmartTV, Samsung32",
    "TCL": "Thomson, iFFALCON",
    "Philips": "Magnavox, Ambilight",
    "Gree": "Tosot, Sinclair, Kelvinator",
    "Haier": "Aqua, GE Appliances",
    "Fujitsu": "OGeneral, General, Airstage",
    "Toshiba": "Carrier Toshiba, Regza",
}

# Precomputed byte tokens -> (canonical_brand, norm_name)
GENERIC_FOLDER_NAMES = {
    "", "unknown", "generic", "other", "others", "misc", "miscellaneous",
    "universal", "unclassified", "noname", "no_name",
}

MAX_SIGNALS_PER_PROFILE = 256


@dataclass
class ValidatedSignal:
    button_name: str
    canonical_action: str
    carrier_hz: int
    timings_us: tuple[int, ...]
    manual_protocol_id: int | None = None
    addr_val: int | None = None
    cmd_val: int | None = None
    protocol_label: str = "Raw"


@dataclass
class ParsedProfileCandidate:
    profile_key: str
    category_key: str
    subcategory: str
    brand_name: str
    model_name: str
    repo_key: str
    source_path: str
    source_sha256: str
    license_spdx: str
    encoding_type: str
    raw_signals: list[dict[str, Any]] = field(default_factory=list)


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def git_commit_sha(repo_dir: Path) -> str:
    try:
        res = subprocess.run(
            ["git", "-C", str(repo_dir), "rev-parse", "HEAD"],
            capture_output=True,
            text=True,
            timeout=5,
            check=True,
        )
        return res.stdout.strip()
    except Exception:
        return "unknown"


def normalize_brand(raw_brand: str, model_hint: str = "") -> tuple[str, str]:
    cleaned = raw_brand.replace("_", " ").replace("-", " ").strip()
    cleaned = re.sub(r"\s+", " ", cleaned)
    low = cleaned.lower()
    if (low in GENERIC_FOLDER_NAMES or len(cleaned) <= 1 or low in {"csv", "pronto", "ir_plus", "ir plus"}) and model_hint:
        first_tok = re.split(r"[\s_\-]+", model_hint.strip())[0]
        if first_tok and first_tok.lower() not in GENERIC_FOLDER_NAMES and len(first_tok) >= 2:
            cleaned = first_tok
            low = cleaned.lower()
    if low in BRAND_CANONICAL_MAP:
        canonical = BRAND_CANONICAL_MAP[low]
    elif not cleaned or low in GENERIC_FOLDER_NAMES:
        canonical = "Generic"
    else:
        canonical = " ".join(
            w.upper() if (len(w) <= 3 and w.isalpha() and w.isupper()) or w.upper() in {"TV", "DVD", "HD", "AV", "JBL", "TCL", "RCA", "LED"}
            else w.capitalize()
            for w in cleaned.split(" ")
        )
    norm = re.sub(r"[^a-z0-9]", "", canonical.lower())
    return canonical, norm or "generic"


def clean_model_name(raw_model: str, brand_name: str) -> str:
    name = os.path.splitext(raw_model)[0]
    name = name.replace("_", " ").strip()
    name = re.sub(r"\s+", " ", name)
    brand_low = brand_name.lower()
    if name.lower().startswith(brand_low + " ") and len(name) > len(brand_name) + 2:
        name = name[len(brand_name) :].strip(" -_")
    elif name.lower().startswith(brand_low + "-") and len(name) > len(brand_name) + 2:
        name = name[len(brand_name) + 1 :].strip(" -_")
    return name or brand_name


def map_directory_to_category(rel_parts: tuple[str, ...], brand: str, model: str) -> tuple[str, str]:
    top = rel_parts[0] if rel_parts else ""
    if top == "_Converted_" and len(rel_parts) > 2:
        for part in rel_parts[1:4]:
            if part.lower() not in {"other", "all", "ir", "pronto", "csv", "ir_plus"} and len(part) > 1:
                top = part
                break
    low = top.lower()
    model_low = (brand + " " + model + " " + "/".join(rel_parts)).lower()
    if any(tok in model_low for tok in ("mi tv", "mibox", "mi box", "mi stick", "xiaomi tv", "xiaomi_mi")):
        if low in {"tvs", "streaming_devices", "box", "_converted_"}:
            return "MI_TV_BOX", top
    mapping = {
        "tvs": "TV",
        "tv": "TV",
        "universal_tv_remotes": "TV",
        "acs": "AC",
        "climate": "AC",
        "cable_boxes": "SET_TOP_BOX",
        "dvb-t": "SET_TOP_BOX",
        "tv_tuner": "SET_TOP_BOX",
        "box": "SET_TOP_BOX",
        "fans": "FAN",
        "fan": "FAN",
        "streaming_devices": "SMART_BOX",
        "media_player": "TV",
        "audio_and_video_receivers": "AV_RECEIVER",
        "a_v_receiver": "AV_RECEIVER",
        "av_receiver": "AV_RECEIVER",
        "dvd_players": "DVD_BLURAY",
        "blu-ray": "DVD_BLURAY",
        "dvd": "DVD_BLURAY",
        "cd_players": "DVD_BLURAY",
        "laserdisc": "DVD_BLURAY",
        "minidisc": "DVD_BLURAY",
        "projectors": "PROJECTOR",
        "projector": "PROJECTOR",
        "cameras": "CAMERA",
        "camera": "CAMERA",
        "soundbars": "SOUNDBAR",
        "soundbar": "SOUNDBAR",
        "speakers": "EXT_SPEAKER",
        "home_theater": "HOME_THEATER",
        "switchers": "HDMI_SWITCH",
        "converters": "HDMI_SWITCH",
        "kvm": "HDMI_SWITCH",
        "led_lighting": "LIGHTING",
        "light": "LIGHTING",
        "air_purifiers": "AIR_PURIFIER",
        "heaters": "WATER_HEATER",
        "fireplaces": "EXT_FIREPLACE",
        "humidifiers": "EXT_HUMIDIFIER",
        "vacuum_cleaners": "EXT_VACUUM",
        "dust_collectors": "EXT_VACUUM",
        "window_cleaners": "EXT_VACUUM",
        "monitors": "EXT_MONITOR",
        "digital_signs": "EXT_MONITOR",
        "whiteboards": "EXT_MONITOR",
        "touchscreen_displays": "EXT_MONITOR",
        "vcr": "EXT_VCR",
        "consoles": "EXT_GAME_CONSOLE",
        "car_multimedia": "EXT_CAR_AUDIO",
        "head_units": "EXT_CAR_AUDIO",
        "satellite": "CHINESE_SATELLITE_TV",
    }
    cat = mapping.get(low, "CUSTOM")
    # Smart Home-Theater & Satellite refinement
    if any(k in model_low for k in ("home_theater", "home theater", "home cinema", "btd2180", "ht-xt", "bdv-", "hts-")):
        cat = "HOME_THEATER"
    if cat == "SET_TOP_BOX" and any(k in model_low for k in ("sat", "dvb-s", "freesat", "openbox", "skybox", "fransat", "dreambox", "vu+")):
        cat = "CHINESE_SATELLITE_TV"
    if low == "media_player":
        if any(k in model_low for k in ("receiver", "avr", "denon", "onkyo", "yamaha", "marantz", "pioneer")):
            cat = "AV_RECEIVER"
        elif any(k in model_low for k in ("soundbar", "sonos", "bose")):
            cat = "SOUNDBAR"
        elif any(k in model_low for k in ("roku", "apple tv", "shield", "fire", "mi box", "chromecast")):
            cat = "SMART_BOX"
        else:
            cat = "TV"
    elif cat == "CUSTOM":
        if any(k in model_low for k in ("soundbar", "sound bar")):
            cat = "SOUNDBAR"
        elif any(k in model_low for k in ("projector", "beamer")):
            cat = "PROJECTOR"
        elif any(k in model_low for k in ("blu-ray", "bluray", "dvd", "cd player")):
            cat = "DVD_BLURAY"
        elif any(k in model_low for k in ("receiver", "avr", "amplifier")):
            cat = "AV_RECEIVER"
        elif any(k in model_low for k in ("air conditioner", "split ac", "inverter ac", "hvac")):
            cat = "AC"
        elif any(k in model_low for k in ("hdmi", "switcher", "matrix")):
            cat = "HDMI_SWITCH"
        elif any(k in model_low for k in ("set top", "set-top", "cable box", "dvb", "tuner", "pvr")):
            cat = "SET_TOP_BOX"
        elif any(k in model_low for k in ("smart tv", "led tv", "lcd tv", "oled tv", "hdtv", "_tv_", " tv")):
            cat = "TV"
    return cat, top


def map_canonical_action(button_name: str) -> str:
    n = re.sub(r"[\s\-_.]+", "_", button_name.strip().lower()).strip("_")
    direct = {
        "power": "POWER", "pwr": "POWER", "on_off": "POWER", "power_toggle": "POWER",
        "power_on": "POWER", "power_off": "POWER", "off": "POWER", "on": "POWER",
        "mute": "MUTE", "muting": "MUTE", "mute_toggle": "MUTE",
        "vol_up": "VOL_UP", "vol+": "VOL_UP", "volume_up": "VOL_UP", "v_up": "VOL_UP", "vol_more": "VOL_UP",
        "vol_dn": "VOL_DOWN", "vol_down": "VOL_DOWN", "vol-": "VOL_DOWN", "volume_down": "VOL_DOWN", "v_down": "VOL_DOWN", "vol_less": "VOL_DOWN",
        "ch_next": "CH_UP", "ch_up": "CH_UP", "ch+": "CH_UP", "chan_up": "CH_UP", "channel_up": "CH_UP", "p+": "CH_UP", "c_up": "CH_UP",
        "ch_prev": "CH_DOWN", "ch_dn": "CH_DOWN", "ch_down": "CH_DOWN", "ch-": "CH_DOWN", "chan_down": "CH_DOWN", "channel_down": "CH_DOWN", "p-": "CH_DOWN", "c_down": "CH_DOWN",
        "input": "INPUT", "source": "INPUT", "av": "INPUT", "hdmi": "INPUT", "tv_av": "INPUT",
        "up": "UP", "nav_up": "UP",
        "down": "DOWN", "dn": "DOWN", "nav_dn": "DOWN",
        "left": "LEFT", "nav_lft": "LEFT",
        "right": "RIGHT", "nav_rgt": "RIGHT",
        "ok": "OK", "enter": "OK", "select": "OK", "nav_ok": "OK",
        "menu": "MENU", "settings": "MENU", "setup": "MENU",
        "home": "HOME", "smart": "HOME",
        "back": "BACK", "return": "BACK", "exit": "EXIT", "cancel": "EXIT",
        "play": "PLAY", "pause": "PAUSE", "play_pause": "PLAY_PAUSE", "stop": "STOP",
        "rewind": "REWIND", "rew": "REWIND", "rwd": "REWIND", "fast_forward": "FAST_FORWARD", "fwd": "FAST_FORWARD", "ffw": "FAST_FORWARD", "ff": "FAST_FORWARD",
        "prev": "PREV", "previous": "PREV", "next": "NEXT",
        "info": "INFO", "guide": "GUIDE", "epg": "GUIDE",
        "red": "RED", "green": "GREEN", "yellow": "YELLOW", "blue": "BLUE",
        "swing": "SWING", "osc": "SWING", "oscillate": "SWING", "oscillation": "SWING",
        "speed": "FAN_SPEED", "fan": "FAN_SPEED", "fan_speed": "FAN_SPEED",
        "timer": "TIMER", "sleep": "SLEEP", "mode": "MODE",
        "temp_up": "TEMP_UP", "temp+": "TEMP_UP", "temp_down": "TEMP_DOWN", "temp-": "TEMP_DOWN",
        "shutter": "SHUTTER", "capture": "SHUTTER", "focus": "FOCUS",
    }
    if n in direct:
        return direct[n]
    for digit in "0123456789":
        if n in {digit, f"num_{digit}", f"digit_{digit}"}:
            return f"DIGIT_{digit}"
    if "vol" in n and ("up" in n or "plus" in n or "+" in button_name):
        return "VOL_UP"
    if "vol" in n and ("dn" in n or "down" in n or "min" in n or "-" in button_name):
        return "VOL_DOWN"
    if "ch" in n and ("up" in n or "next" in n or "+" in button_name):
        return "CH_UP"
    if "ch" in n and ("dn" in n or "down" in n or "prev" in n or "-" in button_name):
        return "CH_DOWN"
    return ""


def encode_leb128_list(values: tuple[int, ...] | list[int]) -> bytes:
    buf = bytearray()
    for val in values:
        v = int(val)
        while v >= 0x80:
            buf.append((v & 0x7F) | 0x80)
            v >>= 7
        buf.append(v)
    return bytes(buf)


def decode_broadlink_b64(b64_str: str) -> tuple[list[int] | None, str | None]:
    try:
        pkt = base64.b64decode(b64_str.strip(), validate=True)
    except Exception:
        return None, "INVALID_BASE64"
    if len(pkt) < 6:
        return None, "BROADLINK_TRUNCATED"
    pkt_type = pkt[0]
    if pkt_type != 0x26:
        return None, f"BROADLINK_NON_IR_RF_PACKET_0x{pkt_type:02X}"
    data_len = pkt[2] | (pkt[3] << 8)
    payload = pkt[4 : 4 + data_len]
    if not payload:
        return None, "BROADLINK_EMPTY_PAYLOAD"
    timings: list[int] = []
    i = 0
    while i < len(payload):
        val = payload[i]
        if i + 1 < len(payload) and val == 0x0D and payload[i + 1] == 0x05:
            break
        if val == 0:
            if i + 2 >= len(payload):
                break
            ticks = (payload[i + 1] << 8) | payload[i + 2]
            i += 3
        else:
            ticks = val
            i += 1
        if ticks > 0:
            us = max(1, round(ticks * 269.0 / 8.192))
            timings.append(us)
    # Trim trailing massive inter-frame silence gap if > 80ms and even count
    if len(timings) >= 4 and len(timings) % 2 == 0 and timings[-1] > 80_000:
        timings.pop()
    if len(timings) > 1024:
        return None, "InvalidTimingsCount"
    if len(timings) < 3:
        return None, "BROADLINK_TOO_SHORT"
    return timings, None


def parse_flipper_ir_blocks(text: str) -> list[dict[str, Any]]:
    signals: list[dict[str, Any]] = []
    current: dict[str, str] = {}
    lines = text.splitlines()
    for raw_line in lines:
        line = raw_line.strip()
        if not line or line.startswith("#"):
            if current.get("name"):
                signals.append(current)
                current = {}
            continue
        if ":" not in line:
            continue
        key, val = line.split(":", 1)
        k = key.strip()
        v = val.strip()
        if k in {"Filetype", "Version"}:
            continue
        if k == "name":
            if current.get("name"):
                signals.append(current)
                current = {}
            current["name"] = v[:64].strip() or "Key"
        else:
            current[k] = v
    if current.get("name"):
        signals.append(current)
    # Deduplicate button names within file case-insensitively
    used_names: set[str] = set()
    for sig in signals:
        base = re.sub(r"[\x00-\x1f\t\r\n]+", " ", sig["name"]).strip() or "Key"
        base = base[:60]
        candidate = base
        idx = 2
        while candidate.lower() in used_names:
            candidate = f"{base[:55]} ({idx})"
            idx += 1
        used_names.add(candidate.lower())
        sig["name"] = candidate
    return signals


def compute_manual_tuple(proto: str, addr_str: str, cmd_str: str) -> tuple[int | None, int | None, int | None]:
    if proto not in MANUAL_PROTOCOL_IDS:
        return None, None, None
    try:
        ab = [int(x, 16) for x in addr_str.split()]
        cb = [int(x, 16) for x in cmd_str.split()]
        if len(ab) != 4 or len(cb) != 4:
            return None, None, None
    except ValueError:
        return None, None, None
    pid = MANUAL_PROTOCOL_IDS[proto]
    if proto in {"NEC", "SIRC", "SIRC15", "RC5", "RC5X", "JVC", "RCA", "Pioneer"}:
        return pid, ab[0], cb[0]
    if proto == "Samsung32":
        if ab[1] == 0 or ab[1] == ab[0]:
            return pid, ab[0], cb[0]
        return None, None, None
    if proto == "RC6":
        return pid, ab[0] | (ab[1] << 8), cb[0]
    if proto in {"NECext", "SIRC20"}:
        return pid, ab[0] | (ab[1] << 8), cb[0] | (cb[1] << 8) if proto == "NECext" else cb[0]
    if proto == "NEC42":
        return pid, ab[0] | (ab[1] << 8), cb[0]
    if proto == "NEC42ext":
        addr32 = ab[0] | (ab[1] << 8) | (ab[2] << 16) | (ab[3] << 24)
        # Keep non-negative signed 32-bit int (26-bit fits in 0..0x03FFFFFF safely)
        return pid, addr32, cb[0] | (cb[1] << 8)
    return None, None, None


# ---------------------------------------------------------------------------
# Extractors Per Format
# ---------------------------------------------------------------------------


def extract_flipper_repo(
    source_meta: dict[str, Any],
    repo_dir: Path,
    excluded_rows: list[tuple[str, str, str, str]],
) -> list[ParsedProfileCandidate]:
    out: list[ParsedProfileCandidate] = []
    sub_root = repo_dir / "database" / "categories" if (repo_dir / "database" / "categories").is_dir() else repo_dir
    for dp, dns, fns in os.walk(sub_root):
        dns[:] = [d for d in dns if not d.startswith(".")]
        for fn in sorted(fns):
            if not fn.lower().endswith(".ir"):
                continue
            fpath = Path(dp) / fn
            raw_bytes = fpath.read_bytes()
            sha256 = hashlib.sha256(raw_bytes).hexdigest()
            rel = fpath.relative_to(sub_root)
            parts = rel.parts
            brand_raw = parts[1] if len(parts) >= 3 else (parts[0] if len(parts) >= 2 else "")
            if parts[0] == "_Converted_":
                brand_raw = ""
                for seg in parts[1:-1]:
                    sl = seg.lower()
                    if len(seg) > 1 and sl not in {"other", "all", "ir", "csv", "pronto", "ir_plus", "projector", "tvs", "acs", "dvd", "avr"}:
                        brand_raw = seg
                        break
            brand_name, _ = normalize_brand(brand_raw, fn)
            model_name = clean_model_name(fn, brand_name)
            cat_key, subcat = map_directory_to_category(parts, brand_name, model_name)
            text = raw_bytes.decode("utf-8", errors="ignore")
            blocks = parse_flipper_ir_blocks(text)
            if not blocks:
                excluded_rows.append((source_meta["repo_name"], str(rel), "EMPTY_OR_NO_SIGNALS", fn))
                continue
            sig_specs = []
            for blk in blocks[:MAX_SIGNALS_PER_PROFILE]:
                stype = blk.get("type", "").lower()
                if stype == "parsed":
                    proto = blk.get("protocol", "")
                    addr = blk.get("address", "")
                    cmd = blk.get("command", "")
                    sig_specs.append({
                        "kind": "M",
                        "name": blk["name"],
                        "proto": proto,
                        "addr": addr,
                        "cmd": cmd,
                    })
                elif stype == "raw":
                    hz = blk.get("frequency", "38000")
                    csv_data = ",".join(blk.get("data", "").split())
                    sig_specs.append({
                        "kind": "R",
                        "name": blk["name"],
                        "proto": "Raw",
                        "hz": hz,
                        "csv": csv_data,
                    })
            if not sig_specs:
                excluded_rows.append((source_meta["repo_name"], str(rel), "UNSUPPORTED_SIGNAL_TYPE", fn))
                continue
            rel_posix = rel.as_posix()
            pkey = f"{source_meta['repo_key']}:{hashlib.sha1(rel_posix.encode()).hexdigest()[:12]}"
            out.append(
                ParsedProfileCandidate(
                    profile_key=pkey,
                    category_key=cat_key,
                    subcategory=subcat,
                    brand_name=brand_name,
                    model_name=model_name,
                    repo_key=source_meta["repo_key"],
                    source_path=rel_posix,
                    source_sha256=sha256,
                    license_spdx=source_meta["license_spdx"],
                    encoding_type="Flipper-IR",
                    raw_signals=sig_specs,
                )
            )
    return out


def flatten_smartir_commands(obj: Any, prefix: str = "") -> list[tuple[str, Any]]:
    items: list[tuple[str, Any]] = []
    if isinstance(obj, dict):
        for k, v in obj.items():
            label = f"{prefix} {k}".strip() if prefix else str(k)
            if isinstance(v, dict):
                items.extend(flatten_smartir_commands(v, label))
            elif isinstance(v, list):
                if v:
                    items.append((label, v[0]))
            else:
                items.append((label, v))
    return items


def select_smartir_climate_subset(flat: list[tuple[str, Any]], limit: int = MAX_SIGNALS_PER_PROFILE) -> list[tuple[str, Any]]:
    if len(flat) <= limit:
        return flat
    priority: list[tuple[str, Any]] = []
    rest: list[tuple[str, Any]] = []
    seen = set()
    for name, code in flat:
        low = name.lower()
        # Prioritize off + auto fan + key temps first
        if low == "off" or "auto" in low or " 24" in low or " 22" in low or " 26" in low or " 18" in low or " 20" in low:
            if name not in seen:
                priority.append((name, code))
                seen.add(name)
        else:
            rest.append((name, code))
    selected = priority[:limit]
    if len(selected) < limit:
        selected.extend(rest[: limit - len(selected)])
    return selected


def extract_smartir_repo(
    source_meta: dict[str, Any],
    repo_dir: Path,
    excluded_rows: list[tuple[str, str, str, str]],
    failed_rows: list[tuple[str, str, str]],
) -> list[ParsedProfileCandidate]:
    out: list[ParsedProfileCandidate] = []
    codes_dir = repo_dir / "codes"
    if not codes_dir.is_dir():
        return out
    for dp, _, fns in os.walk(codes_dir):
        for fn in sorted(fns):
            if not fn.lower().endswith(".json"):
                continue
            fpath = Path(dp) / fn
            raw_bytes = fpath.read_bytes()
            sha256 = hashlib.sha256(raw_bytes).hexdigest()
            rel = fpath.relative_to(repo_dir).as_posix()
            try:
                data = json.loads(raw_bytes.decode("utf-8", errors="ignore"))
            except Exception as exc:
                failed_rows.append((source_meta["repo_name"], rel, f"JSON_PARSE_ERROR: {exc}"))
                continue
            enc = str(data.get("commandsEncoding", ""))
            ctrl = str(data.get("supportedController", ""))
            if enc == "Raw" and ctrl.lower() == "xiaomi":
                excluded_rows.append((source_meta["repo_name"], rel, "XIAOMI_PROPRIETARY_COMPRESSED_RAW", fn))
                continue
            brand_name, _ = normalize_brand(str(data.get("manufacturer", "")), fn)
            models = data.get("supportedModels") or []
            if isinstance(models, list) and models:
                model_name = ", ".join(str(m).strip() for m in models[:2] if str(m).strip())
                if len(models) > 2:
                    model_name += f" (+{len(models)-2})"
            else:
                model_name = os.path.splitext(fn)[0]
            model_name = clean_model_name(model_name, brand_name)
            cat_folder = Path(dp).name
            cat_key, subcat = map_directory_to_category((cat_folder,), brand_name, model_name)
            flat = select_smartir_climate_subset(flatten_smartir_commands(data.get("commands", {})))
            sig_specs = []
            for label, payload in flat:
                if not isinstance(payload, str) or not payload.strip():
                    continue
                bname = re.sub(r"[\s]+", " ", label.strip())[:64]
                if enc == "Base64":
                    timings, err = decode_broadlink_b64(payload)
                    if err:
                        excluded_rows.append((source_meta["repo_name"], rel, err, bname))
                        continue
                    sig_specs.append({
                        "kind": "R",
                        "name": bname,
                        "proto": "Broadlink-IR",
                        "hz": "38000",
                        "csv": ",".join(str(x) for x in timings),
                    })
                elif enc == "Pronto":
                    sig_specs.append({
                        "kind": "P",
                        "name": bname,
                        "proto": "Pronto",
                        "pronto": payload.strip(),
                    })
                elif enc == "Raw":
                    nums = [abs(int(m)) for m in re.findall(r"-?\d+", payload) if int(m) != 0]
                    if len(nums) >= 3:
                        sig_specs.append({
                            "kind": "R",
                            "name": bname,
                            "proto": "ESPHome-Raw",
                            "hz": "38000",
                            "csv": ",".join(str(x) for x in nums[:1024]),
                        })
            if not sig_specs:
                excluded_rows.append((source_meta["repo_name"], rel, f"NO_DECODABLE_IR_{ctrl}_{enc}", fn))
                continue
            pkey = f"{source_meta['repo_key']}:{hashlib.sha1(rel.encode()).hexdigest()[:12]}"
            out.append(
                ParsedProfileCandidate(
                    profile_key=pkey,
                    category_key=cat_key,
                    subcategory=f"SmartIR/{subcat}",
                    brand_name=brand_name,
                    model_name=f"{model_name} [SmartIR #{os.path.splitext(fn)[0]}]",
                    repo_key=source_meta["repo_key"],
                    source_path=rel,
                    source_sha256=sha256,
                    license_spdx=source_meta["license_spdx"],
                    encoding_type=f"SmartIR-{enc}",
                    raw_signals=sig_specs,
                )
            )
    return out


def extract_girr_repo(
    source_meta: dict[str, Any],
    repo_dir: Path,
    excluded_rows: list[tuple[str, str, str, str]],
) -> list[ParsedProfileCandidate]:
    out: list[ParsedProfileCandidate] = []
    for dp, _, fns in os.walk(repo_dir):
        if ".git" in dp:
            continue
        for fn in sorted(fns):
            if not fn.lower().endswith(".girr"):
                continue
            fpath = Path(dp) / fn
            raw_bytes = fpath.read_bytes()
            sha256 = hashlib.sha256(raw_bytes).hexdigest()
            rel = fpath.relative_to(repo_dir).as_posix()
            try:
                root_el = ET.fromstring(raw_bytes)
            except Exception as exc:
                excluded_rows.append((source_meta["repo_name"], rel, f"XML_ERR:{exc}", fn))
                continue
            remotes = [el for el in root_el.iter() if el.tag.endswith("remote")]
            if not remotes:
                excluded_rows.append((source_meta["repo_name"], rel, "NO_REMOTE_NODE", fn))
                continue
            for ridx, rem in enumerate(remotes):
                manu = rem.attrib.get("manufacturer", "") or rem.attrib.get("brand", "")
                model_attr = rem.attrib.get("model", "") or rem.attrib.get("displayName", "") or rem.attrib.get("name", "") or fn
                dev_cls = rem.attrib.get("deviceClass", "misc")
                brand_name, _ = normalize_brand(manu, model_attr)
                model_name = clean_model_name(model_attr, brand_name)
                cat_key, subcat = map_directory_to_category((dev_cls,), brand_name, model_name)
                sig_specs = []
                used_names: set[str] = set()
                for cmd_el in [c for c in rem.iter() if c.tag.endswith("command")]:
                    cname = (cmd_el.attrib.get("name", "") or "Key").strip()[:56]
                    cand = cname
                    cnum = 2
                    while cand.lower() in used_names:
                        cand = f"{cname[:50]} ({cnum})"
                        cnum += 1
                    used_names.add(cand.lower())
                    ccf_el = next((ch for ch in cmd_el if ch.tag.endswith("ccf") and ch.text and ch.text.strip()), None)
                    raw_el = next((ch for ch in cmd_el if ch.tag.endswith("raw")), None)
                    if ccf_el is not None:
                        sig_specs.append({
                            "kind": "P",
                            "name": cand,
                            "proto": "Pronto",
                            "pronto": " ".join(ccf_el.text.split()),
                        })
                    elif raw_el is not None:
                        freq = raw_el.attrib.get("frequency", "38000")
                        intro_el = next((ch for ch in raw_el if ch.tag.endswith("intro") and ch.text), None)
                        if intro_el is not None:
                            vals = [abs(int(m)) for m in re.findall(r"[+-]?\d+", intro_el.text) if int(m) != 0]
                            if len(vals) >= 3:
                                sig_specs.append({
                                    "kind": "R",
                                    "name": cand,
                                    "proto": "Girr-Raw",
                                    "hz": freq,
                                    "csv": ",".join(str(x) for x in vals[:1024]),
                                })
                    if len(sig_specs) >= MAX_SIGNALS_PER_PROFILE:
                        break
                if not sig_specs:
                    excluded_rows.append((source_meta["repo_name"], rel, "GIRR_PARAM_ONLY_NO_RAW_OR_CCF", model_name))
                    continue
                pkey = f"{source_meta['repo_key']}:{hashlib.sha1(f'{rel}#{ridx}'.encode()).hexdigest()[:12]}"
                out.append(
                    ParsedProfileCandidate(
                        profile_key=pkey,
                        category_key=cat_key,
                        subcategory=f"Girr/{subcat}",
                        brand_name=brand_name,
                        model_name=model_name,
                        repo_key=source_meta["repo_key"],
                        source_path=rel,
                        source_sha256=sha256,
                        license_spdx=source_meta["license_spdx"],
                        encoding_type="Girr-XML",
                        raw_signals=sig_specs,
                    )
                )
    return out


def extract_ianchi_yaml(source_meta: dict[str, Any], repo_dir: Path) -> list[ParsedProfileCandidate]:
    out: list[ParsedProfileCandidate] = []
    if yaml is None:
        return out
    for dp, _, fns in os.walk(repo_dir / "remotecodes" / "codes"):
        for fn in sorted(fns):
            if not fn.endswith((".yaml", ".yml")):
                continue
            fpath = Path(dp) / fn
            raw_bytes = fpath.read_bytes()
            sha256 = hashlib.sha256(raw_bytes).hexdigest()
            rel = fpath.relative_to(repo_dir).as_posix()
            doc = yaml.safe_load(raw_bytes.decode("utf-8", errors="ignore"))
            if not isinstance(doc, dict):
                continue
            info = doc.get("info", {})
            brand_name, _ = normalize_brand(str(info.get("brand", "Yamaha")), fn)
            models = ", ".join(str(m) for m in (info.get("models") or [fn]))
            cat_key, subcat = map_directory_to_category((str(info.get("category", "av_receiver")),), brand_name, models)
            sig_specs = []
            for sec_k, sec_v in doc.items():
                if sec_k == "info" or not isinstance(sec_v, dict):
                    continue
                for g_k, g_v in sec_v.items():
                    if not isinstance(g_v, dict):
                        continue
                    for cmd_k, cmd_v in g_v.items():
                        if not isinstance(cmd_v, str) or ":" not in cmd_v:
                            continue
                        parts = cmd_v.split(":")
                        if len(parts) != 3:
                            continue
                        proto_raw, addr_s, cmd_s = parts
                        if proto_raw.lower() != "nec":
                            continue
                        try:
                            a = int(addr_s, 16)
                            c = int(cmd_s, 16)
                        except ValueError:
                            continue
                        if a <= 0xFF and c <= 0xFF:
                            sig_specs.append({
                                "kind": "M",
                                "name": f"{g_k}_{cmd_k}"[:60],
                                "proto": "NEC",
                                "addr": f"{a:02X} 00 00 00",
                                "cmd": f"{c:02X} 00 00 00",
                            })
                        elif a <= 0xFFFF and c <= 0xFFFF:
                            sig_specs.append({
                                "kind": "M",
                                "name": f"{g_k}_{cmd_k}"[:60],
                                "proto": "NECext",
                                "addr": f"{a & 0xFF:02X} {(a>>8)&0xFF:02X} 00 00",
                                "cmd": f"{c & 0xFF:02X} {(c>>8)&0xFF:02X} 00 00",
                            })
            if sig_specs:
                out.append(
                    ParsedProfileCandidate(
                        profile_key=f"{source_meta['repo_key']}:{hashlib.sha1(rel.encode()).hexdigest()[:12]}",
                        category_key=cat_key,
                        subcategory=subcat,
                        brand_name=brand_name,
                        model_name=clean_model_name(models, brand_name),
                        repo_key=source_meta["repo_key"],
                        source_path=rel,
                        source_sha256=sha256,
                        license_spdx=source_meta["license_spdx"],
                        encoding_type="YAML-NEC",
                        raw_signals=sig_specs[:MAX_SIGNALS_PER_PROFILE],
                    )
                )
    return out


# ---------------------------------------------------------------------------
# Batch Rust Validator Bridge
# ---------------------------------------------------------------------------


def validate_candidates_via_rust(
    validator_bin: Path,
    candidates: list[ParsedProfileCandidate],
    failed_rows: list[tuple[str, str, str]],
) -> tuple[dict[tuple, tuple[int, tuple[int, ...]] | str], Counter]:
    """
    Collects all unique signal encoding queries across all candidates, pipes them
    in one batch through `validate_catalog.exe` (`ir_core`), and returns validated
    results keyed by signal spec tuple! ZERO duplication with Rust logic.
    """
    unique_queries: dict[tuple, str] = {}
    for cand in candidates:
        for sig in cand.raw_signals:
            k = sig["kind"]
            if k == "M":
                qkey = ("M", sig["proto"], sig["addr"], sig["cmd"])
                if qkey not in unique_queries:
                    unique_queries[qkey] = f"M\tKey\t{sig['proto']}\t{sig['addr']}\t{sig['cmd']}\n"
            elif k == "P":
                qkey = ("P", sig["pronto"])
                if qkey not in unique_queries:
                    unique_queries[qkey] = f"P\t{sig['pronto']}\n"
            elif k == "R":
                qkey = ("R", sig["hz"], sig["csv"])
                if qkey not in unique_queries:
                    unique_queries[qkey] = f"R\t{sig['hz']}\t{sig['csv']}\n"

    ordered_keys = list(unique_queries.keys())
    payload = "".join(unique_queries[qk] for qk in ordered_keys).encode("utf-8")
    print(f"Running Rust `ir_core` validator over {len(ordered_keys):,} unique IR payloads...")
    proc = subprocess.run(
        [str(validator_bin)],
        input=payload,
        capture_output=True,
        check=True,
    )
    lines = proc.stdout.decode("utf-8", errors="replace").splitlines()
    if len(lines) != len(ordered_keys):
        raise RuntimeError(f"Rust validator output mismatch: expected {len(ordered_keys)}, got {len(lines)}")

    results: dict[tuple, tuple[int, tuple[int, ...]] | str] = {}
    err_counts: Counter = Counter()
    for qkey, out_line in zip(ordered_keys, lines):
        parts = out_line.split("\t")
        if parts[0] == "OK":
            hz = int(parts[1])
            timings = tuple(int(x) for x in parts[2].split(",") if x)
            results[qkey] = (hz, timings)
        else:
            err = parts[1] if len(parts) > 1 else "UnknownError"
            results[qkey] = err
            err_counts[err] += 1
    return results, err_counts


# ---------------------------------------------------------------------------
# SQLite Database + Reports Generator
# ---------------------------------------------------------------------------


def build_catalog_and_reports(sources_dir: Path, validator_bin: Path, out_db_gz: Path, report_dir: Path) -> None:
    report_dir.mkdir(parents=True, exist_ok=True)
    out_db_gz.parent.mkdir(parents=True, exist_ok=True)

    excluded_rows: list[tuple[str, str, str, str]] = []
    failed_rows: list[tuple[str, str, str]] = []
    all_candidates: list[ParsedProfileCandidate] = []
    source_records: list[dict[str, Any]] = []

    for idx, meta in enumerate(ELIGIBLE_SOURCES, start=1):
        rdir = sources_dir / meta["dir_name"]
        if not rdir.is_dir():
            print(f"[WARN] Missing cloned source dir: {rdir}", file=sys.stderr)
            continue
        sha = git_commit_sha(rdir)
        meta_rec = {**meta, "id": idx, "commit_sha": sha}
        source_records.append(meta_rec)

        if "flipper" in meta["repo_key"] or meta["repo_key"] == "natrinicle_remote_codes":
            cands = extract_flipper_repo(meta_rec, rdir, excluded_rows)
        elif "smartir" in meta["repo_key"]:
            cands = extract_smartir_repo(meta_rec, rdir, excluded_rows, failed_rows)
        elif meta["repo_key"] == "bengtmartensson_girrlib":
            cands = extract_girr_repo(meta_rec, rdir, excluded_rows)
        elif meta["repo_key"] == "ianchi_remotecodes":
            cands = extract_ianchi_yaml(meta_rec, rdir)
        else:
            cands = []
        print(f"Scanned {meta['repo_name']} ({meta['license_spdx']} @ {sha[:10]}): {len(cands)} candidate files")
        all_candidates.extend(cands)

    rust_results, rust_err_counts = validate_candidates_via_rust(validator_bin, all_candidates, failed_rows)

    # Deduplicate by normalized fingerprint (preserving higher-priority source + distinct brand/cat)
    seen_sha: set[str] = set()
    seen_fingerprints: dict[tuple[str, str, str], int] = {}
    dedup_skipped_sha = 0
    dedup_skipped_fp = 0

    accepted_profiles: list[tuple[ParsedProfileCandidate, list[ValidatedSignal], str]] = []
    protocol_counts: Counter = Counter()
    source_accepted_counts: Counter = Counter()
    category_counts: Counter = Counter()
    brand_set: dict[str, tuple[str, str]] = {}

    for cand in all_candidates:
        if cand.source_sha256 in seen_sha:
            dedup_skipped_sha += 1
            continue
        valid_sigs: list[ValidatedSignal] = []
        sig_protos: Counter = Counter()
        for sig in cand.raw_signals:
            k = sig["kind"]
            qkey = (
                ("M", sig["proto"], sig["addr"], sig["cmd"]) if k == "M"
                else ("P", sig["pronto"]) if k == "P"
                else ("R", sig["hz"], sig["csv"])
            )
            res = rust_results.get(qkey)
            if isinstance(res, str) or res is None:
                failed_rows.append((cand.repo_key, f"{cand.source_path}#{sig['name']}", res or "NOT_VALIDATED"))
                continue
            hz, timings = res
            mpid, maddr, mcmd = (compute_manual_tuple(sig["proto"], sig["addr"], sig["cmd"]) if k == "M" else (None, None, None))
            plabel = sig["proto"]
            valid_sigs.append(
                ValidatedSignal(
                    button_name=sig["name"],
                    canonical_action=map_canonical_action(sig["name"]),
                    carrier_hz=hz,
                    timings_us=timings,
                    manual_protocol_id=mpid,
                    addr_val=maddr,
                    cmd_val=mcmd,
                    protocol_label=plabel,
                )
            )
            sig_protos[plabel] += 1
            protocol_counts[plabel] += 1

        if not valid_sigs:
            continue

        # Normalized signal signature: exact sorted button+timings pairs inside brand+category
        fp_hasher = hashlib.sha256()
        for vs in sorted(valid_sigs, key=lambda x: (x.button_name.lower(), x.carrier_hz, len(x.timings_us))):
            fp_hasher.update(vs.button_name.lower().encode())
            fp_hasher.update(b":")
            fp_hasher.update(str(vs.carrier_hz).encode())
            fp_hasher.update(b":")
            fp_hasher.update(",".join(str(t) for t in vs.timings_us).encode())
            fp_hasher.update(b";")
        fingerprint = fp_hasher.hexdigest()

        fp_key = (cand.category_key, cand.brand_name.lower(), fingerprint)
        seen_sha.add(cand.source_sha256)
        if fp_key in seen_fingerprints:
            dedup_skipped_fp += 1
            excluded_rows.append((cand.repo_key, cand.source_path, "DEDUP_IDENTICAL_SIGNALS", cand.model_name))
            continue
        seen_fingerprints[fp_key] = len(accepted_profiles)

        top_protos = [p for p, _ in sig_protos.most_common(2)]
        proto_summary = " / ".join(top_protos)
        cand_carrier = valid_sigs[0].carrier_hz
        cand_actions = ",".join(dict.fromkeys(vs.canonical_action for vs in valid_sigs if vs.canonical_action))

        accepted_profiles.append((cand, valid_sigs, proto_summary))
        source_accepted_counts[cand.repo_key] += 1
        category_counts[cand.category_key] += 1
        _, norm_b = normalize_brand(cand.brand_name)
        brand_set[cand.brand_name] = (norm_b, BRAND_ALIASES.get(cand.brand_name, ""))

    # Add RemotePlus built-in AC stateful engines count visibility in reports (stays separated from community table!)
    # Write SQLite DB uncompressed first then gzip deterministically
    tmp_db = out_db_gz.with_suffix("")
    if tmp_db.exists():
        tmp_db.unlink()

    conn = sqlite3.connect(str(tmp_db))
    conn.execute("PRAGMA page_size = 4096")
    conn.execute("PRAGMA journal_mode = OFF")
    conn.execute("PRAGMA synchronous = OFF")
    cur = conn.cursor()

    cur.executescript(
        """
        CREATE TABLE catalog_meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        );
        CREATE TABLE sources (
            id INTEGER PRIMARY KEY,
            repo_key TEXT UNIQUE NOT NULL,
            repo_name TEXT NOT NULL,
            repo_url TEXT NOT NULL,
            commit_sha TEXT NOT NULL,
            license_spdx TEXT NOT NULL,
            attribution_note TEXT NOT NULL
        );
        CREATE TABLE categories (
            category_key TEXT PRIMARY KEY,
            label_en TEXT NOT NULL,
            label_id TEXT NOT NULL,
            is_core INTEGER NOT NULL DEFAULT 1,
            sort_order INTEGER NOT NULL,
            profile_count INTEGER NOT NULL DEFAULT 0
        );
        CREATE TABLE brands (
            id INTEGER PRIMARY KEY,
            canonical_name TEXT UNIQUE NOT NULL,
            norm_name TEXT NOT NULL,
            aliases_text TEXT NOT NULL DEFAULT ''
        );
        CREATE TABLE profiles (
            id INTEGER PRIMARY KEY,
            profile_key TEXT UNIQUE NOT NULL,
            category_key TEXT NOT NULL REFERENCES categories(category_key),
            subcategory TEXT NOT NULL DEFAULT '',
            brand_id INTEGER NOT NULL REFERENCES brands(id),
            brand_name TEXT NOT NULL,
            model_name TEXT NOT NULL,
            search_text TEXT NOT NULL,
            protocol_summary TEXT NOT NULL,
            carrier_hz INTEGER NOT NULL,
            encoding_type TEXT NOT NULL,
            signal_count INTEGER NOT NULL,
            action_preview TEXT NOT NULL DEFAULT '',
            source_id INTEGER NOT NULL REFERENCES sources(id),
            source_path TEXT NOT NULL,
            source_sha256 TEXT NOT NULL,
            license_spdx TEXT NOT NULL,
            fingerprint TEXT NOT NULL
        );
        CREATE TABLE signal_frames (
            frame_id INTEGER PRIMARY KEY,
            carrier_hz INTEGER NOT NULL,
            timings_varint BLOB NOT NULL,
            frame_hash TEXT UNIQUE NOT NULL
        );
        CREATE TABLE profile_signals (
            profile_id INTEGER NOT NULL REFERENCES profiles(id),
            seq_index INTEGER NOT NULL,
            button_name TEXT NOT NULL,
            canonical_action TEXT NOT NULL DEFAULT '',
            frame_id INTEGER REFERENCES signal_frames(frame_id),
            manual_protocol_id INTEGER,
            addr_val INTEGER,
            cmd_val INTEGER,
            carrier_hz INTEGER NOT NULL,
            PRIMARY KEY (profile_id, seq_index)
        );
        """
    )

    source_id_by_key = {}
    for s in source_records:
        cur.execute(
            "INSERT INTO sources(id, repo_key, repo_name, repo_url, commit_sha, license_spdx, attribution_note) VALUES(?,?,?,?,?,?,?)",
            (s["id"], s["repo_key"], s["repo_name"], s["repo_url"], s["commit_sha"], s["license_spdx"], s["attribution"]),
        )
        source_id_by_key[s["repo_key"]] = s["id"]

    for ckey, (len_, lid_, is_core, sort_ord) in CATEGORIES_META.items():
        cur.execute(
            "INSERT INTO categories(category_key, label_en, label_id, is_core, sort_order, profile_count) VALUES(?,?,?,?,?,?)",
            (ckey, len_, lid_, is_core, sort_ord, category_counts.get(ckey, 0)),
        )

    brand_id_by_name = {}
    for bid, bname in enumerate(sorted(brand_set.keys()), start=1):
        norm_b, aliases = brand_set[bname]
        cur.execute(
            "INSERT INTO brands(id, canonical_name, norm_name, aliases_text) VALUES(?,?,?,?)",
            (bid, bname, norm_b, aliases),
        )
        brand_id_by_name[bname] = bid

    frame_cache: dict[tuple[int, bytes], int] = {}
    next_frame_id = 1
    total_signals_stored = 0
    parsed_compact_signals = 0
    raw_frame_signals = 0

    for pid, (cand, valid_sigs, proto_summary) in enumerate(accepted_profiles, start=1):
        bid = brand_id_by_name[cand.brand_name]
        aliases = brand_set[cand.brand_name][1]
        search_text = f"{cand.brand_name} {cand.model_name} {aliases} {cand.subcategory} {proto_summary}".lower()
        actions_csv = ",".join(dict.fromkeys(vs.canonical_action for vs in valid_sigs if vs.canonical_action))
        cur.execute(
            """INSERT INTO profiles(
                id, profile_key, category_key, subcategory, brand_id, brand_name, model_name,
                search_text, protocol_summary, carrier_hz, encoding_type, signal_count, action_preview,
                source_id, source_path, source_sha256, license_spdx, fingerprint
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            (
                pid,
                cand.profile_key,
                cand.category_key,
                cand.subcategory,
                bid,
                cand.brand_name,
                cand.model_name,
                search_text,
                proto_summary,
                valid_sigs[0].carrier_hz,
                cand.encoding_type,
                len(valid_sigs),
                actions_csv,
                source_id_by_key[cand.repo_key],
                cand.source_path,
                cand.source_sha256,
                cand.license_spdx,
                hashlib.sha256(cand.source_sha256.encode()).hexdigest()[:16],
            ),
        )

        for seq_idx, vs in enumerate(valid_sigs):
            total_signals_stored += 1
            if vs.manual_protocol_id is not None and vs.addr_val is not None and vs.cmd_val is not None:
                parsed_compact_signals += 1
                cur.execute(
                    """INSERT INTO profile_signals(
                        profile_id, seq_index, button_name, canonical_action,
                        frame_id, manual_protocol_id, addr_val, cmd_val, carrier_hz
                    ) VALUES(?,?,?,?,NULL,?,?,?,?)""",
                    (pid, seq_idx, vs.button_name, vs.canonical_action, vs.manual_protocol_id, vs.addr_val, vs.cmd_val, vs.carrier_hz),
                )
            else:
                raw_frame_signals += 1
                blob = encode_leb128_list(vs.timings_us)
                fkey = (vs.carrier_hz, blob)
                fid = frame_cache.get(fkey)
                if fid is None:
                    fid = next_frame_id
                    next_frame_id += 1
                    frame_cache[fkey] = fid
                    fhash = hashlib.sha256(vs.carrier_hz.to_bytes(4, "little") + blob).hexdigest()[:24]
                    cur.execute(
                        "INSERT INTO signal_frames(frame_id, carrier_hz, timings_varint, frame_hash) VALUES(?,?,?,?)",
                        (fid, vs.carrier_hz, blob, fhash),
                    )
                cur.execute(
                    """INSERT INTO profile_signals(
                        profile_id, seq_index, button_name, canonical_action,
                        frame_id, manual_protocol_id, addr_val, cmd_val, carrier_hz
                    ) VALUES(?,?,?,?,?,NULL,NULL,NULL,?)""",
                    (pid, seq_idx, vs.button_name, vs.canonical_action, fid, vs.carrier_hz),
                )

    meta_pairs = {
        "schema_version": "1",
        "catalog_version": "2026.06.01",
        "total_profiles": str(len(accepted_profiles)),
        "total_signals": str(total_signals_stored),
        "unique_raw_frames": str(len(frame_cache)),
        "total_brands": str(len(brand_set)),
        "total_sources": str(len(source_records)),
    }
    for k, v in meta_pairs.items():
        cur.execute("INSERT INTO catalog_meta(key, value) VALUES(?,?)", (k, v))

    cur.executescript(
        """
        CREATE INDEX idx_profiles_cat_brand ON profiles(category_key, brand_name COLLATE NOCASE, model_name COLLATE NOCASE);
        CREATE INDEX idx_profiles_brand_cat ON profiles(brand_id, category_key);
        CREATE INDEX idx_profiles_search ON profiles(search_text);
        CREATE INDEX idx_brands_norm ON brands(norm_name);
        CREATE INDEX idx_signals_profile ON profile_signals(profile_id, seq_index);
        VACUUM;
        """
    )
    conn.commit()
    conn.close()

    uncompressed_bytes = tmp_db.stat().st_size
    with open(tmp_db, "rb") as src_f, gzip.GzipFile(filename=str(out_db_gz), mode="wb", compresslevel=9, mtime=0) as gz_f:
        while chunk := src_f.read(65536):
            gz_f.write(chunk)
    compressed_bytes = out_db_gz.stat().st_size
    compressed_sha256 = hashlib.sha256(out_db_gz.read_bytes()).hexdigest()
    tmp_db.unlink()

    print(
        f"Built {out_db_gz}: {len(accepted_profiles):,} profiles, {total_signals_stored:,} signals, "
        f"{len(frame_cache):,} unique raw frames, {len(brand_set):,} brands. "
        f"SQLite={uncompressed_bytes/1048576:.2f} MB -> GZIP={compressed_bytes/1048576:.2f} MB"
    )

    # Emit Sprint 06 Data Reports
    manifest = {
        "catalog_version": meta_pairs["catalog_version"],
        "asset_path": "core/remote/src/main/assets/unified_ir_catalog.db.gz",
        "asset_sha256": compressed_sha256,
        "uncompressed_bytes": uncompressed_bytes,
        "compressed_bytes": compressed_bytes,
        "profiles_accepted": len(accepted_profiles),
        "signals_validated": total_signals_stored,
        "signals_parsed_compact": parsed_compact_signals,
        "signals_raw_frames": raw_frame_signals,
        "unique_raw_frames": len(frame_cache),
        "dedup_skipped_sha256": dedup_skipped_sha,
        "dedup_skipped_fingerprint": dedup_skipped_fp,
        "brands_count": len(brand_set),
        "sources": [
            {**s, "accepted_profiles": source_accepted_counts.get(s["repo_key"], 0)}
            for s in source_records
        ],
        "categories": dict(sorted(category_counts.items(), key=lambda x: -x[1])),
        "protocols": dict(sorted(protocol_counts.items(), key=lambda x: -x[1])),
    }
    (report_dir / "DATASET_MANIFEST.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")

    # EXCLUDED_PROFILES.csv & FAILED_IMPORTS.csv
    with open(report_dir / "EXCLUDED_PROFILES.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["source_or_repo", "item_or_path", "reason", "detail"])
        for repo, reason, detail in EXCLUDED_SOURCES_REGISTRY:
            w.writerow([repo, "<ENTIRE_REPOSITORY>", reason, detail])
        for row in excluded_rows:
            w.writerow(row)

    with open(report_dir / "FAILED_IMPORTS.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["source", "signal_or_file", "rust_validator_error"])
        for row in failed_rows:
            w.writerow(row)

    with open(report_dir / "DEVICE_CATEGORY_MATRIX.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["category_key", "label_en", "is_core_mi_remote", "offline_profiles", "distinct_brands"])
        brands_per_cat: dict[str, set[str]] = defaultdict(set)
        for cand, _, _ in accepted_profiles:
            brands_per_cat[cand.category_key].add(cand.brand_name)
        for ckey, (len_, _, is_core, _) in sorted(CATEGORIES_META.items(), key=lambda kv: kv[1][3]):
            w.writerow([ckey, len_, bool(is_core), category_counts.get(ckey, 0), len(brands_per_cat.get(ckey, set()))])

    # DATASET_SOURCES.md
    src_lines = [
        "# Sprint 06 Unified IR Dataset Sources & Provenance",
        "",
        "## Ingested Open-Source Datasets (License-Audited & GPL-3.0 Compatible)",
        "",
        "| Repository | Commit SHA | License (SPDX) | Accepted Profiles | URL |",
        "|---|---|---|---:|---|",
    ]
    for s in source_records:
        src_lines.append(
            f"| `{s['repo_name']}` | `{s['commit_sha'][:12]}` | `{s['license_spdx']}` | {source_accepted_counts.get(s['repo_key'], 0):,} | {s['repo_url']} |"
        )
    src_lines += [
        "",
        "## Clean-Room Engine & Architecture References (Not Redistributed Data)",
        "",
        "| Repository | License | Role |",
        "|---|---|---|",
    ]
    for ref in REFERENCE_REPOS:
        src_lines.append(f"| `{ref['repo_name']}` | `{ref['license_spdx']}` | {ref['role']} |")
    (report_dir / "DATASET_SOURCES.md").write_text("\n".join(src_lines) + "\n", encoding="utf-8")

    # DATASET_LICENSE_REPORT.md
    lic_lines = [
        "# Sprint 06 Dataset License & Compliance Report",
        "",
        "RemotePlus is distributed under `GPL-3.0-or-later`. Every ingested external IR database was audited before packaging; incompatible or unlicensed sources were strictly excluded.",
        "",
        "## Compatible & Included Sources",
        "",
        "| Source | SPDX | Compatibility Status | Attribution Included in SQLite & Notices |",
        "|---|---|---|---|",
    ]
    for s in source_records:
        lic_lines.append(f"| `{s['repo_name']}` | `{s['license_spdx']}` | PASS (`GPL-3.0` compatible) | Yes |")
    lic_lines += [
        "",
        "## Excluded Sources (Audited & Rejected)",
        "",
        "| Source | License / Issue | Exclusion Reason |",
        "|---|---|---|",
    ]
    for repo, reason, detail in EXCLUDED_SOURCES_REGISTRY:
        lic_lines.append(f"| `{repo}` | `{reason}` | {detail} |")
    (report_dir / "DATASET_LICENSE_REPORT.md").write_text("\n".join(lic_lines) + "\n", encoding="utf-8")

    # PROTOCOL_SUPPORT_MATRIX.md
    proto_lines = [
        "# Sprint 06 IR Protocol Support Matrix",
        "",
        "## Consumer & Discrete Parsed Protocols (`ir-core` Rust Engine)",
        "",
        "| Protocol | Carrier (Hz) | Timing / Frame Spec | Toggle Bit Support | Verified Catalog Signals | Status |",
        "|---|---:|---|---|---:|---|",
        f"| `NEC` | 38,000 | 9000/4500, 32-bit LSB | N/A | {protocol_counts.get('NEC', 0):,} | Rust Validated & Encoded |",
        f"| `NECext` | 38,000 | 9000/4500, 16+16-bit LSB | N/A | {protocol_counts.get('NECext', 0):,} | Rust Validated & Encoded |",
        f"| `NEC42` | 38,000 | 9000/4500, 42-bit (13+13+8+8) LSB | N/A | {protocol_counts.get('NEC42', 0):,} | Rust Validated & Encoded |",
        f"| `NEC42ext` | 38,000 | 9000/4500, 42-bit (26+16) LSB | N/A | {protocol_counts.get('NEC42ext', 0):,} | Rust Validated & Encoded |",
        f"| `Samsung32` | 38,000 | 4480/4480, 32-bit LSB | N/A | {protocol_counts.get('Samsung32', 0):,} | Rust Validated & Encoded |",
        f"| `SIRC / SIRC15 / SIRC20` | 40,000 | 2400/600, 12/15/20-bit LSB x3 burst | N/A | {protocol_counts.get('SIRC', 0) + protocol_counts.get('SIRC15', 0) + protocol_counts.get('SIRC20', 0):,} | Rust Validated & Encoded |",
        f"| `RC5 / RC5X` | 36,000 | Manchester T=889us, S2 field bit | Alternating T-bit | {protocol_counts.get('RC5', 0) + protocol_counts.get('RC5X', 0):,} | Rust Validated & Encoded |",
        f"| `RC6` | 36,000 | Mode 0 6T/2T + 2T trailer | Alternating T-bit | {protocol_counts.get('RC6', 0):,} | Rust Validated & Encoded |",
        f"| `JVC` | 38,000 | 8400/4200 + repeat frame | N/A | {protocol_counts.get('JVC', 0):,} | Rust Validated & Encoded |",
        f"| `Kaseikyo` | 38,000 | 3456/1728, 48-bit Panasonic | N/A | {protocol_counts.get('Kaseikyo', 0):,} | Rust Validated & Encoded |",
        f"| `RCA` | 38,000 | 4000/4000, 24-bit LSB | N/A | {protocol_counts.get('RCA', 0):,} | Rust Validated & Encoded |",
        f"| `Pioneer` | 40,000 | 8500/4225, 32-bit x2 + 26ms gap | N/A | {protocol_counts.get('Pioneer', 0):,} | Rust Validated & Encoded |",
        f"| `Flipper Raw` | 10k-1M | Microsecond mark/space validated <=1024 | N/A | {protocol_counts.get('Raw', 0):,} | Rust Validated |",
        f"| `Broadlink Base64 (0x26 IR)` | 38,000 | Decoded `0x26` ticks (`32.84us`) (`0xB2/0xD7/0xD8` RF excluded) | N/A | {protocol_counts.get('Broadlink-IR', 0):,} | Rust Validated |",
        f"| `Pronto Hex / Girr Raw / ESPHome` | Variable | Pronto `0000` & Girr `<raw>` validated via `ir-core` | N/A | {protocol_counts.get('Pronto', 0) + protocol_counts.get('Girr-Raw', 0) + protocol_counts.get('ESPHome-Raw', 0):,} | Rust Validated |",
        "",
        "## Stateful Full-State AC Protocols (`ir-core::ac_protocols` ID 0..14)",
        "",
        "| ID | Enum | Brands Covered | Preamble / Spec |",
        "|---:|---|---|---|",
        "| 0 | `Lg28` | LG Classic / GE6711 / Standard Split | 8500/4250 us, mark 550, 28-bit MSB + nibble checksum |",
        "| 9 | `Lg2Dual28` | LG Dual Inverter / AKB74955603 / AKB75215403 | 3200/9900 us, mark 480, 28-bit MSB + nibble checksum |",
        "| 1 | `Coolix24` | Midea Coolix / Toshiba Coolix / Sharp Coolix | 4692/4416 us, 24-bit byte+complement |",
        "| 2 | `Gree64` | Gree / Cooper&Hunter / Tosot / Sinclair | 9000/4500 us, 64-bit LSB + nibble checksum |",
        "| 3 | `DaikinArc` | Daikin ARC433 / Inverter Split | 3-frame (5B+8B+19B) + byte-sum checksum |",
        "| 4 | `PanasonicAc` | Panasonic RKR / NKE / DKE | 27-byte Kaseikyo dual-frame + byte-sum |",
        "| 5 | `Mitsubishi144` | Mitsubishi Electric KM/MSZ | 18-byte x2 + byte-sum |",
        "| 6 | `SharpAc` | Sharp Plasmacluster J-Tech | 13-byte LSB + XOR nibble checksum |",
        "| 7 | `SamsungAc` | Samsung AR / Wind-Free | 14-byte dual-section + bitcount checksum |",
        "| 8 | `Tcl112` | TCL / Hisense TAC | 14-byte LSB + checksum |",
        "| 10 | `Midea48` | Midea / Kaysun / Comfee / Lennox | 4480/4480 us, 48-bit MSB + inverted repeat + rev8 checksum |",
        "| 11 | `HaierAc` | Haier HSU07 / Aqua AC | 3000/3000 + 3000/4300, 9-byte MSB + sum mod 256 |",
        "| 12 | `ToshibaAc` | Toshiba RAS / Remote A/B | 4400/4300, 9B/10B MSB + XOR checksum |",
        "| 13 | `FujitsuAc` | Fujitsu / OGeneral AR-RAH2E | 3324/1574, 16B long / 7B short LSB + complement checksum |",
        "| 14 | `Kelvinator64` | Kelvinator / Gree OEM | 9010/4505, dual-block LSB + nibble checksum |",
    ]
    (report_dir / "PROTOCOL_SUPPORT_MATRIX.md").write_text("\n".join(proto_lines) + "\n", encoding="utf-8")

    # DATASET_COVERAGE_REPORT.md
    cov_lines = [
        "# Sprint 06 Unified IR Dataset Coverage Report",
        "",
        f"- **Asset:** `{out_db_gz.as_posix()}` (`{compressed_bytes / 1048576:.2f} MB` gzipped, `{uncompressed_bytes / 1048576:.2f} MB` SQLite)",
        f"- **Accepted Deduplicated Profiles:** `{len(accepted_profiles):,}` community profiles (+ 15 built-in Rust stateful AC engines)",
        f"- **Rust-Validated Signals:** `{total_signals_stored:,}` (`{parsed_compact_signals:,}` parsed toggle/re-encodable + `{raw_frame_signals:,}` raw frames across `{len(frame_cache):,}` unique waveform blobs)",
        f"- **Distinct Normalized Brands:** `{len(brand_set):,}`",
        f"- **Deduplication Collisions Removed:** `{dedup_skipped_sha:,}` exact SHA-256 duplicates + `{dedup_skipped_fp:,}` identical signal-fingerprint duplicates",
        f"- **Invalid / Corrupted Payloads Caught by Rust Validator:** `{sum(rust_err_counts.values()):,}` unique failed payloads (logged in `FAILED_IMPORTS.csv`)",
        "",
        "## Category Breakdown",
        "",
        "| Category | Profiles |",
        "|---|---:|",
    ]
    for ckey, cnt in sorted(category_counts.items(), key=lambda kv: -kv[1]):
        cov_lines.append(f"| `{ckey}` | {cnt:,} |")
    if rust_err_counts:
        cov_lines += ["", "## Top Rust Validation Rejections", "", "| Error | Unique Payloads |", "|---|---:|"]
        for err, cnt in rust_err_counts.most_common():
            cov_lines.append(f"| `{err}` | {cnt:,} |")
    (report_dir / "DATASET_COVERAGE_REPORT.md").write_text("\n".join(cov_lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Build RemotePlus offline Unified IR SQLite database")
    parser.add_argument(
        "--sources-dir",
        default=os.path.join(os.environ.get("TEMP", "/tmp"), "remoteplus_ir_sources"),
        help="Directory holding cloned open-source IR repositories (outside repo root)",
    )
    parser.add_argument(
        "--validator-bin",
        default="native/target/release/validate_catalog.exe" if os.name == "nt" else "native/target/release/validate_catalog",
        help="Compiled Rust ir-core catalog validator binary",
    )
    parser.add_argument(
        "--out-db",
        default="core/remote/src/main/assets/unified_ir_catalog.db.gz",
        help="Output gzipped SQLite asset path",
    )
    parser.add_argument(
        "--report-dir",
        default="output/sprint-06",
        help="Directory for Sprint 06 dataset & license reports",
    )
    args = parser.parse_args()
    build_catalog_and_reports(
        sources_dir=Path(args.sources_dir),
        validator_bin=Path(args.validator_bin),
        out_db_gz=Path(args.out_db),
        report_dir=Path(args.report_dir),
    )


if __name__ == "__main__":
    main()
