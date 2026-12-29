"""Validation suite for MFQM PlayerAnimator 1.0.2 (GeckoLib 1.8.0) player animations.

Verifies all 12 bundled trapped-idle and active-struggle clips against:
1. Exact 12-clip completeness and naming.
2. PlayerAnimator 1.0.2 GeckoLibSerializer schema (no head bone, mandatory legs,
   no bare keyframe arrays that trigger Ease.CONSTANT snaps, allowed easings,
   strict timestamp ordering/bounds, and primary-bone choreography richness).
3. Exact Minecraft ModelPart Z-Y-X 3D forward-kinematics non-clipping bounds,
   body offset bounds, and submerged overhead arm requirements.
4. Idle loop closure and struggle<->idle boundary pose continuity.
5. Java source parity (clip references and exact animation_length * 20 == clipTicks
   duration parity against PlayerAnimatorPlan.java).
"""

from __future__ import annotations

import json
import math
from pathlib import Path
import re
import tempfile
from typing import Any
import unittest

REPO_ROOT = Path(__file__).resolve().parent.parent
ANIM_DIR = (
    REPO_ROOT
    / "src"
    / "main"
    / "resources"
    / "assets"
    / "mfqm"
    / "player_animation"
)
CLIENT_JAVA_DIR = (
    REPO_ROOT
    / "src"
    / "main"
    / "java"
    / "com"
    / "mfqm"
    / "morefunquicksandmod"
    / "client"
)

STAGES: tuple[str, ...] = ("board", "shallow", "waist", "chest", "submerged", "web")
IDLE_CLIPS: tuple[str, ...] = tuple(f"trapped_{stage}_idle" for stage in STAGES)
STRUGGLE_CLIPS: tuple[str, ...] = tuple(f"struggle_{stage}" for stage in STAGES)
EXPECTED_CLIPS: frozenset[str] = frozenset(IDLE_CLIPS + STRUGGLE_CLIPS)
STRUGGLE_TO_IDLE: dict[str, str] = {
    f"struggle_{stage}": f"trapped_{stage}_idle" for stage in STAGES
}
SUBMERGED_CLIPS: frozenset[str] = frozenset(
    {"trapped_submerged_idle", "struggle_submerged"}
)

ALLOWED_BONES: frozenset[str] = frozenset(
    {"body", "torso", "right_arm", "left_arm", "right_leg", "left_leg"}
)
REQUIRED_BONES: frozenset[str] = frozenset(
    {"torso", "right_arm", "left_arm", "right_leg", "left_leg"}
)
PRIMARY_MOVING_BONES: tuple[str, ...] = ("right_arm", "left_arm", "torso")
ALLOWED_CHANNELS: frozenset[str] = frozenset({"rotation", "position"})
ALLOWED_EASINGS: frozenset[str] = frozenset(
    {
        "easeInOutSine",
        "easeOutCubic",
        "easeInQuad",
        "easeInOutQuad",
        "easeOutSine",
        "easeInCubic",
        "easeOutQuad",
        "linear",
    }
)

FORMAT_VERSION = "1.8.0"
MIN_ANIMATION_LENGTH = 0.4
MAX_ANIMATION_LENGTH = 4.0
MIN_PRIMARY_KEYFRAMES = 5
END_TIMESTAMP_TOLERANCE = 1e-4
IDLE_LOOP_TOLERANCE = 1e-3
CONTINUITY_ROTATION_TOLERANCE = 0.5
CONTINUITY_POSITION_TOLERANCE = 0.05
TICKS_PER_SECOND = 20.0
CLIP_TICKS_TOLERANCE = 1e-4

LIMB_LENGTH = 10.0
ARM_PIVOT_X = 5.0
LEG_PIVOT_X = 1.9
ARM_TORSO_WALL_X = 4.0
ARM_FRONT_CLEARANCE_Z = -3.5
LEG_CENTER_WALL_X = 1.2
BODY_POSITION_LIMIT = 1.0
SUBMERGED_ARM_MAX_X_DEG = -110.0

HIGH_LIFT_STRUGGLE_CLIPS: frozenset[str] = frozenset(
    {"struggle_board", "struggle_shallow"}
)
HIGH_LIFT_MIN_LEG_Y = 2.2
DEEP_LIFT_MIN_LEG_Y = 1.5
STRUGGLE_LEG_MIN_ROT_X_DEG = -32.0
BRACED_LEG_MAX_ABS_Y = 0.1
IDLE_MIN_TORSO_SPAN_DEG = 10.0
IDLE_MIN_ARM_SPAN_DEG = 16.0
IDLE_MIN_BODY_Y_SPAN = 0.7
IDLE_MIN_LEG_LIFT_Y = 0.45

_JAVA_TOKEN_RE = re.compile(
    r'"(?:\\.|[^"\\])*"'
    r"|'(?:\\.|[^'\\])*'"
    r"|//[^\n]*"
    r"|/\*[\s\S]*?\*/"
)
_CLIP_TICKS_METHOD_RE = re.compile(
    r"\b(?:double|float|int)\s+clipTicks\s*\(\s*String\s+\w+\s*\)\s*\{"
)
_SWITCH_ARROW_CASE_RE = re.compile(
    r'\bcase\s+((?:"[^"]+"\s*,\s*)*"[^"]+")\s*->\s*([+-]?(?:\d+(?:\.\d*)?|\.\d+))[dDfF]?\s*;'
)
_SWITCH_COLON_CASE_RE = re.compile(
    r'\bcase\s+"([^"]+)"\s*:\s*return\s+([+-]?(?:\d+(?:\.\d*)?|\.\d+))[dDfF]?\s*;'
)
_QUOTED_LABEL_RE = re.compile(r'"([^"]+)"')


def is_finite_number(value: Any) -> bool:
    """Return True iff value is an int/float (excluding bool) that is finite."""
    return (
        isinstance(value, (int, float))
        and not isinstance(value, bool)
        and math.isfinite(value)
    )


def load_json_strict(path: Path) -> Any:
    """Load UTF-8 JSON while rejecting duplicate keys at any nesting level."""
    duplicates: list[str] = []

    def reject_duplicates(pairs: list[tuple[str, Any]]) -> dict[str, Any]:
        obj: dict[str, Any] = {}
        for key, val in pairs:
            if key in obj:
                duplicates.append(key)
            obj[key] = val
        return obj

    with path.open("r", encoding="utf-8") as handle:
        data = json.load(handle, object_pairs_hook=reject_duplicates)
    if duplicates:
        raise ValueError(f"{path.name}: duplicate JSON keys detected: {duplicates}")
    return data


def limb_tip(
    pivot_x: float,
    x_deg: float,
    y_deg: float,
    z_deg: float,
    length: float = LIMB_LENGTH,
) -> tuple[float, float, float]:
    """Exact Minecraft ModelPart Z-Y-X FK: rotateZ(z) * rotateY(y) * rotateX(x) * (0, L, 0)."""
    rx = math.radians(x_deg)
    ry = math.radians(y_deg)
    rz = math.radians(z_deg)

    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)

    # v1 = R_x(rx) * (0, L, 0)
    y1 = length * cx
    z1 = length * sx

    # v2 = R_y(ry) * v1
    x2 = z1 * sy
    y2 = y1
    z2 = z1 * cy

    # v3 = R_z(rz) * v2
    x3 = x2 * cz - y2 * sz
    y3 = x2 * sz + y2 * cz
    z3 = z2

    return (pivot_x + x3, y3, z3)


def strip_java_comments(source: str) -> str:
    """Strip Java // and /* */ comments while preserving string/char literals."""

    def replace(match: re.Match[str]) -> str:
        token = match.group(0)
        if token.startswith(('"', "'")):
            return token
        return " "

    return _JAVA_TOKEN_RE.sub(replace, source)


def _extract_animation_entry(clip_name: str, data: Any) -> dict[str, Any] | None:
    if not isinstance(data, dict):
        return None
    animations = data.get("animations")
    if not isinstance(animations, dict):
        return None
    entry = animations.get(clip_name)
    return entry if isinstance(entry, dict) else None


def _parse_valid_track_vectors(
    track: Any,
) -> list[tuple[float, str, tuple[float, float, float]]]:
    """Extract valid (timestamp, raw_ts, (x, y, z)) entries sorted by timestamp."""
    if not isinstance(track, dict):
        return []
    entries: list[tuple[float, str, tuple[float, float, float]]] = []
    for ts_str, kf in track.items():
        if not isinstance(ts_str, str) or not isinstance(kf, dict):
            continue
        try:
            ts = float(ts_str)
        except ValueError:
            continue
        if not math.isfinite(ts):
            continue
        vec = kf.get("vector")
        if (
            isinstance(vec, list)
            and len(vec) == 3
            and all(is_finite_number(c) for c in vec)
        ):
            entries.append((ts, ts_str, (float(vec[0]), float(vec[1]), float(vec[2]))))
    entries.sort(key=lambda item: item[0])
    return entries


def validate_clip_directory(anim_dir: Path) -> list[str]:
    """Validate that anim_dir contains exactly the 12 expected clip JSON files."""
    if not anim_dir.is_dir():
        return [f"Animation directory does not exist: {anim_dir}"]

    all_json = sorted(anim_dir.rglob("*.json"))
    nested = [
        p.relative_to(anim_dir).as_posix() for p in all_json if p.parent != anim_dir
    ]
    direct_stems = {p.stem for p in all_json if p.parent == anim_dir}

    errors: list[str] = []
    if nested:
        errors.append(f"Unexpected nested JSON files under player_animation/: {nested}")
    missing = sorted(EXPECTED_CLIPS - direct_stems)
    extra = sorted(direct_stems - EXPECTED_CLIPS)
    if missing:
        errors.append(f"Missing required animation clips ({len(missing)}): {missing}")
    if extra:
        errors.append(f"Unexpected extra animation clips ({len(extra)}): {extra}")
    return errors


def validate_clip_schema(clip_name: str, data: Any) -> list[str]:
    """Validate GeckoLib 1.8.0 / PlayerAnimator 1.0.2 schema and keyframe rules."""
    errors: list[str] = []
    if not isinstance(data, dict):
        return [f"{clip_name}: root JSON value must be an object"]

    fmt = data.get("format_version")
    if fmt != FORMAT_VERSION:
        errors.append(
            f"{clip_name}: format_version must be {FORMAT_VERSION!r}, got {fmt!r}"
        )

    animations = data.get("animations")
    if not isinstance(animations, dict):
        errors.append(f"{clip_name}: 'animations' must be a JSON object")
        return errors

    anim_keys = list(animations.keys())
    if anim_keys != [clip_name]:
        errors.append(
            f"{clip_name}: 'animations' must contain exactly one key [{clip_name!r}], "
            f"got {anim_keys!r}"
        )
        if clip_name not in animations:
            return errors

    anim = animations[clip_name]
    if not isinstance(anim, dict):
        errors.append(f"{clip_name}: animations[{clip_name!r}] must be a JSON object")
        return errors

    expected_loop = clip_name in IDLE_CLIPS
    loop = anim.get("loop")
    if not isinstance(loop, bool) or loop is not expected_loop:
        errors.append(
            f"{clip_name}: 'loop' must be boolean {expected_loop}, got {loop!r}"
        )

    anim_len_raw = anim.get("animation_length")
    anim_len: float | None = None
    if not is_finite_number(anim_len_raw):
        errors.append(
            f"{clip_name}: 'animation_length' must be a finite number, got {anim_len_raw!r}"
        )
    else:
        anim_len = float(anim_len_raw)
        if not (MIN_ANIMATION_LENGTH <= anim_len <= MAX_ANIMATION_LENGTH):
            errors.append(
                f"{clip_name}: 'animation_length'={anim_len} out of allowed range "
                f"[{MIN_ANIMATION_LENGTH}, {MAX_ANIMATION_LENGTH}]"
            )

    bones = anim.get("bones")
    if not isinstance(bones, dict) or not bones:
        errors.append(f"{clip_name}: 'bones' must be a non-empty JSON object")
        return errors

    bone_names = set(bones.keys())
    if "head" in bone_names:
        errors.append(
            f"{clip_name}: 'head' bone is forbidden (locks player camera/head look)"
        )
    disallowed = sorted(bone_names - ALLOWED_BONES - {"head"})
    if disallowed:
        errors.append(
            f"{clip_name}: disallowed bone(s) {disallowed}; "
            f"allowed={sorted(ALLOWED_BONES)}"
        )
    missing_bones = sorted(REQUIRED_BONES - bone_names)
    if missing_bones:
        errors.append(f"{clip_name}: missing required bone(s): {missing_bones}")

    for bone_name, bone_data in bones.items():
        if not isinstance(bone_data, dict) or not bone_data:
            errors.append(
                f"{clip_name}.{bone_name}: bone definition must be a non-empty object"
            )
            continue

        unexpected_channels = sorted(set(bone_data.keys()) - ALLOWED_CHANNELS)
        if unexpected_channels:
            errors.append(
                f"{clip_name}.{bone_name}: unsupported channel(s) {unexpected_channels}; "
                f"allowed={sorted(ALLOWED_CHANNELS)}"
            )

        if bone_name in REQUIRED_BONES and "rotation" not in bone_data:
            errors.append(
                f"{clip_name}.{bone_name}: required bone must define a 'rotation' track"
            )

        for channel, track in bone_data.items():
            if channel not in ALLOWED_CHANNELS:
                continue
            if isinstance(track, list):
                errors.append(
                    f"{clip_name}.{bone_name}.{channel}: bare JSON array is forbidden "
                    f"(triggers Ease.CONSTANT snap); expected timestamp->keyframe object"
                )
                continue
            if not isinstance(track, dict):
                errors.append(
                    f"{clip_name}.{bone_name}.{channel}: track must be a JSON object"
                )
                continue

            if len(track) < 2:
                errors.append(
                    f"{clip_name}.{bone_name}.{channel}: track must have at least 2 "
                    f"keyframes (start and end), got {len(track)}"
                )

            if (
                bone_name in PRIMARY_MOVING_BONES
                and channel == "rotation"
                and len(track) < MIN_PRIMARY_KEYFRAMES
            ):
                errors.append(
                    f"{clip_name}.{bone_name}.rotation: primary moving bone must have "
                    f">= {MIN_PRIMARY_KEYFRAMES} keyframes, got {len(track)}"
                )

            timestamps: list[float] = []
            for ts_str, kf in track.items():
                if not isinstance(ts_str, str):
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}: timestamp key must be str, "
                        f"got {ts_str!r}"
                    )
                else:
                    try:
                        ts = float(ts_str)
                    except ValueError:
                        errors.append(
                            f"{clip_name}.{bone_name}.{channel}: unparseable timestamp "
                            f"{ts_str!r}"
                        )
                    else:
                        if not math.isfinite(ts):
                            errors.append(
                                f"{clip_name}.{bone_name}.{channel}: non-finite "
                                f"timestamp {ts_str!r}"
                            )
                        else:
                            timestamps.append(ts)
                            if anim_len is not None and not (0.0 <= ts <= anim_len):
                                errors.append(
                                    f"{clip_name}.{bone_name}.{channel}[{ts_str}]: "
                                    f"timestamp {ts} outside [0.0, {anim_len}]"
                                )

                if isinstance(kf, list):
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}[{ts_str}]: bare JSON array "
                        f"keyframe is forbidden (PlayerAnimator 1.0.2 Ease.CONSTANT "
                        f"teleport snap regression); use {{'vector': [...], 'easing': '...'}}"
                    )
                    continue
                if not isinstance(kf, dict):
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}[{ts_str}]: keyframe must be "
                        f"a JSON object, got {type(kf).__name__}"
                    )
                    continue

                if "vector" not in kf:
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}[{ts_str}]: missing 'vector'"
                    )
                else:
                    vec = kf["vector"]
                    if (
                        not isinstance(vec, list)
                        or len(vec) != 3
                        or not all(is_finite_number(c) for c in vec)
                    ):
                        errors.append(
                            f"{clip_name}.{bone_name}.{channel}[{ts_str}]: 'vector' must "
                            f"be a 3-element list of finite numbers, got {vec!r}"
                        )

                if "easing" not in kf:
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}[{ts_str}]: missing 'easing'"
                    )
                else:
                    easing = kf["easing"]
                    if not isinstance(easing, str) or easing not in ALLOWED_EASINGS:
                        errors.append(
                            f"{clip_name}.{bone_name}.{channel}[{ts_str}]: unsupported "
                            f"easing {easing!r}; allowed={sorted(ALLOWED_EASINGS)}"
                        )

            if timestamps:
                for idx in range(len(timestamps) - 1):
                    if not (timestamps[idx] < timestamps[idx + 1]):
                        errors.append(
                            f"{clip_name}.{bone_name}.{channel}: timestamps must be "
                            f"strictly sorted ascending, found {timestamps[idx]} before "
                            f"{timestamps[idx + 1]}"
                        )
                        break
                if timestamps[0] != 0.0:
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}: first timestamp must be "
                        f"0.0, got {timestamps[0]}"
                    )
                if (
                    anim_len is not None
                    and abs(timestamps[-1] - anim_len) > END_TIMESTAMP_TOLERANCE
                ):
                    errors.append(
                        f"{clip_name}.{bone_name}.{channel}: last timestamp "
                        f"{timestamps[-1]} does not match animation_length {anim_len} "
                        f"within {END_TIMESTAMP_TOLERANCE}"
                    )

    return errors


def validate_clip_fk(clip_name: str, data: Any) -> list[str]:
    """Validate 3D ModelPart FK non-clipping, body offsets, and submerged arm pitch."""
    errors: list[str] = []
    anim = _extract_animation_entry(clip_name, data)
    if anim is None or not isinstance(anim.get("bones"), dict):
        return [f"{clip_name}: unable to read bones for FK validation"]

    bones: dict[str, Any] = anim["bones"]

    for limb in ("right_arm", "left_arm", "right_leg", "left_leg"):
        bone_data = bones.get(limb)
        entries = (
            _parse_valid_track_vectors(bone_data.get("rotation"))
            if isinstance(bone_data, dict)
            else []
        )
        if not entries:
            errors.append(
                f"{clip_name}.{limb}: missing valid rotation keyframes for FK check"
            )
            continue

        for _ts, ts_str, (x_deg, y_deg, z_deg) in entries:
            if limb == "right_arm":
                tip_x, tip_y, tip_z = limb_tip(
                    -ARM_PIVOT_X, x_deg, y_deg, z_deg, LIMB_LENGTH
                )
                if not (tip_z < ARM_FRONT_CLEARANCE_Z or tip_x <= -ARM_TORSO_WALL_X):
                    errors.append(
                        f"{clip_name}.right_arm[{ts_str}] rot={[x_deg, y_deg, z_deg]}: "
                        f"clips torso (tip=({tip_x:.2f}, {tip_y:.2f}, {tip_z:.2f}); "
                        f"require tipZ < {ARM_FRONT_CLEARANCE_Z} or tipX <= {-ARM_TORSO_WALL_X})"
                    )
                if clip_name in SUBMERGED_CLIPS and x_deg > SUBMERGED_ARM_MAX_X_DEG:
                    errors.append(
                        f"{clip_name}.right_arm[{ts_str}]: submerged arm must stay "
                        f"raised (x <= {SUBMERGED_ARM_MAX_X_DEG} deg), got x={x_deg}"
                    )
            elif limb == "left_arm":
                tip_x, tip_y, tip_z = limb_tip(
                    ARM_PIVOT_X, x_deg, y_deg, z_deg, LIMB_LENGTH
                )
                if not (tip_z < ARM_FRONT_CLEARANCE_Z or tip_x >= ARM_TORSO_WALL_X):
                    errors.append(
                        f"{clip_name}.left_arm[{ts_str}] rot={[x_deg, y_deg, z_deg]}: "
                        f"clips torso (tip=({tip_x:.2f}, {tip_y:.2f}, {tip_z:.2f}); "
                        f"require tipZ < {ARM_FRONT_CLEARANCE_Z} or tipX >= {ARM_TORSO_WALL_X})"
                    )
                if clip_name in SUBMERGED_CLIPS and x_deg > SUBMERGED_ARM_MAX_X_DEG:
                    errors.append(
                        f"{clip_name}.left_arm[{ts_str}]: submerged arm must stay "
                        f"raised (x <= {SUBMERGED_ARM_MAX_X_DEG} deg), got x={x_deg}"
                    )
            elif limb == "right_leg":
                tip_x, tip_y, tip_z = limb_tip(
                    -LEG_PIVOT_X, x_deg, y_deg, z_deg, LIMB_LENGTH
                )
                if tip_x > -LEG_CENTER_WALL_X:
                    errors.append(
                        f"{clip_name}.right_leg[{ts_str}] rot={[x_deg, y_deg, z_deg]}: "
                        f"crosses toward left leg (tip=({tip_x:.2f}, {tip_y:.2f}, "
                        f"{tip_z:.2f}); require tipX <= {-LEG_CENTER_WALL_X})"
                    )
            elif limb == "left_leg":
                tip_x, tip_y, tip_z = limb_tip(
                    LEG_PIVOT_X, x_deg, y_deg, z_deg, LIMB_LENGTH
                )
                if tip_x < LEG_CENTER_WALL_X:
                    errors.append(
                        f"{clip_name}.left_leg[{ts_str}] rot={[x_deg, y_deg, z_deg]}: "
                        f"crosses toward right leg (tip=({tip_x:.2f}, {tip_y:.2f}, "
                        f"{tip_z:.2f}); require tipX >= {LEG_CENTER_WALL_X})"
                    )

    body_data = bones.get("body")
    if isinstance(body_data, dict) and "position" in body_data:
        pos_entries = _parse_valid_track_vectors(body_data["position"])
        if not pos_entries:
            errors.append(
                f"{clip_name}.body.position: missing valid keyframes for bounds check"
            )
        for _ts, ts_str, (px, py, pz) in pos_entries:
            if (
                abs(px) > BODY_POSITION_LIMIT
                or abs(py) > BODY_POSITION_LIMIT
                or abs(pz) > BODY_POSITION_LIMIT
            ):
                errors.append(
                    f"{clip_name}.body.position[{ts_str}]={[px, py, pz]}: "
                    f"exceeds |x|,|y|,|z| <= {BODY_POSITION_LIMIT}"
                )

    return errors


def validate_idle_loop_continuity(clip_name: str, data: Any) -> list[str]:
    """Validate that an idle clip's start (0.0) and end vectors match within 1e-3."""
    errors: list[str] = []
    anim = _extract_animation_entry(clip_name, data)
    if anim is None or not isinstance(anim.get("bones"), dict):
        return [f"{clip_name}: unable to read bones for loop continuity check"]

    bones: dict[str, Any] = anim["bones"]
    checked = 0
    for bone_name, bone_data in bones.items():
        if not isinstance(bone_data, dict):
            continue
        for channel in ("rotation", "position"):
            if channel not in bone_data:
                continue
            entries = _parse_valid_track_vectors(bone_data[channel])
            if len(entries) < 2:
                errors.append(
                    f"{clip_name}.{bone_name}.{channel}: need >= 2 valid keyframes "
                    f"for loop continuity check"
                )
                continue
            checked += 1
            start_vec = entries[0][2]
            end_vec = entries[-1][2]
            deltas = [abs(start_vec[i] - end_vec[i]) for i in range(3)]
            if max(deltas) > IDLE_LOOP_TOLERANCE:
                errors.append(
                    f"{clip_name}.{bone_name}.{channel}: idle loop seam mismatch "
                    f"start={list(start_vec)} vs end={list(end_vec)} "
                    f"(max_delta={max(deltas):.6f} > {IDLE_LOOP_TOLERANCE})"
                )

    if checked == 0:
        errors.append(f"{clip_name}: no valid bone tracks found for loop check")
    return errors


def validate_struggle_idle_continuity(
    struggle_name: str,
    struggle_data: Any,
    idle_name: str,
    idle_data: Any,
) -> list[str]:
    """Validate that struggle start & end poses match paired idle 0.0 pose."""
    errors: list[str] = []
    s_anim = _extract_animation_entry(struggle_name, struggle_data)
    i_anim = _extract_animation_entry(idle_name, idle_data)
    if s_anim is None or not isinstance(s_anim.get("bones"), dict):
        return [f"{struggle_name}: unable to read bones for continuity check"]
    if i_anim is None or not isinstance(i_anim.get("bones"), dict):
        return [f"{idle_name}: unable to read bones for continuity check"]

    s_bones: dict[str, Any] = s_anim["bones"]
    i_bones: dict[str, Any] = i_anim["bones"]
    shared_bones = sorted(set(s_bones.keys()) & set(i_bones.keys()))
    missing_required = sorted(REQUIRED_BONES - set(shared_bones))
    if missing_required:
        errors.append(
            f"{struggle_name} <-> {idle_name}: required bone(s) not present in both "
            f"clips: {missing_required}"
        )
    if not shared_bones:
        return errors or [
            f"{struggle_name} <-> {idle_name}: no shared bones for continuity check"
        ]

    for bone_name in shared_bones:
        s_bone = s_bones[bone_name]
        i_bone = i_bones[bone_name]
        if not isinstance(s_bone, dict) or not isinstance(i_bone, dict):
            continue
        for channel in ("rotation", "position"):
            if channel not in s_bone or channel not in i_bone:
                continue
            s_entries = _parse_valid_track_vectors(s_bone[channel])
            i_entries = _parse_valid_track_vectors(i_bone[channel])
            if len(s_entries) < 2 or len(i_entries) < 1:
                errors.append(
                    f"{struggle_name} <-> {idle_name}.{bone_name}.{channel}: "
                    f"insufficient valid keyframes for continuity check"
                )
                continue

            tol = (
                CONTINUITY_ROTATION_TOLERANCE
                if channel == "rotation"
                else CONTINUITY_POSITION_TOLERANCE
            )
            idle_start = i_entries[0][2]
            struggle_start = s_entries[0][2]
            struggle_end = s_entries[-1][2]

            start_delta = max(abs(struggle_start[k] - idle_start[k]) for k in range(3))
            if start_delta > tol:
                errors.append(
                    f"{struggle_name} <-> {idle_name}.{bone_name}.{channel}: "
                    f"start pose {list(struggle_start)} differs from idle 0.0 "
                    f"{list(idle_start)} (max_delta={start_delta:.4f} > {tol})"
                )

            end_delta = max(abs(struggle_end[k] - idle_start[k]) for k in range(3))
            if end_delta > tol:
                errors.append(
                    f"{struggle_name} <-> {idle_name}.{bone_name}.{channel}: "
                    f"end pose {list(struggle_end)} differs from idle 0.0 "
                    f"{list(idle_start)} (max_delta={end_delta:.4f} > {tol})"
                )

    return errors


def validate_java_parity(client_java_dir: Path) -> list[str]:
    """Verify all 12 clip names are referenced in PlayerAnimatorPlan or Compatibility."""
    plan_path = client_java_dir / "PlayerAnimatorPlan.java"
    compat_path = client_java_dir / "PlayerAnimatorCompatibility.java"
    target = plan_path if plan_path.is_file() else compat_path
    if not target.is_file():
        return [
            f"Neither {plan_path.name} nor {compat_path.name} found under {client_java_dir}"
        ]

    source = target.read_text(encoding="utf-8")
    stripped = strip_java_comments(source)
    missing = [
        clip for clip in sorted(EXPECTED_CLIPS) if f'"{clip}"' not in stripped
    ]
    if missing:
        return [
            f"{target.name}: missing references to {len(missing)} animation clip(s): "
            f"{missing}"
        ]
    return []


def _extract_brace_block(source: str, open_brace_index: int) -> str | None:
    """Return the substring inside a balanced {...} block starting at open_brace_index."""
    depth = 0
    in_quote: str | None = None
    escaped = False
    for idx in range(open_brace_index, len(source)):
        ch = source[idx]
        if in_quote is not None:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == in_quote:
                in_quote = None
            continue
        if ch in ('"', "'"):
            in_quote = ch
        elif ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return source[open_brace_index + 1 : idx]
    return None


def parse_java_clip_ticks(source: str) -> tuple[dict[str, float], list[str]]:
    """Parse clipId -> ticks entries from PlayerAnimatorPlan.clipTicks(String)."""
    stripped = strip_java_comments(source)
    match = _CLIP_TICKS_METHOD_RE.search(stripped)
    if match is None:
        return {}, ["PlayerAnimatorPlan.java: clipTicks(String) method not found"]

    body = _extract_brace_block(stripped, match.end() - 1)
    if body is None:
        return {}, ["PlayerAnimatorPlan.java: unclosed braces in clipTicks(String)"]

    parsed: dict[str, float] = {}
    errors: list[str] = []

    for arrow_match in _SWITCH_ARROW_CASE_RE.finditer(body):
        labels = _QUOTED_LABEL_RE.findall(arrow_match.group(1))
        ticks = float(arrow_match.group(2))
        for clip_id in labels:
            if clip_id in parsed:
                errors.append(
                    f"PlayerAnimatorPlan.java: duplicate clipTicks case for {clip_id!r}"
                )
            parsed[clip_id] = ticks

    for colon_match in _SWITCH_COLON_CASE_RE.finditer(body):
        clip_id = colon_match.group(1)
        ticks = float(colon_match.group(2))
        if clip_id in parsed:
            errors.append(
                f"PlayerAnimatorPlan.java: duplicate clipTicks case for {clip_id!r}"
            )
        parsed[clip_id] = ticks

    if not parsed:
        errors.append(
            "PlayerAnimatorPlan.java: no clip cases parsed inside clipTicks(String)"
        )
    return parsed, errors


def validate_java_clip_ticks_parity(
    client_java_dir: Path,
    clips: dict[str, Any],
) -> list[str]:
    """Verify PlayerAnimatorPlan.clipTicks(clip) == animation_length * 20 for all 12 clips."""
    plan_path = client_java_dir / "PlayerAnimatorPlan.java"
    if not plan_path.is_file():
        return [
            f"{plan_path.name} not found under {client_java_dir} "
            f"(cannot verify clipTicks duration parity)"
        ]

    parsed, errors = parse_java_clip_ticks(plan_path.read_text(encoding="utf-8"))
    if not parsed:
        return errors

    missing = sorted(EXPECTED_CLIPS - set(parsed.keys()))
    extra = sorted(set(parsed.keys()) - EXPECTED_CLIPS)
    if missing:
        errors.append(
            f"{plan_path.name}: clipTicks(String) missing {len(missing)} clip(s): {missing}"
        )
    if extra:
        errors.append(
            f"{plan_path.name}: clipTicks(String) contains unexpected clip(s): {extra}"
        )

    for clip_name in sorted(EXPECTED_CLIPS):
        if clip_name not in parsed:
            continue
        anim = _extract_animation_entry(clip_name, clips.get(clip_name))
        anim_len = anim.get("animation_length") if anim is not None else None
        if not is_finite_number(anim_len):
            errors.append(
                f"{clip_name}: invalid animation_length {anim_len!r} for clipTicks check"
            )
            continue
        expected_ticks = float(anim_len) * TICKS_PER_SECOND
        actual_ticks = parsed[clip_name]
        if abs(actual_ticks - expected_ticks) > CLIP_TICKS_TOLERANCE:
            errors.append(
                f"{plan_path.name}: clipTicks({clip_name!r})={actual_ticks:g} does not "
                f"match {clip_name}.json animation_length * 20 = {expected_ticks:g} "
                f"({anim_len}s)"
            )

    return errors


def _track_axis_spans(
    entries: list[tuple[float, str, tuple[float, float, float]]],
) -> tuple[float, float, float]:
    xs = [vec[0] for _ts, _raw, vec in entries]
    ys = [vec[1] for _ts, _raw, vec in entries]
    zs = [vec[2] for _ts, _raw, vec in entries]
    return (max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs))


def validate_struggle_vertical_leg_lift(clip_name: str, data: Any) -> list[str]:
    """Verify active struggles lift right_leg vertically UP without straight-leg forward kick."""
    errors: list[str] = []
    anim = _extract_animation_entry(clip_name, data)
    if anim is None or not isinstance(anim.get("bones"), dict):
        return [f"{clip_name}: unable to read bones for vertical leg-lift check"]

    bones: dict[str, Any] = anim["bones"]
    r_leg = bones.get("right_leg")
    if not isinstance(r_leg, dict):
        return [f"{clip_name}.right_leg: missing bone definition"]

    min_peak_y = (
        HIGH_LIFT_MIN_LEG_Y
        if clip_name in HIGH_LIFT_STRUGGLE_CLIPS
        else DEEP_LIFT_MIN_LEG_Y
    )
    pos_entries = _parse_valid_track_vectors(r_leg.get("position"))
    if not pos_entries:
        errors.append(
            f"{clip_name}.right_leg.position: missing vertical upward lift track "
            f"(require peak y >= {min_peak_y})"
        )
    else:
        peak_y = max(vec[1] for _ts, _raw, vec in pos_entries)
        if peak_y < min_peak_y:
            errors.append(
                f"{clip_name}.right_leg.position: peak vertical lift y={peak_y:.2f} "
                f"< required {min_peak_y:.2f}"
            )

    rot_entries = _parse_valid_track_vectors(r_leg.get("rotation"))
    if not rot_entries:
        errors.append(
            f"{clip_name}.right_leg.rotation: missing rotation keyframes for kick check"
        )
    else:
        for _ts, ts_str, (x_deg, _y_deg, _z_deg) in rot_entries:
            if x_deg < STRUGGLE_LEG_MIN_ROT_X_DEG:
                errors.append(
                    f"{clip_name}.right_leg.rotation[{ts_str}]: forward pitch "
                    f"x={x_deg:.1f} deg < {STRUGGLE_LEG_MIN_ROT_X_DEG:.1f} deg "
                    f"(straight-leg forward kick regression)"
                )

    l_leg = bones.get("left_leg")
    if isinstance(l_leg, dict) and "position" in l_leg:
        l_pos_entries = _parse_valid_track_vectors(l_leg.get("position"))
        if not l_pos_entries:
            errors.append(
                f"{clip_name}.left_leg.position: invalid position keyframes"
            )
        else:
            max_abs_y = max(abs(vec[1]) for _ts, _raw, vec in l_pos_entries)
            if max_abs_y > BRACED_LEG_MAX_ABS_Y:
                errors.append(
                    f"{clip_name}.left_leg.position: bracing leg lifted "
                    f"(max |y|={max_abs_y:.2f} > {BRACED_LEG_MAX_ABS_Y:.2f})"
                )

    return errors


def validate_idle_amplitude(clip_name: str, data: Any) -> list[str]:
    """Verify trapped-idle clips have clearly readable third-person torso/arm/body/leg motion."""
    errors: list[str] = []
    anim = _extract_animation_entry(clip_name, data)
    if anim is None or not isinstance(anim.get("bones"), dict):
        return [f"{clip_name}: unable to read bones for idle amplitude check"]

    bones: dict[str, Any] = anim["bones"]

    torso = bones.get("torso")
    torso_rot = (
        _parse_valid_track_vectors(torso.get("rotation"))
        if isinstance(torso, dict)
        else []
    )
    if not torso_rot:
        errors.append(f"{clip_name}.torso.rotation: missing keyframes")
    else:
        max_span = max(_track_axis_spans(torso_rot))
        if max_span < IDLE_MIN_TORSO_SPAN_DEG:
            errors.append(
                f"{clip_name}.torso.rotation: max axis span {max_span:.1f} deg "
                f"< {IDLE_MIN_TORSO_SPAN_DEG:.1f} deg (too subtle in third-person)"
            )

    for arm in ("right_arm", "left_arm"):
        arm_data = bones.get(arm)
        arm_rot = (
            _parse_valid_track_vectors(arm_data.get("rotation"))
            if isinstance(arm_data, dict)
            else []
        )
        if not arm_rot:
            errors.append(f"{clip_name}.{arm}.rotation: missing keyframes")
        else:
            max_span = max(_track_axis_spans(arm_rot))
            if max_span < IDLE_MIN_ARM_SPAN_DEG:
                errors.append(
                    f"{clip_name}.{arm}.rotation: max axis span {max_span:.1f} deg "
                    f"< {IDLE_MIN_ARM_SPAN_DEG:.1f} deg (too subtle in third-person)"
                )

    body = bones.get("body")
    body_pos = (
        _parse_valid_track_vectors(body.get("position"))
        if isinstance(body, dict)
        else []
    )
    if not body_pos:
        errors.append(f"{clip_name}.body.position: missing breathing heave track")
    else:
        y_span = _track_axis_spans(body_pos)[1]
        if y_span < IDLE_MIN_BODY_Y_SPAN:
            errors.append(
                f"{clip_name}.body.position: vertical breathing heave span "
                f"{y_span:.2f} < {IDLE_MIN_BODY_Y_SPAN:.2f}"
            )

    for leg in ("right_leg", "left_leg"):
        leg_data = bones.get(leg)
        leg_pos = (
            _parse_valid_track_vectors(leg_data.get("position"))
            if isinstance(leg_data, dict)
            else []
        )
        if not leg_pos:
            errors.append(
                f"{clip_name}.{leg}.position: missing alternating vertical leg-tug track"
            )
        else:
            peak_y = max(vec[1] for _ts, _raw, vec in leg_pos)
            if peak_y < IDLE_MIN_LEG_LIFT_Y:
                errors.append(
                    f"{clip_name}.{leg}.position: peak vertical tug y={peak_y:.2f} "
                    f"< {IDLE_MIN_LEG_LIFT_Y:.2f}"
                )

    return errors


def _sample_valid_clip(
    clip_name: str,
    *,
    loop: bool,
    length: float = 1.0,
    arm_x: float = -10.0,
    arm_z_out: float = 18.0,
) -> dict[str, Any]:
    """Build a minimal valid GeckoLib 1.8.0 clip dictionary for validator self-tests."""
    times = ["0.0", "0.25", "0.5", "0.75", f"{length}"]

    def track(vec: list[float], easing: str = "easeInOutSine") -> dict[str, Any]:
        return {ts: {"vector": list(vec), "easing": easing} for ts in times}

    # Right arm overhead (arm_x < -90) splays outward with negative Z; hanging splays with positive Z.
    r_arm_z = -abs(arm_z_out) if arm_x < -90.0 else abs(arm_z_out)
    l_arm_z = -r_arm_z

    return {
        "format_version": FORMAT_VERSION,
        "animations": {
            clip_name: {
                "loop": loop,
                "animation_length": length,
                "bones": {
                    "body": {"position": track([0.0, 0.0, 0.0], "linear")},
                    "torso": {"rotation": track([4.0, 0.0, 0.0])},
                    "right_arm": {"rotation": track([arm_x, 0.0, r_arm_z])},
                    "left_arm": {"rotation": track([arm_x, 0.0, l_arm_z])},
                    "right_leg": {"rotation": track([0.0, 0.0, 4.0])},
                    "left_leg": {"rotation": track([0.0, 0.0, -4.0])},
                },
            }
        },
    }


class PlayerAnimationValidatorSelfTests(unittest.TestCase):
    """Self-tests verifying FK math and every regression guard catches bad inputs."""

    def test_limb_tip_forward_kinematics_conventions(self) -> None:
        # Neutral hanging right arm: straight down (0, +10, 0) at pivot -5.
        rx, ry, rz = limb_tip(-5.0, 0.0, 0.0, 0.0, 10.0)
        self.assertAlmostEqual(rx, -5.0, places=6)
        self.assertAlmostEqual(ry, 10.0, places=6)
        self.assertAlmostEqual(rz, 0.0, places=6)

        # Forward pitch -90 deg sends tip to z = -10 (in front of chest).
        fx, fy, fz = limb_tip(-5.0, -90.0, 0.0, 0.0, 10.0)
        self.assertAlmostEqual(fx, -5.0, places=6)
        self.assertAlmostEqual(fy, 0.0, places=6)
        self.assertAlmostEqual(fz, -10.0, places=6)

        # Hanging right arm with positive Z roll splays outward (x < -5); negative Z clips inward.
        out_x, _, _ = limb_tip(-5.0, -10.0, 0.0, 16.0, 10.0)
        in_x, _, _ = limb_tip(-5.0, -10.0, 0.0, -16.0, 10.0)
        self.assertLess(out_x, -6.5)
        self.assertGreater(in_x, -4.0)

        # Overhead right arm (-140 deg) has negative y1, so negative Z splays outward (x < -5).
        ov_x, ov_y, _ = limb_tip(-5.0, -140.0, 0.0, -14.0, 10.0)
        self.assertLess(ov_x, -6.0)
        self.assertLess(ov_y, 0.0)

    def test_schema_guards_reject_regressions(self) -> None:
        valid = _sample_valid_clip("trapped_board_idle", loop=True)
        self.assertEqual(validate_clip_schema("trapped_board_idle", valid), [])

        # Reject 'head' bone (head-look lock regression).
        with_head = _sample_valid_clip("trapped_board_idle", loop=True)
        with_head["animations"]["trapped_board_idle"]["bones"]["head"] = {
            "rotation": {
                "0.0": {"vector": [0, 0, 0], "easing": "linear"},
                "1.0": {"vector": [0, 0, 0], "easing": "linear"},
            }
        }
        self.assertTrue(
            any("head" in e for e in validate_clip_schema("trapped_board_idle", with_head))
        )

        # Reject bare JSON array keyframe (Ease.CONSTANT teleport snap regression).
        bare_array = _sample_valid_clip("trapped_board_idle", loop=True)
        bare_array["animations"]["trapped_board_idle"]["bones"]["right_arm"]["rotation"][
            "0.5"
        ] = [-10, 0, 18]
        self.assertTrue(
            any(
                "bare JSON array" in e
                for e in validate_clip_schema("trapped_board_idle", bare_array)
            )
        )

        # Reject missing legs.
        no_legs = _sample_valid_clip("trapped_board_idle", loop=True)
        del no_legs["animations"]["trapped_board_idle"]["bones"]["left_leg"]
        self.assertTrue(
            any(
                "left_leg" in e
                for e in validate_clip_schema("trapped_board_idle", no_legs)
            )
        )

        # Reject < 5 keyframes on primary moving bones.
        stub = _sample_valid_clip("trapped_board_idle", loop=True)
        stub["animations"]["trapped_board_idle"]["bones"]["torso"]["rotation"] = {
            "0.0": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
            "0.5": {"vector": [4, 0, 0], "easing": "easeInOutSine"},
            "1.0": {"vector": [0, 0, 0], "easing": "easeInOutSine"},
        }
        self.assertTrue(
            any(">= 5" in e for e in validate_clip_schema("trapped_board_idle", stub))
        )

        # Reject non-finite timestamp ("NaN") and non-finite vector element.
        nan_ts = _sample_valid_clip("trapped_board_idle", loop=True)
        nan_ts["animations"]["trapped_board_idle"]["bones"]["right_leg"]["rotation"][
            "NaN"
        ] = {"vector": [0.0, 0.0, 4.0], "easing": "linear"}
        self.assertTrue(
            any(
                "non-finite" in e
                for e in validate_clip_schema("trapped_board_idle", nan_ts)
            )
        )

        # Reject excessive body position offset.
        bad_body = _sample_valid_clip("trapped_board_idle", loop=True)
        bad_body["animations"]["trapped_board_idle"]["bones"]["body"]["position"][
            "0.5"
        ]["vector"] = [0.0, -1.5, 0.0]
        self.assertTrue(validate_clip_fk("trapped_board_idle", bad_body))

    def test_fk_and_continuity_guards_reject_regressions(self) -> None:
        clip = _sample_valid_clip("trapped_board_idle", loop=True)
        self.assertEqual(validate_clip_fk("trapped_board_idle", clip), [])

        # Torso-clipping arm (z = -20 while hanging).
        clipping = _sample_valid_clip("trapped_board_idle", loop=True)
        clipping["animations"]["trapped_board_idle"]["bones"]["right_arm"]["rotation"][
            "0.5"
        ]["vector"] = [-10.0, 0.0, -20.0]
        self.assertTrue(validate_clip_fk("trapped_board_idle", clipping))

        # Crossing right leg (z = -15).
        crossing = _sample_valid_clip("trapped_board_idle", loop=True)
        crossing["animations"]["trapped_board_idle"]["bones"]["right_leg"]["rotation"][
            "0.5"
        ]["vector"] = [0.0, 0.0, -15.0]
        self.assertTrue(validate_clip_fk("trapped_board_idle", crossing))

        # Submerged arm dropped below -110 deg.
        sub_bad = _sample_valid_clip(
            "trapped_submerged_idle", loop=True, arm_x=-135.0, arm_z_out=16.0
        )
        self.assertEqual(validate_clip_fk("trapped_submerged_idle", sub_bad), [])
        sub_bad["animations"]["trapped_submerged_idle"]["bones"]["left_arm"]["rotation"][
            "0.5"
        ]["vector"] = [-95.0, 0.0, 16.0]
        self.assertTrue(validate_clip_fk("trapped_submerged_idle", sub_bad))

        # Struggle <-> idle mismatch.
        idle = _sample_valid_clip("trapped_board_idle", loop=True)
        struggle = _sample_valid_clip("struggle_board", loop=False)
        self.assertEqual(
            validate_struggle_idle_continuity(
                "struggle_board", struggle, "trapped_board_idle", idle
            ),
            [],
        )
        struggle["animations"]["struggle_board"]["bones"]["torso"]["rotation"]["1.0"][
            "vector"
        ] = [8.0, 0.0, 0.0]
        self.assertTrue(
            validate_struggle_idle_continuity(
                "struggle_board", struggle, "trapped_board_idle", idle
            )
        )

    def test_java_parity_ignores_commented_clip_names(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            java_dir = Path(tmp)
            lines = ["public class PlayerAnimatorPlan {"]
            for clip in sorted(EXPECTED_CLIPS):
                if clip == "struggle_web":
                    lines.append(f'    // "{clip}"')
                else:
                    lines.append(f'    String x_{clip} = "{clip}";')
            lines.append("}")
            (java_dir / "PlayerAnimatorPlan.java").write_text(
                "\n".join(lines), encoding="utf-8"
            )
            errs = validate_java_parity(java_dir)
            self.assertEqual(len(errs), 1)
            self.assertIn("struggle_web", errs[0])

    def test_java_clip_ticks_parity_rejects_mismatch(self) -> None:
        lengths = {
            "trapped_board_idle": 2.2,
            "trapped_shallow_idle": 2.2,
            "trapped_waist_idle": 2.4,
            "trapped_chest_idle": 1.8,
            "trapped_submerged_idle": 1.4,
            "trapped_web_idle": 1.6,
            "struggle_board": 0.65,
            "struggle_shallow": 0.65,
            "struggle_waist": 0.70,
            "struggle_chest": 0.70,
            "struggle_submerged": 0.65,
            "struggle_web": 0.60,
        }
        clips = {
            clip: _sample_valid_clip(
                clip, loop=(clip in IDLE_CLIPS), length=length
            )
            for clip, length in lengths.items()
        }

        def build_plan(overrides: dict[str, float] | None = None, omit: str | None = None) -> str:
            ticks_map = {k: v * TICKS_PER_SECOND for k, v in lengths.items()}
            if overrides:
                ticks_map.update(overrides)
            lines = [
                "public final class PlayerAnimatorPlan {",
                "    public static double clipTicks(String clipId) {",
                "        return switch (clipId) {",
            ]
            for clip in sorted(EXPECTED_CLIPS):
                if clip == omit:
                    lines.append(f'            // case "{clip}" -> {ticks_map[clip]:.1f};')
                else:
                    lines.append(f'            case "{clip}" -> {ticks_map[clip]:.1f};')
            lines.extend(["            default -> 0.0;", "        };", "    }", "}"])
            return "\n".join(lines)

        with tempfile.TemporaryDirectory() as tmp:
            java_dir = Path(tmp)
            plan_path = java_dir / "PlayerAnimatorPlan.java"

            # Exact parity passes cleanly.
            plan_path.write_text(build_plan(), encoding="utf-8")
            self.assertEqual(validate_java_clip_ticks_parity(java_dir, clips), [])

            # Duration mismatch fails (e.g., 40.0 ticks instead of 44.0 for 2.2s).
            plan_path.write_text(
                build_plan(overrides={"trapped_board_idle": 40.0}), encoding="utf-8"
            )
            errs = validate_java_clip_ticks_parity(java_dir, clips)
            self.assertEqual(len(errs), 1)
            self.assertIn("trapped_board_idle", errs[0])
            self.assertIn("40", errs[0])
            self.assertIn("44", errs[0])

            # Commented-out case is rejected as missing.
            plan_path.write_text(build_plan(omit="trapped_web_idle"), encoding="utf-8")
            errs = validate_java_clip_ticks_parity(java_dir, clips)
            self.assertTrue(any("trapped_web_idle" in e for e in errs))

            # Missing clipTicks method is rejected.
            plan_path.write_text("public final class PlayerAnimatorPlan {}", encoding="utf-8")
            errs = validate_java_clip_ticks_parity(java_dir, clips)
            self.assertTrue(any("clipTicks" in e for e in errs))

    def test_vertical_leg_lift_and_idle_amplitude_guards_reject_regressions(
        self,
    ) -> None:
        # Valid vertical leg-lift struggle passes.
        good_struggle = _sample_valid_clip("struggle_board", loop=False)
        good_struggle["animations"]["struggle_board"]["bones"]["right_leg"]["position"] = {
            "0.0": {"vector": [0.0, 0.0, 0.0], "easing": "linear"},
            "0.5": {"vector": [0.0, 2.9, -0.3], "easing": "easeOutCubic"},
            "1.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeOutSine"},
        }
        good_struggle["animations"]["struggle_board"]["bones"]["right_leg"]["rotation"][
            "0.5"
        ]["vector"] = [-22.0, 0.0, 12.0]
        good_struggle["animations"]["struggle_board"]["bones"]["left_leg"]["position"] = {
            "0.0": {"vector": [0.0, 0.0, 0.0], "easing": "linear"},
            "1.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeOutSine"},
        }
        self.assertEqual(
            validate_struggle_vertical_leg_lift("struggle_board", good_struggle), []
        )

        # Reject forward-kick regression (x = -58 deg) with missing vertical lift.
        forward_kick = _sample_valid_clip("struggle_board", loop=False)
        forward_kick["animations"]["struggle_board"]["bones"]["right_leg"]["rotation"][
            "0.5"
        ]["vector"] = [-58.0, 0.0, 12.0]
        kick_errs = validate_struggle_vertical_leg_lift("struggle_board", forward_kick)
        self.assertTrue(any("position" in e for e in kick_errs))
        self.assertTrue(any("forward kick" in e for e in kick_errs))

        # Reject shallow peak vertical lift (< 2.2 on struggle_shallow).
        low_lift = _sample_valid_clip("struggle_shallow", loop=False)
        low_lift["animations"]["struggle_shallow"]["bones"]["right_leg"]["position"] = {
            "0.0": {"vector": [0.0, 0.0, 0.0], "easing": "linear"},
            "0.5": {"vector": [0.0, 1.4, -0.2], "easing": "easeOutCubic"},
            "1.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeOutSine"},
        }
        self.assertTrue(
            any(
                "peak vertical lift" in e
                for e in validate_struggle_vertical_leg_lift(
                    "struggle_shallow", low_lift
                )
            )
        )

        # Reject flat micro-wobble idle clip; accept expressive idle clip.
        flat_idle = _sample_valid_clip("trapped_board_idle", loop=True)
        flat_errs = validate_idle_amplitude("trapped_board_idle", flat_idle)
        self.assertGreaterEqual(len(flat_errs), 5)

        lively_idle = _sample_valid_clip("trapped_board_idle", loop=True)
        l_bones = lively_idle["animations"]["trapped_board_idle"]["bones"]
        l_bones["body"]["position"]["0.25"]["vector"] = [0.0, -0.45, 0.0]
        l_bones["body"]["position"]["0.75"]["vector"] = [0.0, 0.55, 0.0]
        l_bones["torso"]["rotation"]["0.25"]["vector"] = [-4.0, 8.0, -6.0]
        l_bones["torso"]["rotation"]["0.75"]["vector"] = [8.0, -8.0, 6.0]
        l_bones["right_arm"]["rotation"]["0.25"]["vector"] = [-30.0, 0.0, 26.0]
        l_bones["right_arm"]["rotation"]["0.75"]["vector"] = [-4.0, 0.0, 20.0]
        l_bones["left_arm"]["rotation"]["0.25"]["vector"] = [-4.0, 0.0, -20.0]
        l_bones["left_arm"]["rotation"]["0.75"]["vector"] = [-30.0, 0.0, -26.0]
        l_bones["right_leg"]["position"] = {
            "0.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeInOutSine"},
            "0.5": {"vector": [0.0, 0.7, -0.1], "easing": "easeOutCubic"},
            "1.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeInOutSine"},
        }
        l_bones["left_leg"]["position"] = {
            "0.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeInOutSine"},
            "0.75": {"vector": [0.0, 0.7, -0.1], "easing": "easeOutCubic"},
            "1.0": {"vector": [0.0, 0.0, 0.0], "easing": "easeInOutSine"},
        }
        self.assertEqual(
            validate_idle_amplitude("trapped_board_idle", lively_idle), []
        )


class PlayerAnimationRepositoryTests(unittest.TestCase):
    """Repository-level validation for all 12 MFQM player_animation JSON clips."""

    def _load_expected_clips(self) -> dict[str, Any]:
        dir_errors = validate_clip_directory(ANIM_DIR)
        if dir_errors:
            self.fail("\n".join(dir_errors))
        loaded: dict[str, Any] = {}
        load_errors: list[str] = []
        for clip_name in sorted(EXPECTED_CLIPS):
            path = ANIM_DIR / f"{clip_name}.json"
            try:
                loaded[clip_name] = load_json_strict(path)
            except (OSError, ValueError) as exc:
                load_errors.append(f"{path.name}: failed to load JSON: {exc}")
        if load_errors:
            self.fail("\n".join(load_errors))
        return loaded

    def test_exact_twelve_clip_completeness_and_naming(self) -> None:
        errors = validate_clip_directory(ANIM_DIR)
        self.assertEqual(errors, [], "\n".join(errors))

    def test_schema_and_geckolib_serializer_compliance(self) -> None:
        clips = self._load_expected_clips()
        errors: list[str] = []
        for clip_name in sorted(clips):
            errors.extend(validate_clip_schema(clip_name, clips[clip_name]))
        self.assertEqual(errors, [], "\n".join(errors))

    def test_forward_kinematics_non_clipping_and_bounds(self) -> None:
        clips = self._load_expected_clips()
        errors: list[str] = []
        for clip_name in sorted(clips):
            errors.extend(validate_clip_fk(clip_name, clips[clip_name]))
        self.assertEqual(errors, [], "\n".join(errors))

    def test_idle_loop_continuity(self) -> None:
        clips = self._load_expected_clips()
        errors: list[str] = []
        for clip_name in IDLE_CLIPS:
            errors.extend(validate_idle_loop_continuity(clip_name, clips[clip_name]))
        self.assertEqual(errors, [], "\n".join(errors))

    def test_struggle_to_idle_continuity(self) -> None:
        clips = self._load_expected_clips()
        errors: list[str] = []
        for struggle_name, idle_name in STRUGGLE_TO_IDLE.items():
            errors.extend(
                validate_struggle_idle_continuity(
                    struggle_name,
                    clips[struggle_name],
                    idle_name,
                    clips[idle_name],
                )
            )
        self.assertEqual(errors, [], "\n".join(errors))

    def test_java_clip_reference_parity(self) -> None:
        errors = validate_java_parity(CLIENT_JAVA_DIR)
        self.assertEqual(errors, [], "\n".join(errors))

    def test_java_clip_ticks_parity(self) -> None:
        clips = self._load_expected_clips()
        errors = validate_java_clip_ticks_parity(CLIENT_JAVA_DIR, clips)
        self.assertEqual(errors, [], "\n".join(errors))

    def test_struggle_vertical_leg_lift_no_forward_kick(self) -> None:
        clips = self._load_expected_clips()
        errors: list[str] = []
        for clip_name in STRUGGLE_CLIPS:
            errors.extend(
                validate_struggle_vertical_leg_lift(clip_name, clips[clip_name])
            )
        self.assertEqual(errors, [], "\n".join(errors))

    def test_idle_clips_visible_amplitude(self) -> None:
        clips = self._load_expected_clips()
        errors: list[str] = []
        for clip_name in IDLE_CLIPS:
            errors.extend(validate_idle_amplitude(clip_name, clips[clip_name]))
        self.assertEqual(errors, [], "\n".join(errors))


if __name__ == "__main__":
    unittest.main()
