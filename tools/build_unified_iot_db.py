#!/usr/bin/env python3
"""
RemotePlus Unified Smart Home IoT Catalog Builder (Sprint 07)

Recursively harvests license-audited Smart Home IoT device profiles across Tuya Local,
TinyTuya, Home Assistant Core, Xiaomi MIoT, SonoffLAN, aioshelly, python-kasa, OpenBeken,
Zigbee2MQTT converters, plus clean-room standard Matter & ESPHome protocol templates.

Outputs:
  - core/iot/src/main/assets/unified_iot_catalog.db.gz
  - output/sprint-07/{DATASET_SOURCES.md, DATASET_MANIFEST.json, DATASET_COVERAGE_REPORT.md,
      DEVICE_CATEGORY_MATRIX.csv, DEVICE_COMPATIBILITY_MATRIX.csv, PROTOCOL_SUPPORT_MATRIX.md,
      CAPABILITY_MAPPING.md, LICENSE_REPORT.md, FAILED_IMPORTS.csv, EXCLUDED_PROFILES.csv}
"""

from __future__ import annotations

import argparse
import ast
import csv
import gzip
import hashlib
import json
import os
import re
import sqlite3
import subprocess
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import yaml

# ---------------------------------------------------------------------------
# License-Audited Registry (Strictly GPL-3.0-or-later Compatible)
# ---------------------------------------------------------------------------

ELIGIBLE_IOT_SOURCES = [
    {
        "repo_key": "make_all_tuya_local",
        "dir_name": "make-all_tuya-local",
        "repo_name": "make-all/tuya-local",
        "repo_url": "https://github.com/make-all/tuya-local",
        "license_spdx": "MIT",
        "attribution": "make-all/tuya-local YAML device & DP mappings (MIT License).",
    },
    {
        "repo_key": "gtbuchanan_tuya_local",
        "dir_name": "gtbuchanan_tuya-local-devices",
        "repo_name": "gtbuchanan/tuya-local-devices",
        "repo_url": "https://github.com/gtbuchanan/tuya-local-devices",
        "license_spdx": "MIT",
        "attribution": "gtbuchanan/tuya-local-devices custom Tuya YAML overlays (MIT License).",
    },
    {
        "repo_key": "jasonacox_tinytuya",
        "dir_name": "jasonacox_tinytuya",
        "repo_name": "jasonacox/tinytuya",
        "repo_url": "https://github.com/jasonacox/tinytuya",
        "license_spdx": "MIT",
        "attribution": "TinyTuya standard device classes and Contrib DP definitions (MIT License).",
    },
    {
        "repo_key": "ha_core_tuya_shelly_tplink",
        "dir_name": "home-assistant_core",
        "repo_name": "home-assistant/core",
        "repo_url": "https://github.com/home-assistant/core",
        "license_spdx": "Apache-2.0",
        "attribution": "Home Assistant Core standard Tuya/Shelly/TP-Link entity schema definitions (Apache-2.0).",
    },
    {
        "repo_key": "al_one_xiaomi_miot",
        "dir_name": "al-one_hass-xiaomi-miot",
        "repo_name": "al-one/hass-xiaomi-miot",
        "repo_url": "https://github.com/al-one/hass-xiaomi-miot",
        "license_spdx": "Apache-2.0",
        "attribution": "al-one/hass-xiaomi-miot local Xiaomi MIoT & MiIO specs (Apache-2.0).",
    },
    {
        "repo_key": "alexxit_sonoff_lan",
        "dir_name": "AlexxIT_SonoffLAN",
        "repo_name": "AlexxIT/SonoffLAN",
        "repo_url": "https://github.com/AlexxIT/SonoffLAN",
        "license_spdx": "MIT",
        "attribution": "AlexxIT/SonoffLAN eWeLink UIID & DIY LAN capabilities (MIT License).",
    },
    {
        "repo_key": "ha_aioshelly",
        "dir_name": "home-assistant-libs_aioshelly",
        "repo_name": "home-assistant-libs/aioshelly",
        "repo_url": "https://github.com/home-assistant-libs/aioshelly",
        "license_spdx": "Apache-2.0",
        "attribution": "home-assistant-libs/aioshelly Gen1-Gen4 model registry (Apache-2.0).",
    },
    {
        "repo_key": "python_kasa",
        "dir_name": "python-kasa_python-kasa",
        "repo_name": "python-kasa/python-kasa",
        "repo_url": "https://github.com/python-kasa/python-kasa",
        "license_spdx": "GPL-3.0-or-later",
        "attribution": "python-kasa Kasa & Tapo capability fixture models (GPL-3.0-or-later).",
    },
    {
        "repo_key": "koenkk_zigbee_herdsman",
        "dir_name": "Koenkk_zigbee-herdsman-converters",
        "repo_name": "Koenkk/zigbee-herdsman-converters",
        "repo_url": "https://github.com/Koenkk/zigbee-herdsman-converters",
        "license_spdx": "MIT",
        "attribution": "Koenkk/zigbee-herdsman-converters Zigbee2MQTT device definitions (MIT License).",
    },
    {
        "repo_key": "openbeken_webapp",
        "dir_name": "OpenBekenIOT_webapp",
        "repo_name": "OpenBekenIOT/webapp",
        "repo_url": "https://github.com/OpenBekenIOT/webapp",
        "license_spdx": "CC-BY-4.0",
        "attribution": "OpenBeken Supported Devices Database (CC-BY-4.0 Attribution).",
    },
    {
        "repo_key": "remoteplus_matter_cleanroom",
        "dir_name": "",
        "repo_name": "RemotePlus Clean-Room Standard Registry",
        "repo_url": "https://github.com/remoteplus/remoteplus",
        "license_spdx": "GPL-3.0-or-later",
        "attribution": "Clean-room Matter standard device types, ESPHome REST/SSE, and MQTT schemas (GPL-3.0-or-later).",
    },
]

EXCLUDED_IOT_SOURCES = [
    ("XiaoMi/ha_xiaomi_home", "Xiaomi Home License (HA-only / Non-Commercial)", "License explicitly forbids using Licensed Work to build separate mobile/web APPs."),
    ("blakadder/templates", "EPL-2.0 (No Exhibit A GPL Secondary License)", "EPL-2.0 without filled Secondary Licenses clause is incompatible with GPL-3.0-or-later distribution."),
    ("dulfer/localtuya-device-datapoints", "NO_LICENSE_FILE", "No open-source license file present in repository."),
    ("prolife86/LocalTuya-Templates", "NO_LICENSE_FILE", "No open-source license file present in repository."),
    ("project-chip/connectedhomeip (data_model/*.xml)", "CSA Restrictive XML Notice", "Connectivity Standards Alliance XML header restricts redistribution/publication and derivative creation outside member use."),
    ("rospogrigio/localtuya", "GPL-3.0 (Ambiguous GPLv3-only vs or-later)", "Skipped in favor of MIT-licensed make-all/tuya-local which supersedes all templates cleanly."),
    ("xZetsubou/hass-localtuya", "GPL-3.0 (Ambiguous GPLv3-only vs or-later)", "Skipped in favor of MIT-licensed make-all/tuya-local + Apache-2.0 home-assistant/core."),
    ("esphome/devices.esphome.io", "GPL-3.0 (Ambiguous GPLv3-only package.json)", "Skipped static templates; ESPHome live NSD/REST/SSE entity discovery runs dynamically without static dataset cloning."),
]

# Category ordering & labels (aligned with DeviceCategory enum)
IOT_CATEGORIES_META: dict[str, tuple[str, str, int, int]] = {
    "SMART_PLUG": ("Smart Plug", "Colokan Pintar", 1, 0),
    "SMART_BULB": ("Smart Bulb / LED", "Lampu Pintar", 2, 0),
    "SMART_SWITCH": ("Smart Switch / Relay", "Saklar Pintar", 3, 0),
    "SMART_STRIP": ("Smart Power Strip", "Stopkontak Pintar", 4, 0),
    "AC": ("Smart Air Conditioner", "AC Pintar", 5, 0),
    "SMART_THERMOSTAT": ("Thermostat / Climate", "Termostat", 6, 0),
    "SMART_CURTAIN": ("Curtain / Blinds", "Tirai Pintar", 7, 0),
    "FAN": ("Smart Fan", "Kipas Pintar", 8, 0),
    "AIR_PURIFIER": ("Air Purifier", "Pemurni Udara", 9, 0),
    "EXT_HUMIDIFIER": ("Humidifier / Dehumidifier", "Pelembap Udara", 10, 0),
    "ROBOT_VACUUM": ("Robot Vacuum", "Robot Penyedot Debu", 11, 0),
    "SENSOR_TEMP": ("Temp & Humidity Sensor", "Sensor Suhu", 12, 0),
    "SENSOR_MOTION": ("Motion / Presence Sensor", "Sensor Gerak", 13, 0),
    "SENSOR_CONTACT": ("Door / Contact Sensor", "Sensor Pintu", 14, 0),
    "SENSOR_MULTI": ("Environmental / Multi Sensor", "Sensor Lingkungan", 15, 0),
    "CAMERA": ("Smart Camera / Doorbell", "Kamera Pintar", 16, 0),
    "SMART_IR_BRIDGE": ("Smart IR / RF Bridge", "Bridge IR Pintar", 17, 0),
    "IOT_GATEWAY": ("Smart Gateway / Hub", "Hub / Gateway Lokal", 18, 0),
    "SMART_PUMP": ("Smart Pump", "Pompa Pintar", 19, 1),
    "WATER_HEATER": ("Water Heater / Boiler", "Pemanas Air", 20, 1),
    "SMART_DOOR_LOCK": ("Smart Door Lock", "Kunci Pintu Pintar", 21, 1),
    "SMART_GARAGE_DOOR": ("Garage / Gate Opener", "Pintu Garasi", 22, 1),
    "SMART_OVEN": ("Smart Oven / Kitchen", "Oven Pintar", 23, 1),
    "SMART_CIRCUIT_BREAKER": ("Circuit Breaker / Meter", "Pemutus Arus MCB", 24, 1),
    "SMART_GAS_VALVE": ("Gas / Water Valve", "Katup Gas / Air", 25, 1),
    "EV_CHARGER": ("EV Charger", "Pengisi Daya EV", 26, 1),
    "CUSTOM": ("Other Smart IoT", "Perangkat IoT Lainnya", 99, 0),
}

# Capability bitflags matching DeviceCapability enum names in SmartHomeModels.kt
CAP_POWER = 1 << 0
CAP_BRIGHTNESS = 1 << 1
CAP_COLOR_TEMP = 1 << 2
CAP_RGB = 1 << 3
CAP_ENERGY_W = 1 << 4
CAP_ENERGY_V = 1 << 5
CAP_ENERGY_MA = 1 << 6
CAP_ENERGY_KWH = 1 << 7
CAP_TARGET_TEMP = 1 << 8
CAP_CURRENT_TEMP = 1 << 9
CAP_HUMIDITY = 1 << 10
CAP_FAN_SPEED = 1 << 11
CAP_COVER_POS = 1 << 12
CAP_LOCK_CTRL = 1 << 13
CAP_VACUUM_CTRL = 1 << 14
CAP_MOTION = 1 << 15
CAP_CONTACT = 1 << 16
CAP_CHILD_LOCK = 1 << 17
CAP_COUNTDOWN = 1 << 18

HIGH_RISK_CATS = {
    "SMART_DOOR_LOCK",
    "SMART_GARAGE_DOOR",
    "SMART_OVEN",
    "WATER_HEATER",
    "SMART_CIRCUIT_BREAKER",
    "SMART_GAS_VALVE",
    "EV_CHARGER",
    "SMART_PUMP",
}

PROTOCOL_ENDPOINTS = [
    ("TUYA_LAN", 6668, "UDP 6666/6667 + manual IP", "localKey (16B secret in Keystore)", "LOCAL_DIRECT"),
    ("SHELLY_LOCAL", 80, "mDNS _shelly._tcp / HTTP RPC", "Optional HTTP digest / RPC password", "LOCAL_DIRECT"),
    ("TASMOTA_OPENBEKEN_HTTP", 80, "mDNS _http._tcp / HTTP /cm", "Optional WebAdmin password", "LOCAL_DIRECT"),
    ("ESPHOME_LOCAL", 80, "mDNS _esphomelib._tcp / SSE", "Optional Noise PSK / Web auth", "LOCAL_DIRECT"),
    ("KASA_LOCAL_XOR", 9999, "UDP 9999 XOR broadcast", "None (legacy unencrypted local)", "LOCAL_DIRECT"),
    ("TAPO_KLAP_BOUNDARY", 80, "HTTP /app handshake", "TP-Link KLAP auth (boundary)", "HONEST_BOUNDARY"),
    ("SONOFF_LAN_DIY", 8081, "mDNS _ewelink._tcp / HTTP 8081", "DIY Mode / eWeLink devicekey", "LOCAL_DIRECT"),
    ("XIAOMI_MIIO_LOCAL", 54321, "UDP 54321 helo / MIoT", "32-hex MiIO device token in Keystore", "LOCAL_DIRECT"),
    ("MQTT_LOCAL", 1883, "Broker host / mDNS _mqtt._tcp", "Broker username/password in Keystore", "LOCAL_DIRECT"),
    ("ZIGBEE2MQTT_BRIDGE", 1883, "MQTT zigbee2mqtt/bridge/devices", "Requires Zigbee coordinator + Z2M", "GATEWAY_OR_BRIDGE"),
    ("HOME_ASSISTANT_LOCAL", 8123, "mDNS _home-assistant._tcp / REST+WS", "HA Long-Lived Access Token in Keystore", "LOCAL_DIRECT"),
    ("MATTER_COMMISSIONING", 5540, "mDNS _matter._tcp / MT: QR", "Android Matter / GPS / Thread BR", "HYBRID_BOUNDARY"),
    ("GOOGLE_HOME_ECOSYSTEM", 443, "Google Home SDK check", "Authorized Google Play Home SDK", "HONEST_BOUNDARY"),
    ("TUYA_CLOUD_API", 443, "User-supplied Tuya OpenAPI creds", "No embedded client secret in APK", "HONEST_BOUNDARY"),
]


@dataclass
class EntitySpec:
    seq_index: int
    entity_key: str
    entity_type: str
    dp_id: int | None
    data_type: str
    access_mode: str  # "rw" or "ro"
    scale_factor: float = 1.0
    min_value: float | None = None
    max_value: float | None = None
    step_value: float | None = None
    unit: str = ""
    enum_values: list[str] = field(default_factory=list)
    mapping: dict[str, Any] = field(default_factory=dict)


@dataclass
class IotProfileCandidate:
    profile_key: str
    category_key: str
    manufacturer_name: str
    model_name: str
    protocol_family: str
    transport_type: str
    local_control_support: str
    gateway_required: bool
    capability_flags: int
    entities: list[EntitySpec]
    repo_key: str
    source_path: str
    license_spdx: str
    extra_meta: dict[str, Any] = field(default_factory=dict)


def normalize_manufacturer(raw: str) -> str:
    clean = re.sub(r"\s+", " ", raw.replace("_", " ").strip())
    if not clean:
        return "Generic"
    low = clean.lower()
    aliases = {
        "tuya": "Tuya",
        "xiaomi": "Xiaomi",
        "lumi": "Aqara / Lumi",
        "aqara": "Aqara",
        "yeelight": "Yeelight",
        "roborock": "Roborock",
        "zhimi": "Smartmi / Zhimi",
        "chuangmi": "Chuangmi",
        "dreame": "Dreame",
        "sonoff": "Sonoff",
        "itead": "Sonoff / ITEAD",
        "shelly": "Shelly",
        "allterco": "Shelly",
        "tp-link": "TP-Link Kasa",
        "tplink": "TP-Link Kasa",
        "kasa": "TP-Link Kasa",
        "tapo": "TP-Link Tapo",
        "esphome": "ESPHome",
        "openbeken": "OpenBeken",
        "matter": "Matter Standard",
        "moes": "MOES",
        "zemismart": "Zemismart",
        "blitzwolf": "BlitzWolf",
        "nedis": "Nedis",
        "govee": "Govee",
        "bardi": "Bardi",
        "krisbow": "Krisbow Sync",
        "hannochs": "Hannochs Smart",
        "ikea": "IKEA",
        "philips": "Philips Hue / WiZ",
        "signify": "Philips Hue",
        "sonos": "Sonos",
        "athom": "Athom",
    }
    for k, v in aliases.items():
        if low == k or low.startswith(f"{k} "):
            return v
    if clean.islower() or clean.isupper():
        return clean.title()
    return clean


def git_commit_sha(repo_dir: Path) -> str:
    try:
        out = subprocess.check_output(["git", "-C", str(repo_dir), "rev-parse", "HEAD"], stderr=subprocess.DEVNULL)
        return out.decode().strip()
    except Exception:
        return "cleanroom"


def classify_category_from_text(hint: str, entities_text: str = "") -> str:
    txt = f"{hint} {entities_text}".lower()
    if any(k in txt for k in ("doorbell", "camera", "ptz", "rtsp", "ipc")):
        return "CAMERA"
    if any(k in txt for k in ("door_lock", "door lock", "smart lock", "lock", "fingerprint lock")):
        return "SMART_DOOR_LOCK"
    if any(k in txt for k in ("garage", "gate opener", "garage_door")):
        return "SMART_GARAGE_DOOR"
    if any(k in txt for k in ("breaker", "mcb", "circuit_breaker", "earu", "dds238", "energy meter", "din rail")):
        return "SMART_CIRCUIT_BREAKER"
    if any(k in txt for k in ("ev_charger", "evse", "wallbox", "ev charger")):
        return "EV_CHARGER"
    if any(k in txt for k in ("gas_valve", "water_valve", "valve", "shutoff")):
        return "SMART_GAS_VALVE"
    if any(k in txt for k in ("oven", "air_fryer", "fryer", "sous vide", "kettle", "coffee")):
        return "SMART_OVEN"
    if any(k in txt for k in ("water_heater", "boiler", "geyser", "towelrail")):
        return "WATER_HEATER"
    if any(k in txt for k in ("pump", "pompa", "irrigation")):
        return "SMART_PUMP"
    if any(k in txt for k in ("vacuum", "sweeper", "mop")):
        return "ROBOT_VACUUM"
    if any(k in txt for k in ("thermostat", "trv", "radiator", "underfloor")):
        return "SMART_THERMOSTAT"
    if any(k in txt for k in ("aircondition", "air_condition", "heat_pump", "climate", "ac_", "split ac")):
        return "AC"
    if any(k in txt for k in ("purifier", "airfresh")):
        return "AIR_PURIFIER"
    if any(k in txt for k in ("humidifier", "dehumidifier", "diffuser", "aromatherapy")):
        return "EXT_HUMIDIFIER"
    if any(k in txt for k in ("curtain", "blind", "cover", "roller", "shutter", "motor.kz")):
        return "SMART_CURTAIN"
    if any(k in txt for k in ("power_strip", "power strip", "extension", "2gang", "3gang", "4gang", "dualr3", "4ch", "strip")):
        if "switch" in txt and "outlet" not in txt and "plug" not in txt and "strip" not in txt:
            return "SMART_SWITCH"
        return "SMART_STRIP"
    if any(k in txt for k in ("bulb", "light", "dimmer", "rgb", "led_strip", "downlight", "lamp", "candle")):
        return "SMART_BULB"
    if any(k in txt for k in ("plug", "socket", "outlet", "sp1", "shplg", "ep10", "hs100", "hs110", "kp115", "s31")):
        return "SMART_PLUG"
    if any(k in txt for k in ("switch", "relay", "basic", "mini", "shelly1", "shellyplus1")):
        return "SMART_SWITCH"
    if any(k in txt for k in ("fan", "ceiling_fan")):
        return "FAN"
    if any(k in txt for k in ("ir_", "irremote", "universal_remote", "remote_control")):
        return "SMART_IR_BRIDGE"
    if any(k in txt for k in ("gateway", "hub", "bridge", "coordinator")):
        return "IOT_GATEWAY"
    if any(k in txt for k in ("door_sensor", "contact", "window_sensor", "magnet")):
        return "SENSOR_CONTACT"
    if any(k in txt for k in ("motion", "pir", "presence", "occupancy", "mmwave")):
        return "SENSOR_MOTION"
    if any(k in txt for k in ("temperature", "humidity", "thermometer", "hygrometer", "th10", "th16")):
        return "SENSOR_TEMP"
    if any(k in txt for k in ("sensor", "smoke", "leak", "flood", "gas_detector", "air_quality", "co2", "pm25")):
        return "SENSOR_MULTI"
    return "CUSTOM"


def infer_capabilities_from_entities(category_key: str, entities: list[EntitySpec], extra_text: str = "") -> int:
    flags = 0
    low = extra_text.lower()
    for e in entities:
        ek = f"{e.entity_key} {e.entity_type} {e.unit}".lower()
        if e.entity_type in ("switch", "outlet", "light", "climate", "fan", "humidifier", "siren", "water_heater") or "switch" in ek or "power" == ek:
            flags |= CAP_POWER
        if "bright" in ek:
            flags |= CAP_BRIGHTNESS
        if "color_temp" in ek or "kelvin" in ek or e.unit.lower() in ("k", "mired"):
            flags |= CAP_COLOR_TEMP
        if "rgb" in ek or "colour" in ek or "color" == e.entity_key:
            flags |= CAP_RGB
        if e.unit == "W" or "cur_power" in ek or ("power" in ek and e.access_mode == "ro"):
            flags |= CAP_ENERGY_W
        if e.unit == "V" or "voltage" in ek:
            flags |= CAP_ENERGY_V
        if e.unit in ("mA", "A") or "current" in ek:
            flags |= CAP_ENERGY_MA
        if e.unit in ("kWh", "Wh") or "energy" in ek:
            flags |= CAP_ENERGY_KWH
        if "temperature" in ek and e.access_mode == "rw":
            flags |= CAP_TARGET_TEMP
        if "temp" in ek and e.access_mode == "ro":
            flags |= CAP_CURRENT_TEMP
        if "humidity" in ek:
            flags |= CAP_HUMIDITY
        if "fan" in ek or "speed" in ek:
            flags |= CAP_FAN_SPEED
        if e.entity_type == "cover" or "position" in ek or "curtain" in ek:
            flags |= CAP_COVER_POS
        if e.entity_type == "lock" or "lock" in ek:
            flags |= CAP_LOCK_CTRL
        if e.entity_type == "vacuum" or "vacuum" in ek:
            flags |= CAP_VACUUM_CTRL
        if "motion" in ek or "occupancy" in ek:
            flags |= CAP_MOTION
        if "contact" in ek or "door" in ek:
            flags |= CAP_CONTACT
        if "child_lock" in ek:
            flags |= CAP_CHILD_LOCK
        if "timer" in ek or "countdown" in ek:
            flags |= CAP_COUNTDOWN
    if category_key in ("SMART_PLUG", "SMART_SWITCH", "SMART_STRIP", "SMART_BULB", "SMART_PUMP"):
        flags |= CAP_POWER
    if "emeter" in low or "power_mw" in low or "energy" in low:
        flags |= (CAP_ENERGY_W | CAP_ENERGY_V | CAP_ENERGY_MA | CAP_ENERGY_KWH)
    return flags


def parse_tuya_local_yaml_repo(
    repo_dir: Path,
    repo_key: str,
    yaml_subpath: str,
    failed_rows: list[list[str]],
) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    search_root = repo_dir / yaml_subpath
    if not search_root.exists():
        return results
    for path in sorted(search_root.rglob("*.yaml")):
        rel = path.relative_to(repo_dir).as_posix()
        try:
            doc = yaml.safe_load(path.read_text(encoding="utf-8"))
        except Exception as ex:
            failed_rows.append([repo_key, rel, f"YAML_PARSE_ERROR: {str(ex)[:120]}"])
            continue
        if not isinstance(doc, dict) or not doc.get("entities"):
            continue
        name = str(doc.get("name") or path.stem.replace("_", " ")).strip()
        products = doc.get("products") or []
        product_ids = [str(p.get("id", "")).strip() for p in products if isinstance(p, dict) and p.get("id")]
        first_mfr = ""
        first_model = ""
        if products and isinstance(products[0], dict):
            first_mfr = str(products[0].get("manufacturer") or "").strip()
            first_model = str(products[0].get("model") or "").strip()

        raw_prefix = path.stem.split("_")[0] if "_" in path.stem else ""
        if not first_mfr:
            if raw_prefix and raw_prefix.isalpha() and len(raw_prefix) >= 3 and raw_prefix.lower() not in {"mini", "smart", "dual", "wifi", "plug", "bulb"}:
                first_mfr = raw_prefix
            else:
                first_mfr = "Tuya"
        manufacturer = normalize_manufacturer(first_mfr)
        model_name = first_model or name or path.stem.replace("_", " ")

        entities: list[EntitySpec] = []
        seq = 0
        ent_keywords: list[str] = []
        for ent in doc.get("entities", []):
            if not isinstance(ent, dict):
                continue
            ent_type = str(ent.get("entity") or "sensor").strip()
            ent_class = str(ent.get("class") or "").strip()
            ent_tkey = str(ent.get("translation_key") or "").strip()
            ent_keywords.extend([ent_type, ent_class, ent_tkey])
            dps_list = ent.get("dps") or []
            if not isinstance(dps_list, list):
                continue
            for dp in dps_list:
                if not isinstance(dp, dict) or dp.get("id") is None:
                    continue
                try:
                    dp_id = int(dp["id"])
                except Exception:
                    continue
                dp_name = str(dp.get("name") or ent_tkey or ent_type).strip()
                dp_type = str(dp.get("type") or "string").strip()
                ro = bool(dp.get("readonly", False))
                unit = str(dp.get("unit") or "").strip()
                rng = dp.get("range") if isinstance(dp.get("range"), dict) else {}
                min_v = float(rng["min"]) if isinstance(rng.get("min"), (int, float)) else None
                max_v = float(rng["max"]) if isinstance(rng.get("max"), (int, float)) else None
                mapping_list = dp.get("mapping") if isinstance(dp.get("mapping"), list) else []
                scale = 1.0
                enums: list[str] = []
                mapping_dict: dict[str, Any] = {}
                for m in mapping_list:
                    if not isinstance(m, dict):
                        continue
                    if isinstance(m.get("scale"), (int, float)) and m["scale"] != 0:
                        scale = float(m["scale"])
                    if "dps_val" in m and "value" in m:
                        mapping_dict[str(m["dps_val"])] = m["value"]
                        enums.append(str(m["value"]))
                    elif "value" in m:
                        enums.append(str(m["value"]))
                    if isinstance(m.get("step"), (int, float)):
                        pass
                step_v = None
                for m in mapping_list:
                    if isinstance(m, dict) and isinstance(m.get("step"), (int, float)):
                        step_v = float(m["step"])
                key_label = ent_tkey or ent_class or dp_name
                entities.append(
                    EntitySpec(
                        seq_index=seq,
                        entity_key=f"{ent_type}_{key_label}_{dp_id}",
                        entity_type=ent_type,
                        dp_id=dp_id,
                        data_type=dp_type,
                        access_mode="ro" if ro else "rw",
                        scale_factor=scale,
                        min_value=min_v,
                        max_value=max_v,
                        step_value=step_v,
                        unit=unit,
                        enum_values=enums[:24],
                        mapping=mapping_dict,
                    )
                )
                seq += 1

        if not entities:
            continue
        is_gateway = any(k in f"{name} {rel}".lower() for k in ("zigbee", "subdevice", "ble_mesh", "gateway"))
        cat = classify_category_from_text(f"{name} {path.stem}", " ".join(ent_keywords))
        cap_flags = infer_capabilities_from_entities(cat, entities, name)
        results.append(
            IotProfileCandidate(
                profile_key=f"tuyalocal_{path.stem.lower()}",
                category_key=cat,
                manufacturer_name=manufacturer,
                model_name=f"{name} ({model_name})" if model_name.lower() != name.lower() else name,
                protocol_family="TUYA_LAN",
                transport_type="TUYA_LAN",
                local_control_support="GATEWAY_OR_BRIDGE" if is_gateway else "DIRECT_LOCAL_KEY",
                gateway_required=is_gateway,
                capability_flags=cap_flags,
                entities=entities,
                repo_key=repo_key,
                source_path=rel,
                license_spdx="MIT",
                extra_meta={"productIds": product_ids[:8]},
            )
        )
    return results


def parse_tinytuya_repo(repo_dir: Path) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    # Core device classes + Contrib files
    spec_defs = [
        ("OutletDevice", "SMART_PLUG", "TinyTuya Standard Smart Plug / Outlet", [EntitySpec(0, "switch_1", "switch", 1, "boolean", "rw"), EntitySpec(1, "countdown_1", "number", 9, "integer", "rw", min_value=0, max_value=86400, unit="s"), EntitySpec(2, "cur_current", "sensor", 18, "integer", "ro", unit="mA"), EntitySpec(3, "cur_power", "sensor", 19, "integer", "ro", scale_factor=10.0, unit="W"), EntitySpec(4, "cur_voltage", "sensor", 20, "integer", "ro", scale_factor=10.0, unit="V")], "tinytuya/OutletDevice.py"),
        ("BulbDevice", "SMART_BULB", "TinyTuya RGBCW Bulb (v1/Type B DPs)", [EntitySpec(0, "switch_led", "light", 20, "boolean", "rw"), EntitySpec(1, "work_mode", "select", 21, "string", "rw", enum_values=["white", "colour", "scene", "music"]), EntitySpec(2, "bright_value", "number", 22, "integer", "rw", min_value=10, max_value=1000), EntitySpec(3, "temp_value", "number", 23, "integer", "rw", min_value=0, max_value=1000, unit="K"), EntitySpec(4, "colour_data", "string", 24, "string", "rw")], "tinytuya/BulbDevice.py"),
        ("CoverDevice", "SMART_CURTAIN", "TinyTuya Curtain / Roller Blind", [EntitySpec(0, "control", "cover", 1, "string", "rw", enum_values=["open", "stop", "close"]), EntitySpec(1, "percent_control", "number", 2, "integer", "rw", min_value=0, max_value=100, unit="%"), EntitySpec(2, "percent_state", "sensor", 3, "integer", "ro", unit="%")], "tinytuya/CoverDevice.py"),
    ]
    for slug, cat, title, ents, src_rel in spec_defs:
        if (repo_dir / src_rel).exists():
            results.append(
                IotProfileCandidate(
                    profile_key=f"tinytuya_{slug.lower()}",
                    category_key=cat,
                    manufacturer_name="Tuya",
                    model_name=title,
                    protocol_family="TUYA_LAN",
                    transport_type="TUYA_LAN",
                    local_control_support="DIRECT_LOCAL_KEY",
                    gateway_required=False,
                    capability_flags=infer_capabilities_from_entities(cat, ents, title),
                    entities=ents,
                    repo_key="jasonacox_tinytuya",
                    source_path=src_rel,
                    license_spdx="MIT",
                )
            )
    contrib_dir = repo_dir / "tinytuya" / "Contrib"
    if contrib_dir.exists():
        for pyf in sorted(contrib_dir.glob("*Device.py")):
            rel = pyf.relative_to(repo_dir).as_posix()
            title = re.sub(r"([A-Z])", r" \1", pyf.stem.replace("Device", "")).strip()
            cat = classify_category_from_text(title)
            ents = [EntitySpec(0, "switch", "switch", 1, "boolean", "rw")]
            results.append(
                IotProfileCandidate(
                    profile_key=f"tinytuya_contrib_{pyf.stem.lower()}",
                    category_key=cat,
                    manufacturer_name="Tuya",
                    model_name=f"TinyTuya {title}",
                    protocol_family="TUYA_LAN",
                    transport_type="TUYA_LAN",
                    local_control_support="DIRECT_LOCAL_KEY",
                    gateway_required=False,
                    capability_flags=infer_capabilities_from_entities(cat, ents, title),
                    entities=ents,
                    repo_key="jasonacox_tinytuya",
                    source_path=rel,
                    license_spdx="MIT",
                )
            )
    return results


def parse_aioshelly_repo(repo_dir: Path) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    const_py = repo_dir / "aioshelly" / "const.py"
    if not const_py.exists():
        return results
    text = const_py.read_text(encoding="utf-8", errors="ignore")
    # Match MODEL_* = "..." lines
    model_consts = dict(re.findall(r'^(MODEL_[A-Z0-9_]+)\s*=\s*"([^"]+)"', text, flags=re.M))
    # Match ShellyDevice(model=..., name=..., gen=...) entries
    dev_blocks = re.findall(
        r'model=(MODEL_[A-Z0-9_]+|"[^"]+").*?name="([^"]+)".*?(?:gen=(GEN\d|\d+))?',
        text,
        flags=re.S,
    )
    seen = set()
    for mod_ref, name, gen in dev_blocks:
        mod_code = model_consts.get(mod_ref, mod_ref.strip('"'))
        if mod_code in seen:
            continue
        seen.add(mod_code)
        cat = classify_category_from_text(f"{name} {mod_code}")
        is_rpc = "GEN2" in gen or "GEN3" in gen or "GEN4" in gen or mod_code.startswith("SN") or "Plus" in name or "Pro" in name
        ents = [EntitySpec(0, "relay_0" if cat in ("SMART_PLUG", "SMART_SWITCH", "SMART_STRIP") else cat.lower(), cat.lower(), None, "rpc" if is_rpc else "http_rest", "rw")]
        if cat in ("SMART_PLUG", "SMART_CIRCUIT_BREAKER") or "PM" in name or "EM" in name:
            ents.append(EntitySpec(1, "apower", "sensor", None, "float", "ro", unit="W"))
            ents.append(EntitySpec(2, "voltage", "sensor", None, "float", "ro", unit="V"))
            ents.append(EntitySpec(3, "aenergy_total", "sensor", None, "float", "ro", unit="Wh"))
        results.append(
            IotProfileCandidate(
                profile_key=f"shelly_{re.sub(r'[^a-z0-9]+', '_', mod_code.lower()).strip('_')}",
                category_key=cat,
                manufacturer_name="Shelly",
                model_name=f"{name} ({mod_code})",
                protocol_family="SHELLY_LOCAL",
                transport_type="SHELLY_HTTP_RPC",
                local_control_support="DIRECT_LOCAL",
                gateway_required=False,
                capability_flags=infer_capabilities_from_entities(cat, ents, name),
                entities=ents,
                repo_key="ha_aioshelly",
                source_path="aioshelly/const.py",
                license_spdx="Apache-2.0",
                extra_meta={"rpcGen2Plus": is_rpc, "modelCode": mod_code},
            )
        )
    # Fallback parse MODEL_ constants missed by block regex
    for const_name, mod_code in model_consts.items():
        if mod_code in seen:
            continue
        clean = const_name.removeprefix("MODEL_").replace("_", " ").title()
        cat = classify_category_from_text(clean)
        ents = [EntitySpec(0, "relay_0", "switch", None, "http_rpc", "rw")]
        results.append(
            IotProfileCandidate(
                profile_key=f"shelly_{re.sub(r'[^a-z0-9]+', '_', mod_code.lower()).strip('_')}",
                category_key=cat,
                manufacturer_name="Shelly",
                model_name=f"Shelly {clean} ({mod_code})",
                protocol_family="SHELLY_LOCAL",
                transport_type="SHELLY_HTTP_RPC",
                local_control_support="DIRECT_LOCAL",
                gateway_required=False,
                capability_flags=infer_capabilities_from_entities(cat, ents, clean),
                entities=ents,
                repo_key="ha_aioshelly",
                source_path="aioshelly/const.py",
                license_spdx="Apache-2.0",
                extra_meta={"rpcGen2Plus": mod_code.startswith("SN"), "modelCode": mod_code},
            )
        )
    return results


def parse_xiaomi_miot_repo(repo_dir: Path) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    local_py = repo_dir / "custom_components" / "xiaomi_miot" / "core" / "miot_local_devices.py"
    if not local_py.exists():
        return results
    text = local_py.read_text(encoding="utf-8", errors="ignore")
    models = re.findall(r"'([a-z0-9_]+\.[a-z0-9_]+\.[a-z0-9_.-]+)'", text)
    seen = set()
    for m in models:
        if m in seen:
            continue
        seen.add(m)
        parts = m.split(".")
        mfr = normalize_manufacturer(parts[0])
        cat = classify_category_from_text(parts[1] + " " + parts[2])
        ents = [EntitySpec(0, "power", cat.lower(), None, "miot_prop", "rw")]
        if cat == "SMART_BULB":
            ents.append(EntitySpec(1, "brightness", "number", None, "integer", "rw", min_value=1, max_value=100, unit="%"))
            ents.append(EntitySpec(2, "color_temperature", "number", None, "integer", "rw", min_value=2700, max_value=6500, unit="K"))
        elif cat == "SMART_CURTAIN":
            ents.append(EntitySpec(1, "target_position", "number", None, "integer", "rw", min_value=0, max_value=100, unit="%"))
        elif cat == "AC" or cat == "SMART_THERMOSTAT":
            ents.append(EntitySpec(1, "target_temperature", "number", None, "float", "rw", min_value=16, max_value=30, unit="C"))
        results.append(
            IotProfileCandidate(
                profile_key=f"xiaomi_miot_{re.sub(r'[^a-z0-9]+', '_', m.lower())}",
                category_key=cat,
                manufacturer_name=mfr,
                model_name=m,
                protocol_family="XIAOMI_MIIO_LOCAL",
                transport_type="XIAOMI_MIIO",
                local_control_support="LOCAL_TOKEN_REQUIRED",
                gateway_required=False,
                capability_flags=infer_capabilities_from_entities(cat, ents, m),
                entities=ents,
                repo_key="al_one_xiaomi_miot",
                source_path="custom_components/xiaomi_miot/core/miot_local_devices.py",
                license_spdx="Apache-2.0",
                extra_meta={"miotModel": m},
            )
        )
    return results


def parse_sonoff_lan_repo(repo_dir: Path) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    dev_py = repo_dir / "custom_components" / "sonoff" / "core" / "devices.py"
    if not dev_py.exists():
        return results
    text = dev_py.read_text(encoding="utf-8", errors="ignore")
    # Extract DEVICES dictionary keys and body
    idx = text.find("DEVICES = {")
    if idx < 0:
        return results
    block = text[idx:]
    entries = re.findall(r"(?:#\s*([^\n]+)\n\s*)?(\d+)\s*:\s*([^\n]+)", block)
    seen = set()
    for comment, uiid, spec_line in entries:
        if uiid in seen:
            continue
        seen.add(uiid)
        hint = f"{comment} {spec_line}"
        cat = classify_category_from_text(hint)
        if "SPEC_2CH" in spec_line or "SPEC_3CH" in spec_line or "SPEC_4CH" in spec_line:
            cat = "SMART_STRIP"
        elif "SPEC_SWITCH" in spec_line or "Switch" in spec_line:
            cat = "SMART_PLUG" if "pow" in hint.lower() or "plug" in hint.lower() else "SMART_SWITCH"
        label = (comment or f"eWeLink UIID {uiid}").strip()
        ents = [EntitySpec(0, "switch", "switch", None, "ewelink_param", "rw")]
        if "power" in hint.lower() or "POW" in label:
            ents.append(EntitySpec(1, "power", "sensor", None, "float", "ro", unit="W"))
            ents.append(EntitySpec(2, "voltage", "sensor", None, "float", "ro", unit="V"))
            ents.append(EntitySpec(3, "current", "sensor", None, "float", "ro", unit="A"))
        results.append(
            IotProfileCandidate(
                profile_key=f"sonoff_uiid_{uiid}",
                category_key=cat,
                manufacturer_name="Sonoff",
                model_name=f"{label} (UIID {uiid})",
                protocol_family="SONOFF_LAN_DIY",
                transport_type="SONOFF_DIY",
                local_control_support="DIRECT_LOCAL",
                gateway_required="zigbee" in hint.lower() or "XZB" in spec_line,
                capability_flags=infer_capabilities_from_entities(cat, ents, hint),
                entities=ents,
                repo_key="alexxit_sonoff_lan",
                source_path="custom_components/sonoff/core/devices.py",
                license_spdx="MIT",
                extra_meta={"uiid": int(uiid)},
            )
        )
    return results


def parse_python_kasa_repo(repo_dir: Path, failed_rows: list[list[str]]) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    fix_dir = repo_dir / "tests" / "fixtures"
    if not fix_dir.exists():
        return results
    seen_models = set()
    for path in sorted(fix_dir.rglob("*.json")):
        rel = path.relative_to(repo_dir).as_posix()
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except Exception as ex:
            failed_rows.append(["python_kasa", rel, f"JSON_ERROR: {str(ex)[:100]}"])
            continue
        if not isinstance(data, dict):
            continue
        sysinfo = (data.get("system") or {}).get("get_sysinfo") or {}
        if not isinstance(sysinfo, dict):
            continue
        model = str(sysinfo.get("model") or path.stem.split("_")[0]).strip()
        if not model or model in seen_models:
            continue
        seen_models.add(model)
        dev_name = str(sysinfo.get("dev_name") or model).strip()
        mic_type = str(sysinfo.get("mic_type") or "").strip()
        feature = str(sysinfo.get("feature") or "").strip()
        is_tapo = "smart" in rel.lower() or model.startswith(("P1", "P3", "L5", "L9", "HS", "KP", "EP", "KL")) and "tapo" in dev_name.lower()
        cat = classify_category_from_text(f"{model} {dev_name} {mic_type}")
        ents = [EntitySpec(0, "relay_state", cat.lower(), None, "json", "rw")]
        if "emeter" in data or "ENE" in feature:
            ents.append(EntitySpec(1, "power_mw", "sensor", None, "integer", "ro", scale_factor=1000.0, unit="W"))
            ents.append(EntitySpec(2, "voltage_mv", "sensor", None, "integer", "ro", scale_factor=1000.0, unit="V"))
            ents.append(EntitySpec(3, "current_ma", "sensor", None, "integer", "ro", unit="mA"))
        if sysinfo.get("is_dimmable"):
            ents.append(EntitySpec(4, "brightness", "number", None, "integer", "rw", min_value=1, max_value=100, unit="%"))
        if sysinfo.get("is_color"):
            ents.append(EntitySpec(5, "hsv", "string", None, "json", "rw"))
        if sysinfo.get("is_variable_color_temp"):
            ents.append(EntitySpec(6, "color_temp", "number", None, "integer", "rw", min_value=2500, max_value=9000, unit="K"))

        proto_family = "TAPO_KLAP_BOUNDARY" if is_tapo else "KASA_LOCAL_XOR"
        support = "HONEST_BOUNDARY" if is_tapo else "DIRECT_LOCAL"
        results.append(
            IotProfileCandidate(
                profile_key=f"kasa_{re.sub(r'[^a-z0-9]+', '_', model.lower()).strip('_')}",
                category_key=cat,
                manufacturer_name="TP-Link Tapo" if is_tapo else "TP-Link Kasa",
                model_name=f"{model} ({dev_name})",
                protocol_family=proto_family,
                transport_type="KASA_TCP_9999",
                local_control_support=support,
                gateway_required=False,
                capability_flags=infer_capabilities_from_entities(cat, ents, f"{dev_name} {feature}"),
                entities=ents,
                repo_key="python_kasa",
                source_path=rel,
                license_spdx="GPL-3.0-or-later",
                extra_meta={"micType": mic_type, "feature": feature},
            )
        )
    return results


def parse_koenkk_zigbee_repo(repo_dir: Path) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    dev_dir = repo_dir / "src" / "devices"
    if not dev_dir.exists():
        return results
    obj_pat = re.compile(
        r"""model\s*:\s*["']([^"']+)["']\s*,\s*vendor\s*:\s*["']([^"']+)["']\s*,\s*description\s*:\s*["']([^"']+)["']""",
        flags=re.S,
    )
    alt_pat = re.compile(
        r"""vendor\s*:\s*["']([^"']+)["']\s*,\s*model\s*:\s*["']([^"']+)["']\s*,\s*description\s*:\s*["']([^"']+)["']""",
        flags=re.S,
    )
    seen = set()
    for tsf in sorted(dev_dir.glob("*.ts")):
        rel = tsf.relative_to(repo_dir).as_posix()
        txt = tsf.read_text(encoding="utf-8", errors="ignore")
        matches = [(m, v, d) for (m, v, d) in obj_pat.findall(txt)] + [(m, v, d) for (v, m, d) in alt_pat.findall(txt)]
        for model, vendor, desc in matches:
            key = f"{vendor.lower()}::{model.lower()}"
            if key in seen:
                continue
            seen.add(key)
            cat = classify_category_from_text(f"{model} {desc}")
            ents = [EntitySpec(0, "state", cat.lower(), None, "zigbee2mqtt", "rw")]
            results.append(
                IotProfileCandidate(
                    profile_key=f"z2m_{re.sub(r'[^a-z0-9]+', '_', (vendor + '_' + model).lower()).strip('_')[:64]}",
                    category_key=cat,
                    manufacturer_name=normalize_manufacturer(vendor),
                    model_name=f"{model} ({desc[:60]})" if desc else model,
                    protocol_family="ZIGBEE2MQTT_BRIDGE",
                    transport_type="MQTT_LOCAL",
                    local_control_support="GATEWAY_OR_BRIDGE",
                    gateway_required=True,
                    capability_flags=infer_capabilities_from_entities(cat, ents, desc),
                    entities=ents,
                    repo_key="koenkk_zigbee_herdsman",
                    source_path=rel,
                    license_spdx="MIT",
                    extra_meta={"zigbee2mqttBridgeRequired": True},
                )
            )
    return results


def parse_openbeken_repo(repo_dir: Path, failed_rows: list[list[str]]) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    dev_json = repo_dir / "devices.json"
    if not dev_json.exists():
        return results
    try:
        data = json.loads(dev_json.read_text(encoding="utf-8"))
    except Exception as ex:
        failed_rows.append(["openbeken_webapp", "devices.json", str(ex)[:120]])
        return results
    for idx, item in enumerate(data.get("devices", [])):
        if not isinstance(item, dict):
            continue
        vendor = normalize_manufacturer(str(item.get("vendor") or "OpenBeken"))
        name = str(item.get("name") or item.get("model") or f"Device {idx}").strip()
        model = str(item.get("model") or "").strip()
        pins = item.get("pins") if isinstance(item.get("pins"), dict) else {}
        pins_txt = " ".join(str(v) for v in pins.values())
        cat = classify_category_from_text(f"{name} {model} {' '.join(item.get('keywords') or [])} {pins_txt}")
        ents = []
        seq = 0
        for p_num, p_fn in pins.items():
            fn_str = str(p_fn)
            if fn_str.startswith(("Rel", "PWM", "SM2135", "BP5758")):
                ents.append(EntitySpec(seq, f"pin_{p_num}_{fn_str.lower()}", "switch", int(p_num) if p_num.isdigit() else None, "http_cm", "rw"))
                seq += 1
        if not ents:
            ents.append(EntitySpec(0, "power", "switch", None, "http_cm", "rw"))
        results.append(
            IotProfileCandidate(
                profile_key=f"obk_{re.sub(r'[^a-z0-9]+', '_', (vendor + '_' + (model or name)).lower()).strip('_')[:60]}_{idx}",
                category_key=cat,
                manufacturer_name=vendor,
                model_name=f"{name}" + (f" [{model}]" if model and model.lower() not in name.lower() else ""),
                protocol_family="TASMOTA_OPENBEKEN_HTTP",
                transport_type="TASMOTA_HTTP",
                local_control_support="REQUIRES_FLASHED_FIRMWARE",
                gateway_required=False,
                capability_flags=infer_capabilities_from_entities(cat, ents, f"{name} {pins_txt}"),
                entities=ents,
                repo_key="openbeken_webapp",
                source_path="devices.json",
                license_spdx="CC-BY-4.0",
                extra_meta={"chip": item.get("chip", ""), "board": item.get("board", "")},
            )
        )
    return results


def parse_cleanroom_matter_and_ha_core(ha_dir: Path) -> list[IotProfileCandidate]:
    results: list[IotProfileCandidate] = []
    # Clean-room Matter Standard Device Types (standard public CSA IDs — zero restricted XML redistributed)
    matter_specs = [
        ("0x010A", "SMART_PLUG", "Matter On/Off Plug-in Unit (Cluster 0x0006 + 0x0B04 Electrical)", False),
        ("0x010B", "SMART_PLUG", "Matter Dimmable Plug-in Unit (Cluster 0x0006 + 0x0008)", False),
        ("0x0100", "SMART_BULB", "Matter On/Off Light (Cluster 0x0006)", False),
        ("0x0101", "SMART_BULB", "Matter Dimmable Light (Cluster 0x0008 LevelControl)", False),
        ("0x010C", "SMART_BULB", "Matter Color Temperature Light (Cluster 0x0300)", False),
        ("0x010D", "SMART_BULB", "Matter Extended Color Light (Cluster 0x0300 RGB+CT)", False),
        ("0x0103", "SMART_SWITCH", "Matter On/Off Light Switch", True),
        ("0x0202", "SMART_CURTAIN", "Matter Window Covering (Cluster 0x0102)", True),
        ("0x0301", "SMART_THERMOSTAT", "Matter Thermostat (Cluster 0x0201)", True),
        ("0x002B", "FAN", "Matter Fan (Cluster 0x0202 FanControl)", False),
        ("0x002D", "AIR_PURIFIER", "Matter Air Purifier", False),
        ("0x0074", "ROBOT_VACUUM", "Matter Robotic Vacuum Cleaner (Cluster 0x0054/0x0055)", False),
        ("0x000A", "SMART_DOOR_LOCK", "Matter Door Lock (Cluster 0x0101 — High-Risk Interlock)", True),
        ("0x0302", "SENSOR_TEMP", "Matter Temperature Sensor (Cluster 0x0402)", True),
        ("0x0307", "SENSOR_TEMP", "Matter Humidity Sensor (Cluster 0x0405)", True),
        ("0x0015", "SENSOR_CONTACT", "Matter Contact Sensor (Cluster 0x0045 BooleanState)", True),
        ("0x0107", "SENSOR_MOTION", "Matter Occupancy Sensor (Cluster 0x0406)", True),
        ("0x050C", "EV_CHARGER", "Matter EVSE / EV Charger (High-Risk Interlock)", False),
    ]
    for type_id, cat, title, thread_gw in matter_specs:
        ents = [EntitySpec(0, "matter_cluster_state", cat.lower(), None, "matter_tlv", "rw")]
        results.append(
            IotProfileCandidate(
                profile_key=f"matter_std_{type_id.lower()}",
                category_key=cat,
                manufacturer_name="Matter Standard",
                model_name=f"{title} [{type_id}]",
                protocol_family="MATTER_COMMISSIONING",
                transport_type="MATTER",
                local_control_support="HYBRID_BOUNDARY",
                gateway_required=thread_gw,
                capability_flags=infer_capabilities_from_entities(cat, ents, title),
                entities=ents,
                repo_key="remoteplus_matter_cleanroom",
                source_path="cleanroom://matter/device_types",
                license_spdx="GPL-3.0-or-later",
                extra_meta={"matterDeviceTypeId": type_id, "threadBorderRouterRecommended": thread_gw},
            )
        )
    # Also add generic ESPHome, Home Assistant Entity, MQTT Direct, Tasmota templates
    standard_local = [
        ("esphome_smart_plug_em", "SMART_PLUG", "ESPHome", "ESPHome Smart Plug + Energy Sensor (Web REST/SSE)", "ESPHOME_LOCAL", "LOCAL_HTTP_REST", False),
        ("esphome_rgbww_bulb", "SMART_BULB", "ESPHome", "ESPHome RGBWW Light (Web REST/SSE)", "ESPHOME_LOCAL", "LOCAL_HTTP_REST", False),
        ("tasmota_smart_plug_cm", "SMART_PLUG", "Tasmota", "Tasmota Smart Plug (/cm Power + ENERGY)", "TASMOTA_OPENBEKEN_HTTP", "TASMOTA_HTTP", False),
        ("tasmota_multi_relay", "SMART_STRIP", "Tasmota", "Tasmota Multi-Relay Power Strip (/cm Power1..4)", "TASMOTA_OPENBEKEN_HTTP", "TASMOTA_HTTP", False),
        ("mqtt_generic_switch", "SMART_SWITCH", "MQTT Generic", "MQTT Switch / Light / Sensor Broker Topic", "MQTT_LOCAL", "MQTT_LOCAL", False),
        ("ha_entity_bridge", "CUSTOM", "Home Assistant", "Home Assistant Local REST/WS Entity Sync", "HOME_ASSISTANT_LOCAL", "HOME_ASSISTANT_REST", True),
    ]
    for key, cat, mfr, model, pf, tr, gw in standard_local:
        ents = [EntitySpec(0, "primary_control", cat.lower(), None, pf.lower(), "rw")]
        results.append(
            IotProfileCandidate(
                profile_key=key,
                category_key=cat,
                manufacturer_name=mfr,
                model_name=model,
                protocol_family=pf,
                transport_type=tr,
                local_control_support="DIRECT_LOCAL",
                gateway_required=gw,
                capability_flags=infer_capabilities_from_entities(cat, ents, model),
                entities=ents,
                repo_key="remoteplus_matter_cleanroom",
                source_path="cleanroom://standard_protocols",
                license_spdx="GPL-3.0-or-later",
            )
        )
    # Extract standard Home Assistant Core Tuya DP categories (`homeassistant/components/tuya/*.py`)
    ha_tuya_dir = ha_dir / "homeassistant" / "components" / "tuya"
    if ha_tuya_dir.exists():
        cat_map = {
            "switch.py": "SMART_PLUG",
            "light.py": "SMART_BULB",
            "cover.py": "SMART_CURTAIN",
            "climate.py": "AC",
            "fan.py": "FAN",
            "humidifier.py": "EXT_HUMIDIFIER",
            "lock.py": "SMART_DOOR_LOCK",
            "vacuum.py": "ROBOT_VACUUM",
            "valve.py": "SMART_GAS_VALVE",
            "sensor.py": "SENSOR_MULTI",
        }
        for pyname, cat in cat_map.items():
            pyf = ha_tuya_dir / pyname
            if not pyf.exists():
                continue
            txt = pyf.read_text(encoding="utf-8", errors="ignore")
            dp_codes = sorted(set(re.findall(r"DPCode\.([A-Z0-9_]+)", txt)))[:32]
            if not dp_codes:
                continue
            ents = [
                EntitySpec(idx, code.lower(), cat.lower(), None, "dpcode", "ro" if code.startswith(("CUR_", "TEMP_CURRENT", "BATTERY", "FAULT")) else "rw")
                for idx, code in enumerate(dp_codes)
            ]
            results.append(
                IotProfileCandidate(
                    profile_key=f"ha_tuya_std_{pyf.stem}",
                    category_key=cat,
                    manufacturer_name="Tuya (HA Schema)",
                    model_name=f"Home Assistant Standard Tuya {pyf.stem.title()} DPs ({len(dp_codes)} codes)",
                    protocol_family="TUYA_LAN",
                    transport_type="TUYA_LAN",
                    local_control_support="DIRECT_LOCAL_KEY",
                    gateway_required=False,
                    capability_flags=infer_capabilities_from_entities(cat, ents, " ".join(dp_codes)),
                    entities=ents,
                    repo_key="ha_core_tuya_shelly_tplink",
                    source_path=f"homeassistant/components/tuya/{pyname}",
                    license_spdx="Apache-2.0",
                    extra_meta={"dpCodes": dp_codes},
                )
            )
    return results


def build_unified_iot_db(sources_dir: Path, out_db_gz: Path, report_dir: Path) -> None:
    report_dir.mkdir(parents=True, exist_ok=True)
    out_db_gz.parent.mkdir(parents=True, exist_ok=True)
    failed_rows: list[list[str]] = []
    source_records: list[dict[str, Any]] = []
    all_candidates: list[IotProfileCandidate] = []

    for idx, src in enumerate(ELIGIBLE_IOT_SOURCES, start=1):
        dir_name = src["dir_name"]
        repo_dir = sources_dir / dir_name if dir_name else Path(".")
        sha = git_commit_sha(repo_dir) if dir_name and repo_dir.exists() else "cleanroom-v7"
        source_records.append({**src, "id": idx, "commit_sha": sha})

        rk = src["repo_key"]
        if rk == "make_all_tuya_local" and repo_dir.exists():
            cands = parse_tuya_local_yaml_repo(repo_dir, rk, "custom_components/tuya_local/devices", failed_rows)
        elif rk == "gtbuchanan_tuya_local" and repo_dir.exists():
            cands = parse_tuya_local_yaml_repo(repo_dir, rk, "overlay/devices", failed_rows)
        elif rk == "jasonacox_tinytuya" and repo_dir.exists():
            cands = parse_tinytuya_repo(repo_dir)
        elif rk == "ha_aioshelly" and repo_dir.exists():
            cands = parse_aioshelly_repo(repo_dir)
        elif rk == "al_one_xiaomi_miot" and repo_dir.exists():
            cands = parse_xiaomi_miot_repo(repo_dir)
        elif rk == "alexxit_sonoff_lan" and repo_dir.exists():
            cands = parse_sonoff_lan_repo(repo_dir)
        elif rk == "python_kasa" and repo_dir.exists():
            cands = parse_python_kasa_repo(repo_dir, failed_rows)
        elif rk == "koenkk_zigbee_herdsman" and repo_dir.exists():
            cands = parse_koenkk_zigbee_repo(repo_dir)
        elif rk == "openbeken_webapp" and repo_dir.exists():
            cands = parse_openbeken_repo(repo_dir, failed_rows)
        elif rk == "ha_core_tuya_shelly_tplink":
            cands = []  # parsed cleanly alongside clean-room registry below
        elif rk == "remoteplus_matter_cleanroom":
            cands = parse_cleanroom_matter_and_ha_core(sources_dir / "home-assistant_core")
        else:
            cands = []
        print(f"Scanned {src['repo_name']} ({src['license_spdx']}): {len(cands)} profiles")
        all_candidates.extend(cands)

    # Deduplicate by fingerprint (manufacturer + normalized model + protocol_family + entity DP signature)
    accepted: list[IotProfileCandidate] = []
    seen_keys: set[str] = set()
    seen_fps: set[str] = set()
    dedup_skipped = 0
    for c in all_candidates:
        fp_src = f"{c.category_key}|{c.manufacturer_name.lower()}|{c.protocol_family}|{','.join(f'{e.entity_type}:{e.dp_id}:{e.entity_key}' for e in c.entities)}"
        fp = hashlib.sha256(fp_src.encode()).hexdigest()[:16]
        if c.protocol_family == "TUYA_LAN" and fp in seen_fps:
            dedup_skipped += 1
            continue
        key = c.profile_key
        suffix = 2
        while key in seen_keys:
            key = f"{c.profile_key}_{suffix}"
            suffix += 1
        c.profile_key = key
        seen_keys.add(key)
        seen_fps.add(fp)
        accepted.append(c)

    tmp_db = out_db_gz.with_suffix("")
    if tmp_db.exists():
        tmp_db.unlink()
    conn = sqlite3.connect(tmp_db)
    cur = conn.cursor()
    cur.executescript(
        """
        PRAGMA journal_mode = OFF;
        PRAGMA synchronous = OFF;
        CREATE TABLE catalog_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
        CREATE TABLE sources (
            id INTEGER PRIMARY KEY, repo_key TEXT UNIQUE NOT NULL, repo_name TEXT NOT NULL,
            repo_url TEXT NOT NULL, commit_sha TEXT NOT NULL, license_spdx TEXT NOT NULL, attribution_note TEXT NOT NULL
        );
        CREATE TABLE categories (
            category_key TEXT PRIMARY KEY, label_en TEXT NOT NULL, label_id TEXT NOT NULL,
            sort_order INTEGER NOT NULL, profile_count INTEGER NOT NULL DEFAULT 0
        );
        CREATE TABLE manufacturers (
            id INTEGER PRIMARY KEY, canonical_name TEXT UNIQUE NOT NULL, norm_name TEXT NOT NULL, aliases_text TEXT NOT NULL DEFAULT ''
        );
        CREATE TABLE protocol_endpoints (
            protocol_family TEXT PRIMARY KEY, default_port INTEGER NOT NULL, discovery_method TEXT NOT NULL,
            auth_requirement TEXT NOT NULL, transport_support TEXT NOT NULL
        );
        CREATE TABLE iot_profiles (
            id INTEGER PRIMARY KEY, profile_key TEXT UNIQUE NOT NULL, category_key TEXT NOT NULL,
            manufacturer_id INTEGER NOT NULL, manufacturer_name TEXT NOT NULL, model_name TEXT NOT NULL,
            search_text TEXT NOT NULL, protocol_family TEXT NOT NULL, transport_type TEXT NOT NULL,
            local_control_support TEXT NOT NULL, gateway_required INTEGER NOT NULL DEFAULT 0,
            capability_flags INTEGER NOT NULL DEFAULT 0, dp_count INTEGER NOT NULL DEFAULT 0,
            requires_high_risk_confirm INTEGER NOT NULL DEFAULT 0, schema_json TEXT NOT NULL,
            source_id INTEGER NOT NULL, source_path TEXT NOT NULL, license_spdx TEXT NOT NULL, fingerprint TEXT NOT NULL
        );
        CREATE TABLE iot_entities (
            profile_id INTEGER NOT NULL, seq_index INTEGER NOT NULL, entity_key TEXT NOT NULL,
            entity_type TEXT NOT NULL, dp_id INTEGER, data_type TEXT NOT NULL, access_mode TEXT NOT NULL,
            scale_factor REAL NOT NULL DEFAULT 1.0, min_value REAL, max_value REAL, step_value REAL,
            unit TEXT NOT NULL DEFAULT '', enum_values_json TEXT NOT NULL DEFAULT '[]',
            mapping_json TEXT NOT NULL DEFAULT '{}', PRIMARY KEY (profile_id, seq_index)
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

    for pf, port, disc, auth, sup in PROTOCOL_ENDPOINTS:
        cur.execute(
            "INSERT INTO protocol_endpoints(protocol_family, default_port, discovery_method, auth_requirement, transport_support) VALUES(?,?,?,?,?)",
            (pf, port, disc, auth, sup),
        )

    cat_counts = Counter(c.category_key for c in accepted)
    proto_counts = Counter(c.protocol_family for c in accepted)
    src_counts = Counter(c.repo_key for c in accepted)

    for ckey, (len_, lid_, sort_ord, _) in IOT_CATEGORIES_META.items():
        cur.execute(
            "INSERT INTO categories(category_key, label_en, label_id, sort_order, profile_count) VALUES(?,?,?,?,?)",
            (ckey, len_, lid_, sort_ord, cat_counts.get(ckey, 0)),
        )

    mfrs = sorted({c.manufacturer_name for c in accepted})
    mfr_id_map = {}
    for mid, mname in enumerate(mfrs, start=1):
        cur.execute(
            "INSERT INTO manufacturers(id, canonical_name, norm_name, aliases_text) VALUES(?,?,?,?)",
            (mid, mname, mname.lower(), ""),
        )
        mfr_id_map[mname] = mid

    total_entities = 0
    for pid, cand in enumerate(accepted, start=1):
        high_risk = 1 if cand.category_key in HIGH_RISK_CATS else 0
        schema_payload = {
            "profileKey": cand.profile_key,
            "category": cand.category_key,
            "protocolFamily": cand.protocol_family,
            "transportType": cand.transport_type,
            "localControlSupport": cand.local_control_support,
            "gatewayRequired": cand.gateway_required,
            "highRisk": bool(high_risk),
            "extra": cand.extra_meta,
            "entities": [
                {
                    "key": e.entity_key,
                    "type": e.entity_type,
                    "dpId": e.dp_id,
                    "dataType": e.data_type,
                    "access": e.access_mode,
                    "scale": e.scale_factor,
                    "min": e.min_value,
                    "max": e.max_value,
                    "step": e.step_value,
                    "unit": e.unit,
                    "enums": e.enum_values,
                }
                for e in cand.entities
            ],
        }
        schema_json = json.dumps(schema_payload, separators=(",", ":"))
        search_txt = f"{cand.manufacturer_name} {cand.model_name} {cand.category_key} {cand.protocol_family} {cand.local_control_support}".lower()
        fp = hashlib.sha256(f"{cand.profile_key}:{cand.source_path}".encode()).hexdigest()[:16]
        cur.execute(
            """INSERT INTO iot_profiles(
                id, profile_key, category_key, manufacturer_id, manufacturer_name, model_name, search_text,
                protocol_family, transport_type, local_control_support, gateway_required, capability_flags,
                dp_count, requires_high_risk_confirm, schema_json, source_id, source_path, license_spdx, fingerprint
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            (
                pid,
                cand.profile_key,
                cand.category_key,
                mfr_id_map[cand.manufacturer_name],
                cand.manufacturer_name,
                cand.model_name,
                search_txt,
                cand.protocol_family,
                cand.transport_type,
                cand.local_control_support,
                1 if cand.gateway_required else 0,
                cand.capability_flags,
                len(cand.entities),
                high_risk,
                schema_json,
                source_id_by_key[cand.repo_key],
                cand.source_path,
                cand.license_spdx,
                fp,
            ),
        )
        for e in cand.entities:
            total_entities += 1
            cur.execute(
                """INSERT INTO iot_entities(
                    profile_id, seq_index, entity_key, entity_type, dp_id, data_type, access_mode,
                    scale_factor, min_value, max_value, step_value, unit, enum_values_json, mapping_json
                ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                (
                    pid,
                    e.seq_index,
                    e.entity_key,
                    e.entity_type,
                    e.dp_id,
                    e.data_type,
                    e.access_mode,
                    e.scale_factor,
                    e.min_value,
                    e.max_value,
                    e.step_value,
                    e.unit,
                    json.dumps(e.enum_values),
                    json.dumps(e.mapping),
                ),
            )

    meta = {
        "schema_version": "1",
        "catalog_version": "2026.07.01",
        "total_profiles": str(len(accepted)),
        "total_entities": str(total_entities),
        "total_manufacturers": str(len(mfrs)),
        "total_sources": str(len(source_records)),
    }
    for k, v in meta.items():
        cur.execute("INSERT INTO catalog_meta(key, value) VALUES(?,?)", (k, v))

    cur.executescript(
        """
        CREATE INDEX idx_iot_cat_mfr ON iot_profiles(category_key, manufacturer_name COLLATE NOCASE, model_name COLLATE NOCASE);
        CREATE INDEX idx_iot_proto ON iot_profiles(protocol_family, category_key);
        CREATE INDEX idx_iot_search ON iot_profiles(search_text);
        CREATE INDEX idx_iot_ent_profile ON iot_entities(profile_id, seq_index);
        VACUUM;
        """
    )
    conn.commit()
    conn.close()

    uncompressed_bytes = tmp_db.stat().st_size
    with open(tmp_db, "rb") as sf, gzip.GzipFile(filename=str(out_db_gz), mode="wb", compresslevel=9, mtime=0) as gf:
        while chunk := sf.read(65536):
            gf.write(chunk)
    compressed_bytes = out_db_gz.stat().st_size
    asset_sha256 = hashlib.sha256(out_db_gz.read_bytes()).hexdigest()
    tmp_db.unlink()

    print(
        f"Built {out_db_gz}: {len(accepted):,} profiles, {total_entities:,} entities/DPs, "
        f"{len(mfrs):,} manufacturers. SQLite={uncompressed_bytes/1048576:.2f} MB -> GZIP={compressed_bytes/1048576:.2f} MB"
    )

    # Emit Sprint 07 audit reports
    (report_dir / "DATASET_MANIFEST.json").write_text(
        json.dumps(
            {
                **meta,
                "asset_path": out_db_gz.as_posix(),
                "asset_sha256": asset_sha256,
                "uncompressed_bytes": uncompressed_bytes,
                "compressed_bytes": compressed_bytes,
                "dedup_skipped": dedup_skipped,
                "categories": dict(sorted(cat_counts.items(), key=lambda x: -x[1])),
                "protocols": dict(sorted(proto_counts.items(), key=lambda x: -x[1])),
                "sources": [{**s, "accepted_profiles": src_counts.get(s["repo_key"], 0)} for s in source_records],
            },
            indent=2,
        ),
        encoding="utf-8",
    )

    # CSV reports
    mfr_per_cat: dict[str, set[str]] = defaultdict(set)
    for c in accepted:
        mfr_per_cat[c.category_key].add(c.manufacturer_name)
    with open(report_dir / "DEVICE_CATEGORY_MATRIX.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["category_key", "label_en", "high_risk_interlock", "profiles_count", "distinct_manufacturers"])
        for ckey, (len_, _, _, hr) in sorted(IOT_CATEGORIES_META.items(), key=lambda kv: kv[1][2]):
            w.writerow([ckey, len_, bool(hr), cat_counts.get(ckey, 0), len(mfr_per_cat.get(ckey, set()))])

    with open(report_dir / "DEVICE_COMPATIBILITY_MATRIX.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["protocol_family", "local_control_support", "profiles_count", "gateway_required_count"])
        by_pf_sup = Counter((c.protocol_family, c.local_control_support) for c in accepted)
        gw_pf = Counter((c.protocol_family, c.local_control_support) for c in accepted if c.gateway_required)
        for (pf, sup), cnt in sorted(by_pf_sup.items()):
            w.writerow([pf, sup, cnt, gw_pf.get((pf, sup), 0)])

    with open(report_dir / "EXCLUDED_PROFILES.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["source_or_repo", "license_or_status", "exclusion_reason"])
        for r, reason, detail in EXCLUDED_IOT_SOURCES:
            w.writerow([r, reason, detail])

    with open(report_dir / "FAILED_IMPORTS.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["source", "path", "error"])
        for row in failed_rows:
            w.writerow(row)

    # Markdown reports
    src_md = [
        "# Sprint 07 Unified IoT Dataset Sources & Provenance",
        "",
        "| Repository | Commit SHA | License (SPDX) | Accepted Profiles | URL |",
        "|---|---|---|---:|---|",
    ]
    for s in source_records:
        src_md.append(f"| `{s['repo_name']}` | `{s['commit_sha'][:12]}` | `{s['license_spdx']}` | {src_counts.get(s['repo_key'], 0):,} | {s['repo_url']} |")
    (report_dir / "DATASET_SOURCES.md").write_text("\n".join(src_md) + "\n", encoding="utf-8")

    lic_md = [
        "# Sprint 07 IoT Dataset License Compliance Report",
        "",
        "RemotePlus distributes under `GPL-3.0-or-later`. Strict pre-build license gating excluded proprietary, non-commercial, unlicensed, EPL-2.0, and CSA-restricted repositories.",
        "",
        "## Eligible & Ingested Sources",
        "",
        "| Source | SPDX | Compliance Status |",
        "|---|---|---|",
    ]
    for s in source_records:
        lic_md.append(f"| `{s['repo_name']}` | `{s['license_spdx']}` | PASS (`GPL-3.0-or-later` compatible) |")
    lic_md += ["", "## Strictly Excluded Repositories & Files", "", "| Source | Issue | Rationale |", "|---|---|---|"]
    for r, reason, detail in EXCLUDED_IOT_SOURCES:
        lic_md.append(f"| `{r}` | `{reason}` | {detail} |")
    (report_dir / "LICENSE_REPORT.md").write_text("\n".join(lic_md) + "\n", encoding="utf-8")

    proto_md = [
        "# Sprint 07 Smart Home Protocol Support Matrix",
        "",
        "| Protocol Family | Port | Auth Requirement | Local Support Mode | Catalog Profiles |",
        "|---|---:|---|---|---:|",
    ]
    for pf, port, _, auth, sup in PROTOCOL_ENDPOINTS:
        proto_md.append(f"| `{pf}` | {port} | {auth} | `{sup}` | {proto_counts.get(pf, 0):,} |")
    (report_dir / "PROTOCOL_SUPPORT_MATRIX.md").write_text("\n".join(proto_md) + "\n", encoding="utf-8")

    cov_md = [
        "# Sprint 07 Unified IoT Dataset Coverage Report",
        "",
        f"- **Asset:** `{out_db_gz.as_posix()}` (`{compressed_bytes / 1048576:.2f} MB` gzipped, `{uncompressed_bytes / 1048576:.2f} MB` SQLite)",
        f"- **Accepted Profiles:** `{len(accepted):,}`",
        f"- **Total Entities / DPs:** `{total_entities:,}`",
        f"- **Distinct Manufacturers:** `{len(mfrs):,}`",
        f"- **Deduplicated Overlaps Removed:** `{dedup_skipped:,}`",
        "",
        "## Category Breakdown",
        "",
        "| Category | Profiles |",
        "|---|---:|",
    ]
    for k, v in sorted(cat_counts.items(), key=lambda x: -x[1]):
        cov_md.append(f"| `{k}` | {v:,} |")
    (report_dir / "DATASET_COVERAGE_REPORT.md").write_text("\n".join(cov_md) + "\n", encoding="utf-8")

    cap_md = [
        "# Sprint 07 IoT Capability & UI Controller Mapping",
        "",
        "| Category | Dynamic Controller Layout | Required Auth / Safety |",
        "|---|---|---|",
        "| `SMART_PLUG` / `SMART_STRIP` | Circular Power toggle, live Power W / Voltage V / Current mA / Today kWh cards, Canvas trend sparkline, Relay Restore & Timer | Optional App Child Lock |",
        "| `SMART_BULB` | Interactive RGB Color Wheel + Warm Center Disc, Brightness `%` slider, Kelvin `2700-6500K` gradient slider, Scenes | Local LAN / Bridge |",
        "| `AC` / `SMART_THERMOSTAT` | Hero temperature `-/+` stepper, Mode & Fan tiles, Swing/Sleep/Timer strip | IoT live readback or honest IR unverified receipt |",
        "| `SMART_CURTAIN` | Crayon open/close drape preview + Open / Stop / Close controls + `0..100%` slider | Local LAN / Matter / Zigbee |",
        "| `SENSOR_TEMP` / `SENSOR_MOTION` / `SENSOR_CONTACT` | Read-only live sensor badges + timestamps (`No live reading` if offline) | Read-only telemetry |",
        "| `ROBOT_VACUUM` | Start Clean / Pause / Return to Dock / Fan Suction controls + battery state | Local token / bridge |",
        "| `SMART_DOOR_LOCK` / `GARAGE_DOOR` / `WATER_HEATER` / `CIRCUIT_BREAKER` / `GAS_VALVE` / `EV_CHARGER` / `OVEN` | Dynamic toggle + telemetry + mandatory High-Risk Interlock dialog | Explicit Confirmation / BiometricPrompt before dispatch |",
    ]
    (report_dir / "CAPABILITY_MAPPING.md").write_text("\n".join(cap_md) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Build RemotePlus offline Unified IoT SQLite database")
    parser.add_argument(
        "--sources-dir",
        default=os.path.join(os.environ.get("TEMP", "/tmp"), "remoteplus_iot_sources"),
    )
    parser.add_argument(
        "--out-db",
        default="core/iot/src/main/assets/unified_iot_catalog.db.gz",
    )
    parser.add_argument(
        "--report-dir",
        default="output/sprint-07",
    )
    args = parser.parse_args()
    build_unified_iot_db(Path(args.sources_dir), Path(args.out_db), Path(args.report_dir))


if __name__ == "__main__":
    main()
