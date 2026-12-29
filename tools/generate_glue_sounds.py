"""Verify glue, sticky-board, and struggle Foley sound assets for MFQM (with offline procedural fallback).

Packaged assets in src/main/resources/assets/mfqm/sounds/{glue,sticky_board,struggle}/
(23 events, 75 mono 44,100 Hz Ogg Vorbis files) are layered and mastered from verified
CC0 1.0 Public Domain real Foley recordings documented in NOTICE.md.

The `--verify` mode validates sounds.json and every packaged mono 44,100 Hz Ogg Vorbis
bitstream using pure Python stdlib. The `--generate` mode retains the offline v3 Physical
Foley DSP engine (pure Python + NumPy) as a self-contained procedural fallback.
"""

from __future__ import annotations

import argparse
import json
import math
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile
import wave
import zlib


SAMPLE_RATE = 44100
CHANNELS = 1
SAMPLE_WIDTH = 2

ROOT = Path(__file__).resolve().parents[1]
ASSETS_MFQM = ROOT / "src" / "main" / "resources" / "assets" / "mfqm"
SOUNDS_DIR = ASSETS_MFQM / "sounds"
SOUNDS_JSON = ASSETS_MFQM / "sounds.json"

PRESERVED_BEE_EVENTS: dict[str, dict[str, object]] = {
    "mob.bee.hurt": {
        "subtitle": "sound.mfqm.mob.bee.hurt",
        "sounds": ["mfqm:mob/bee/hurt"],
    },
    "mob.bee.say": {
        "subtitle": "sound.mfqm.mob.bee.say",
        "sounds": ["mfqm:mob/bee/say"],
    },
}

MANAGED_SOUND_GROUPS = ("glue", "sticky_board", "struggle")

# Ordered specification of all 23 managed events (18 glue/sticky_board + 5 multi-material struggle)
# with 4 distinct compositional variants on all high-frequency gameplay events (75 files total).
EVENT_SPECS: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("glue.enter", ("glue/enter_1", "glue/enter_2", "glue/enter_3")),
    ("glue.wade", ("glue/wade_1", "glue/wade_2", "glue/wade_3", "glue/wade_4")),
    ("glue.struggle", ("glue/struggle_1", "glue/struggle_2", "glue/struggle_3", "glue/struggle_4")),
    ("glue.stretch", ("glue/stretch_1", "glue/stretch_2", "glue/stretch_3", "glue/stretch_4")),
    ("glue.snap", ("glue/snap_1", "glue/snap_2", "glue/snap_3", "glue/snap_4")),
    ("glue.pour", ("glue/pour_1", "glue/pour_2")),
    ("glue.scoop", ("glue/scoop_1", "glue/scoop_2")),
    ("glue.boot_stuck", ("glue/boot_stuck_1", "glue/boot_stuck_2", "glue/boot_stuck_3")),
    ("glue.boot_recover", ("glue/boot_recover_1", "glue/boot_recover_2", "glue/boot_recover_3")),
    ("glue.sole_step", ("glue/sole_step_1", "glue/sole_step_2", "glue/sole_step_3", "glue/sole_step_4")),
    ("glue.scrape", ("glue/scrape_1", "glue/scrape_2", "glue/scrape_3")),
    ("sticky_board.place", ("sticky_board/place_1", "sticky_board/place_2")),
    ("sticky_board.break", ("sticky_board/break_1", "sticky_board/break_2")),
    ("sticky_board.step", ("sticky_board/step_1", "sticky_board/step_2", "sticky_board/step_3", "sticky_board/step_4")),
    ("sticky_board.reveal", ("sticky_board/reveal_1", "sticky_board/reveal_2")),
    ("sticky_board.struggle", ("sticky_board/struggle_1", "sticky_board/struggle_2", "sticky_board/struggle_3", "sticky_board/struggle_4")),
    ("sticky_board.release", ("sticky_board/release_1", "sticky_board/release_2", "sticky_board/release_3")),
    ("sticky_board.coat", ("sticky_board/coat_1", "sticky_board/coat_2")),
    ("struggle.mud", ("struggle/mud_1", "struggle/mud_2", "struggle/mud_3", "struggle/mud_4")),
    ("struggle.sand", ("struggle/sand_1", "struggle/sand_2", "struggle/sand_3", "struggle/sand_4")),
    ("struggle.resin", ("struggle/resin_1", "struggle/resin_2", "struggle/resin_3", "struggle/resin_4")),
    ("struggle.web", ("struggle/web_1", "struggle/web_2", "struggle/web_3", "struggle/web_4")),
    ("struggle.liquid", ("struggle/liquid_1", "struggle/liquid_2", "struggle/liquid_3", "struggle/liquid_4")),
)


def deterministic_seed(label: str) -> int:
    """Return a platform-independent 32-bit unsigned seed from a string label."""
    return zlib.crc32(f"mfqm:audio:v3.1:{label}".encode("utf-8")) & 0xFFFFFFFF


def resolve_ffmpeg(explicit_path: str | None = None) -> str:
    """Resolve an ffmpeg executable via CLI, env, PATH, or optional imageio_ffmpeg."""
    if explicit_path:
        candidate = Path(explicit_path)
        if candidate.is_file():
            return str(candidate)
        resolved = shutil.which(explicit_path)
        if resolved:
            return resolved
        raise RuntimeError(f"Specified --ffmpeg executable not found: {explicit_path}")

    env_ff = os.environ.get("FFMPEG_EXE")
    if env_ff:
        candidate = Path(env_ff)
        if candidate.is_file():
            return str(candidate)
        resolved = shutil.which(env_ff)
        if resolved:
            return resolved
        raise RuntimeError(f"FFMPEG_EXE does not point to an executable: {env_ff}")

    which_ff = shutil.which("ffmpeg")
    if which_ff:
        return which_ff

    try:
        import imageio_ffmpeg  # type: ignore[import-not-found]

        ff = imageio_ffmpeg.get_ffmpeg_exe()
        if ff and Path(ff).is_file():
            return str(Path(ff))
    except Exception:
        pass

    raise RuntimeError(
        "Unable to locate ffmpeg executable. Pass --ffmpeg <path>, set FFMPEG_EXE, "
        "add ffmpeg to PATH, or install imageio_ffmpeg in the active Python environment."
    )


def build_sounds_json_data(existing: dict[str, object] | None = None) -> dict[str, object]:
    """Build sounds.json dict preserving non-managed entries (e.g. mob.bee.*) verbatim."""
    managed_ids = {event_id for event_id, _ in EVENT_SPECS}
    result: dict[str, object] = {}

    if existing:
        for key, value in existing.items():
            if key not in managed_ids:
                result[key] = value
    for bee_key, bee_val in PRESERVED_BEE_EVENTS.items():
        if bee_key not in result:
            result[bee_key] = bee_val

    for event_id, stems in EVENT_SPECS:
        result[event_id] = {
            "subtitle": f"sound.mfqm.{event_id}",
            "sounds": [f"mfqm:{stem}" for stem in stems],
        }
    return result


def write_sounds_json(path: Path = SOUNDS_JSON) -> None:
    """Write sounds.json cleanly as UTF-8 without BOM while preserving existing entries."""
    existing: dict[str, object] | None = None
    if path.is_file():
        raw = path.read_bytes()
        if raw.startswith(b"\xef\xbb\xbf"):
            raw = raw[3:]
        parsed = json.loads(raw.decode("utf-8"))
        if isinstance(parsed, dict):
            existing = parsed

    data = build_sounds_json_data(existing)
    text = json.dumps(data, indent=4, ensure_ascii=False) + "\n"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


# ---------------------------------------------------------------------------
# Pure-stdlib Ogg Vorbis verification (zero numpy / zero ffmpeg dependency)
# ---------------------------------------------------------------------------


def parse_ogg_vorbis_header(path: Path) -> dict[str, int | float]:
    """Parse Ogg page framing and Vorbis identification header with pure stdlib."""
    data = path.read_bytes()
    size = len(data)
    if size <= 1024:
        raise ValueError(f"file size {size} bytes is <= 1024 bytes")
    if data[:4] != b"OggS":
        raise ValueError("missing OggS capture pattern at byte 0")

    offset = 0
    page_count = 0
    first_packet = bytearray()
    collecting_first_packet = True
    last_granule = -1
    saw_bos = False
    saw_eos = False
    stream_serial: int | None = None

    while offset < size:
        if saw_eos:
            raise ValueError(f"unexpected trailing data after Ogg EOS at byte {offset}")
        if offset + 27 > size:
            raise ValueError(f"truncated Ogg page header at byte {offset}")
        capture, ogg_ver, header_type, granule, serial, seq, _crc, num_segs = struct.unpack_from(
            "<4sBBqIIIB", data, offset
        )
        if capture != b"OggS":
            raise ValueError(f"invalid OggS capture pattern at byte {offset}")
        if ogg_ver != 0:
            raise ValueError(f"unsupported Ogg version {ogg_ver} on page {page_count}")
        if page_count == 0:
            stream_serial = serial
            if not (header_type & 0x02):
                raise ValueError("first Ogg page missing BOS flag")
            saw_bos = True
        elif serial != stream_serial:
            raise ValueError(f"unexpected bitstream serial mismatch on page {page_count}")
        if header_type & 0x04:
            saw_eos = True

        seg_start = offset + 27
        seg_end = seg_start + num_segs
        if seg_end > size:
            raise ValueError(f"truncated Ogg segment table on page {page_count}")
        seg_table = data[seg_start:seg_end]
        payload_len = sum(seg_table)
        payload_start = seg_end
        payload_end = payload_start + payload_len
        if payload_end > size:
            raise ValueError(f"truncated Ogg page payload on page {page_count}")

        if collecting_first_packet:
            pos = payload_start
            for lacing in seg_table:
                first_packet.extend(data[pos : pos + lacing])
                pos += lacing
                if lacing < 255:
                    collecting_first_packet = False
                    break

        if granule >= 0:
            last_granule = granule
        offset = payload_end
        page_count += 1

    if not saw_bos or not saw_eos:
        raise ValueError(f"incomplete Ogg stream framing (bos={saw_bos}, eos={saw_eos})")
    if len(first_packet) < 30 or bytes(first_packet[:7]) != b"\x01vorbis":
        raise ValueError("missing Vorbis identification header (\\x01vorbis)")

    vorbis_ver, channels, sample_rate, _br_max, _br_nom, _br_min, _blocksize, framing = struct.unpack_from(
        "<IBIiiiBB", first_packet, 7
    )
    if vorbis_ver != 0:
        raise ValueError(f"unexpected Vorbis version {vorbis_ver}, expected 0")
    if channels != 1:
        raise ValueError(f"expected mono (channels=1), found channels={channels}")
    if sample_rate != SAMPLE_RATE:
        raise ValueError(f"expected sample_rate={SAMPLE_RATE}, found {sample_rate}")
    if (framing & 1) != 1:
        raise ValueError("invalid Vorbis identification framing bit")

    duration = (last_granule / sample_rate) if last_granule > 0 else 0.0
    if duration < 0.12 or duration > 1.25:
        raise ValueError(f"unexpected decoded duration {duration:.3f}s (expected 0.12s..1.25s)")

    return {
        "bytes": size,
        "pages": page_count,
        "version": vorbis_ver,
        "channels": channels,
        "sample_rate": sample_rate,
        "duration": duration,
    }


def verify_assets(sounds_json_path: Path = SOUNDS_JSON, sounds_dir: Path = SOUNDS_DIR) -> list[str]:
    """Verify sounds.json integrity, file references, orphan checks, and Ogg headers."""
    errors: list[str] = []

    if not sounds_json_path.is_file():
        return [f"missing sounds.json: {sounds_json_path}"]

    raw = sounds_json_path.read_bytes()
    if raw.startswith(b"\xef\xbb\xbf"):
        errors.append("sounds.json must be UTF-8 without BOM")
        raw = raw[3:]

    try:
        sounds_data = json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        return errors + [f"invalid UTF-8 JSON in sounds.json: {exc}"]

    if not isinstance(sounds_data, dict):
        return errors + ["sounds.json root must be a JSON object"]

    for bee_event, expected_entry in PRESERVED_BEE_EVENTS.items():
        if bee_event not in sounds_data:
            errors.append(f"missing preserved event in sounds.json: {bee_event}")
        elif sounds_data[bee_event] != expected_entry:
            errors.append(f"preserved event modified in sounds.json: {bee_event}")

    referenced_managed_paths: set[Path] = set()
    for event_id, definition in sounds_data.items():
        if not isinstance(definition, dict):
            errors.append(f"event {event_id} must map to an object")
            continue
        if "category" in definition:
            errors.append(f"legacy 'category' key not allowed on event: {event_id}")
        entries = definition.get("sounds")
        if not isinstance(entries, list) or not entries:
            errors.append(f"event {event_id} must define a non-empty 'sounds' list")
            continue
        for item in entries:
            if isinstance(item, dict):
                if item.get("type") == "event":
                    continue
                ident = item.get("name")
            else:
                ident = item
            if not isinstance(ident, str) or ":" not in ident:
                errors.append(f"invalid sound reference in {event_id}: {item!r}")
                continue
            namespace, rel_stem = ident.split(":", 1)
            if namespace != "mfqm":
                continue
            ogg_path = sounds_dir / f"{rel_stem}.ogg"
            if not ogg_path.is_file():
                errors.append(f"missing referenced sound file for {event_id}: {rel_stem}.ogg")
            if rel_stem.split("/", 1)[0] in MANAGED_SOUND_GROUPS:
                referenced_managed_paths.add(ogg_path.resolve())

    expected_managed_paths: set[Path] = set()
    verified_ogg_count = 0
    for event_id, stems in EVENT_SPECS:
        expected_subtitle = f"sound.mfqm.{event_id}"
        expected_sounds = [f"mfqm:{stem}" for stem in stems]
        entry = sounds_data.get(event_id)
        if not isinstance(entry, dict):
            errors.append(f"missing required sound event in sounds.json: {event_id}")
            continue
        if entry.get("subtitle") != expected_subtitle:
            errors.append(
                f"subtitle mismatch for {event_id}: expected {expected_subtitle!r}, got {entry.get('subtitle')!r}"
            )
        if entry.get("sounds") != expected_sounds:
            errors.append(
                f"sounds list mismatch for {event_id}: expected {expected_sounds!r}, got {entry.get('sounds')!r}"
            )
        for stem in stems:
            ogg_path = sounds_dir / f"{stem}.ogg"
            expected_managed_paths.add(ogg_path.resolve())
            if not ogg_path.is_file():
                continue
            try:
                parse_ogg_vorbis_header(ogg_path)
                verified_ogg_count += 1
            except ValueError as exc:
                errors.append(f"invalid Ogg Vorbis file {stem}.ogg: {exc}")

    for group in MANAGED_SOUND_GROUPS:
        group_dir = sounds_dir / group
        if not group_dir.is_dir():
            errors.append(f"missing sound directory: {group_dir}")
            continue
        for file_path in sorted(group_dir.rglob("*")):
            if not file_path.is_file():
                continue
            resolved = file_path.resolve()
            rel = file_path.relative_to(sounds_dir).as_posix()
            if file_path.suffix.lower() != ".ogg":
                errors.append(f"unexpected non-ogg file in managed sound directory: {rel}")
            elif resolved not in referenced_managed_paths or resolved not in expected_managed_paths:
                errors.append(f"unreferenced orphan sound file: {rel}")

    if not errors:
        print(
            f"PASS: sounds.json valid (UTF-8 no BOM, preserved mob.bee.hurt/mob.bee.say, "
            f"{len(EVENT_SPECS)} glue/sticky_board/struggle events, no 'category' keys) and "
            f"{verified_ogg_count} mono 44100 Hz Ogg Vorbis files verified with 0 orphans."
        )
    return errors


# ---------------------------------------------------------------------------
# v3 Analog ZDF-SVF Physical Foley DSP Engine (lazy-imported numpy)
# ---------------------------------------------------------------------------


def _build_dsp_engine():
    """Create the numpy-backed v3 ZDF-SVF physical Foley synthesis engine."""
    import numpy as np

    def next_pow2(n: int) -> int:
        p = 1
        while p < n:
            p <<= 1
        return p

    def make_buffer(duration_s: float):
        return np.zeros(int(round(duration_s * SAMPLE_RATE)), dtype=np.float64)

    def raised_cosine_env(n: int, attack_s: float, release_s: float):
        env = np.ones(n, dtype=np.float64)
        a = min(int(round(attack_s * SAMPLE_RATE)), n // 2)
        r = min(int(round(release_s * SAMPLE_RATE)), n - a)
        if a > 0:
            env[:a] = 0.5 - 0.5 * np.cos(np.pi * np.linspace(0.0, 1.0, a, endpoint=False))
        if r > 0:
            env[n - r :] = 0.5 + 0.5 * np.cos(np.pi * np.linspace(0.0, 1.0, r, endpoint=True))
        return env

    def mix_at(buf, seg, onset_s: float, gain: float = 1.0) -> None:
        start = int(round(onset_s * SAMPLE_RATE))
        if start >= len(buf) or start + len(seg) <= 0:
            return
        src_start = max(0, -start)
        dst_start = max(0, start)
        length = min(len(buf) - dst_start, len(seg) - src_start)
        if length > 0:
            buf[dst_start : dst_start + length] += seg[src_start : src_start + length] * gain

    def interp_curve(t_norm, points: list[tuple[float, float]]):
        xs = np.array([p[0] for p in points], dtype=np.float64)
        ys = np.array([p[1] for p in points], dtype=np.float64)
        return np.interp(t_norm, xs, ys)

    def smooth_curve(n: int, points: list[tuple[float, float]]):
        """Smooth cosine-interpolated curve over n samples (avoids piecewise-linear kinks)."""
        t = np.linspace(0.0, 1.0, n)
        xs = [p[0] for p in points]
        ys = [p[1] for p in points]
        out = np.empty(n, dtype=np.float64)
        for seg_idx in range(len(points) - 1):
            x0, x1 = xs[seg_idx], xs[seg_idx + 1]
            y0, y1 = ys[seg_idx], ys[seg_idx + 1]
            mask = (t >= x0) & (t <= x1) if seg_idx == len(points) - 2 else (t >= x0) & (t < x1)
            if x1 > x0:
                u = (t[mask] - x0) / (x1 - x0)
                s = 0.5 - 0.5 * np.cos(math.pi * u)
                out[mask] = y0 + (y1 - y0) * s
            else:
                out[mask] = y1
        return out

    def soft_bandpass(x, low_hz: float | None = None, high_hz: float | None = None, order: int = 3):
        n = len(x)
        n_fft = next_pow2(n + 1024)
        freqs = np.fft.rfftfreq(n_fft, d=1.0 / SAMPLE_RATE)
        resp = np.ones_like(freqs)
        if low_hz is not None and low_hz > 0.0:
            resp /= np.sqrt(1.0 + (low_hz / np.maximum(freqs, 1e-6)) ** (2 * order))
            resp[0] = 0.0
        if high_hz is not None and high_hz < SAMPLE_RATE * 0.495:
            resp /= np.sqrt(1.0 + (freqs / high_hz) ** (2 * order))
        return np.fft.irfft(np.fft.rfft(x, n=n_fft) * resp, n=n_fft)[:n]

    def normalize_rms(x, target_rms: float = 0.25):
        rms = float(np.sqrt(np.mean(x * x)))
        return x * (target_rms / rms) if rms > 1e-9 else x

    def svf_filter(x, fc, q, mode: str = "bp"):
        """Exact sample-by-sample Cytomic Zero-Delay-Feedback State-Variable Filter.

        Provides completely artifact-free continuous resonant frequency & Q sweeps
        (true analog cavity kinematics — zero STFT phaser smear, zero popcorn clicks).
        """
        n = len(x)
        fc_arr = np.full(n, float(fc), dtype=np.float64) if np.isscalar(fc) else np.asarray(fc, dtype=np.float64)
        q_arr = np.full(n, float(q), dtype=np.float64) if np.isscalar(q) else np.asarray(q, dtype=np.float64)
        fc_safe = np.clip(fc_arr, 25.0, SAMPLE_RATE * 0.44)
        k_arr = 1.0 / np.clip(q_arr, 0.5, 24.0)
        g_arr = np.tan(math.pi * fc_safe / SAMPLE_RATE)
        a1_arr = 1.0 / (1.0 + g_arr * (g_arr + k_arr))
        a2_arr = g_arr * a1_arr
        a3_arr = g_arr * a2_arr

        x_l = x.tolist()
        a1_l = a1_arr.tolist()
        a2_l = a2_arr.tolist()
        a3_l = a3_arr.tolist()
        ic1 = 0.0
        ic2 = 0.0
        out = [0.0] * n

        if mode == "bp":
            for i in range(n):
                v3 = x_l[i] - ic2
                v1 = a1_l[i] * ic1 + a2_l[i] * v3
                v2 = ic2 + a2_l[i] * ic1 + a3_l[i] * v3
                ic1 = 2.0 * v1 - ic1
                ic2 = 2.0 * v2 - ic2
                out[i] = v1
        elif mode == "lp":
            for i in range(n):
                v3 = x_l[i] - ic2
                v1 = a1_l[i] * ic1 + a2_l[i] * v3
                v2 = ic2 + a2_l[i] * ic1 + a3_l[i] * v3
                ic1 = 2.0 * v1 - ic1
                ic2 = 2.0 * v2 - ic2
                out[i] = v2
        else:  # hp
            k_l = k_arr.tolist()
            for i in range(n):
                xi = x_l[i]
                v3 = xi - ic2
                v1 = a1_l[i] * ic1 + a2_l[i] * v3
                v2 = ic2 + a2_l[i] * ic1 + a3_l[i] * v3
                ic1 = 2.0 * v1 - ic1
                ic2 = 2.0 * v2 - ic2
                out[i] = xi - k_l[i] * v1 - v2
        return np.asarray(out, dtype=np.float64)

    def smooth_random_env(n: int, rng, cutoff_hz: float = 22.0, contrast: float = 1.6):
        """Generate an organic, smoothly undulating fluid-lump modulation envelope in [0, 1]."""
        raw = rng.standard_normal(n)
        slow = soft_bandpass(raw, 0.5, cutoff_hz, order=2)
        std = float(np.std(slow))
        if std > 1e-8:
            slow /= std
        # Smooth sigmoid-like shaping creates natural organic fluid gulps & pauses.
        env = 0.5 + 0.5 * np.tanh(slow * contrast)
        return env

    def gentle_chirp_phase(t, f_start: float, f_end: float, span_s: float):
        ratio = max(f_end, 1.0) / max(f_start, 1.0)
        if abs(ratio - 1.0) < 1e-4:
            return 2.0 * math.pi * f_start * t
        return 2.0 * math.pi * f_start * span_s * (np.power(ratio, t / max(span_s, 1e-5)) - 1.0) / math.log(ratio)

    # -----------------------------------------------------------------------
    # v3 Analog-Cavity Physical Foley Primitives
    # -----------------------------------------------------------------------

    def add_body_thump(buf, onset_s: float, f_start: float, f_end: float, decay_s: float, amp: float) -> None:
        """Tight, clean physical impact/shift weight (warm, never rumbly)."""
        dur = max(decay_s * 4.5, 0.036)
        n = int(round(dur * SAMPLE_RATE))
        t = np.arange(n, dtype=np.float64) / SAMPLE_RATE
        phase = gentle_chirp_phase(t, f_start, f_end, decay_s * 1.5)
        sig = np.sin(phase) * (1.0 - np.exp(-t / 0.003)) * np.exp(-t / max(decay_s, 0.006))
        sig = soft_bandpass(sig, 58.0, 290.0, order=2) * raised_cosine_env(n, 0.002, 0.010)
        pk = float(np.max(np.abs(sig)))
        if pk > 1e-7:
            mix_at(buf, sig / pk, onset_s, amp)

    def add_fluid_squelch_gesture(
        buf,
        start_s: float,
        dur_s: float,
        f1_pts: list[tuple[float, float]],
        f2_pts: list[tuple[float, float]],
        amp: float,
        rng,
        q1: float = 4.2,
        q2: float = 3.4,
        amp_pts: list[tuple[float, float]] | None = None,
        churn_hz: float = 24.0,
        f1_wt: float = 0.58,
        f2_wt: float = 0.72,
        sheen_wt: float = 0.44,
        sheen_range: tuple[float, float] = (2300.0, 6600.0),
        sub_wt: float = 0.24,
        wet_pops: int = 5,
    ) -> None:
        """True continuous wet vocal-cavity liquid squelch via dual Cytomic ZDF-SVF.

        Produces smooth, cohesive, fleshy wet liquid/glue/mud/slime motion ('shlooorp-glup')
        with zero STFT smear and zero dry popcorn clicking, balanced across body (F1),
        wet vocal cavity (F2), and glossy surface film sheen (2.3 - 6.6 kHz).
        """
        n = max(256, int(round(dur_s * SAMPLE_RATE)))
        macro = smooth_curve(n, amp_pts) if amp_pts is not None else raised_cosine_env(n, dur_s * 0.18, dur_s * 0.28)
        f1 = smooth_curve(n, f1_pts)
        f2 = smooth_curve(n, f2_pts)

        # Organic smooth liquid-flow wobble on formants so cavity feels alive and irregular.
        wobble = soft_bandpass(rng.standard_normal(n), 1.5, 11.0, order=2)
        w_std = float(np.std(wobble))
        if w_std > 1e-8:
            wobble /= w_std
        f1 = np.clip(f1 * (1.0 + 0.14 * wobble), 110.0, 2200.0)
        f2 = np.clip(f2 * (1.0 + 0.16 * wobble), 420.0, 4800.0)

        # Velvety, organically gulping liquid turbulence excitation (NEVER flat static, NEVER dry clicks!).
        flow_env = smooth_random_env(n, rng, cutoff_hz=churn_hz, contrast=1.7)
        flow_env2 = smooth_random_env(n, rng, cutoff_hz=churn_hz * 1.6, contrast=1.4)
        base_noise = rng.standard_normal(n)

        # Add a few soft, rounded wet droplet/cavity pulses inside the excitation for organic squishiness.
        exc = base_noise * (0.28 + 0.72 * flow_env)
        for _ in range(wet_pops):
            p_pos = int(rng.uniform(0.08, 0.88) * n)
            p_len = int(round(float(rng.uniform(0.008, 0.020)) * SAMPLE_RATE))
            if p_pos + p_len < n:
                pt = np.linspace(0.0, 1.0, p_len)
                # Soft rounded liquid gulp impulse (NOT a sharp digital spike).
                gulp = np.sin(math.pi * pt) ** 1.5 * rng.standard_normal(p_len) * float(rng.uniform(1.6, 2.8))
                exc[p_pos : p_pos + p_len] += gulp

        # Dual coupled Cytomic ZDF-SVF cavity channels!
        ch1 = normalize_rms(svf_filter(exc, f1, q1, mode="bp"), 0.28)
        ch2 = normalize_rms(svf_filter(exc * (0.35 + 0.65 * flow_env2), f2, q2, mode="bp"), 0.28)

        # Glossy wet surface sheen modulated by fluid flow peaks & cavity sweep velocity |dF2/dt|.
        df2 = np.abs(np.gradient(f2))
        df2_norm = df2 / (float(np.percentile(df2, 92)) + 1e-6)
        sheen_gate = np.clip(0.32 + 0.68 * np.minimum(1.2, df2_norm) * flow_env2, 0.0, 1.2)
        sheen_fc = np.clip(f2 * 2.15, sheen_range[0], sheen_range[1])
        ch_sheen = normalize_rms(svf_filter(rng.standard_normal(n) * sheen_gate, sheen_fc, 1.9, mode="bp"), 0.24)
        ch_sheen = soft_bandpass(ch_sheen, sheen_range[0] * 0.75, sheen_range[1] * 1.25, order=2)

        # Warm rounded hydraulic sub-fluid body (restrained, clean).
        ch_sub = normalize_rms(svf_filter(exc, np.clip(f1 * 0.45, 75.0, 260.0), 1.4, mode="lp"), 0.24)

        mixed = (f1_wt * ch1 + f2_wt * ch2 + sheen_wt * ch_sheen + sub_wt * ch_sub) * macro
        mixed *= raised_cosine_env(n, min(0.012, dur_s * 0.15), min(0.028, dur_s * 0.25))
        pk = float(np.max(np.abs(mixed)))
        if pk > 1e-7:
            # Gentle warm organic rounding.
            mixed = np.tanh((mixed / pk) * 1.15) / math.tanh(1.15)
            mix_at(buf, mixed, start_s, amp)

    def add_silky_adhesive_peel(
        buf,
        start_s: float,
        dur_s: float,
        amp: float,
        rng,
        f_start: float = 1150.0,
        f_end: float = 3400.0,
        rip_rate_start: float = 28.0,
        rip_rate_end: float = 78.0,
        amp_pts: list[tuple[float, float]] | None = None,
        wet_glide: float = 0.50,
        lip_smacks: int = 7,
    ) -> None:
        """Continuous silky tacky adhesive peel (authentic tape / glue-trap / thick glue strand tear).

        Uses an irregular stick-slip modulated Cytomic SVF friction ribbon + a handful of soft
        wet lip-smacks rather than dry firecracker spikes.
        """
        n = max(128, int(round(dur_s * SAMPLE_RATE)))
        t = np.arange(n, dtype=np.float64) / SAMPLE_RATE
        prog = t / max(dur_s, 1e-4)
        macro = smooth_curve(n, amp_pts) if amp_pts is not None else raised_cosine_env(n, 0.015, 0.025)

        # Organic irregular stick-slip tear modulation envelope (silky 'zzzk-rrrrip' texture).
        inst_rate = rip_rate_start + (rip_rate_end - rip_rate_start) * np.power(prog, 1.35)
        jitter = 1.0 + 0.28 * soft_bandpass(rng.standard_normal(n), 2.0, 20.0, order=2)
        rip_phase = 2.0 * math.pi * np.cumsum(np.clip(inst_rate * jitter, 10.0, 140.0)) / SAMPLE_RATE
        # Deep stick-slip tear contrast (clear tacky adhesive micro-gaps instead of flat sandpaper hiss!).
        rip_mod = 0.16 + 0.84 * (0.5 + 0.5 * np.sin(rip_phase)) ** 2.6
        micro_flutter = smooth_random_env(n, rng, cutoff_hz=55.0, contrast=1.6)
        exc = rng.standard_normal(n) * rip_mod * (0.30 + 0.70 * micro_flutter)

        # Dual SVF peeling ribbons: primary warm-tacky peel body + controlled glossy upper sheen.
        fc1 = f_start * np.power(max(f_end, f_start + 50.0) / max(f_start, 200.0), np.power(prog, 1.15))
        fc2 = np.clip(fc1 * 1.80, 1750.0, 5600.0)
        peel_mid = normalize_rms(svf_filter(exc, fc1, 2.7, mode="bp"), 0.28)
        peel_hi = normalize_rms(svf_filter(exc, fc2, 2.1, mode="bp"), 0.22)

        out = (0.82 * peel_mid + 0.34 * peel_hi) * macro

        # Coupled wet meniscus body glide underneath (makes it feel gluey/wet instead of dry paper).
        if wet_glide > 0.0:
            fc_w = np.clip(fc1 * 0.36, 260.0, 1100.0)
            wet_bed = normalize_rms(svf_filter(exc, fc_w, 3.8, mode="bp"), 0.26) * macro
            out += (wet_glide + 0.12) * wet_bed

        # Soft glossy wet lip-smacks (rounded SVF mini-sweeps for authentic tacky surface pull).
        for _ in range(lip_smacks):
            u = float(rng.uniform(0.06, 0.94))
            sm_dur = float(rng.uniform(0.009, 0.018))
            sm_n = max(48, int(round(sm_dur * SAMPLE_RATE)))
            sm_f = np.linspace(float(rng.uniform(620.0, 1450.0)), float(rng.uniform(1750.0, 3400.0)), sm_n)
            sm_env = raised_cosine_env(sm_n, sm_dur * 0.22, sm_dur * 0.62)
            sm_sig = svf_filter(rng.standard_normal(sm_n) * sm_env, sm_f, 3.2, mode="bp")
            s_pk = float(np.max(np.abs(sm_sig)))
            if s_pk > 1e-8:
                mg = float(macro[min(n - 1, int(u * n))])
                mix_at(out, sm_sig / s_pk, u * dur_s, 0.56 * mg * float(rng.uniform(0.55, 1.15)))

        out = soft_bandpass(out, 220.0, 6800.0, order=2) * raised_cosine_env(n, 0.008, 0.022)
        pk = float(np.max(np.abs(out)))
        if pk > 1e-7:
            mix_at(buf, out / pk, start_s, amp)

    def add_organic_suction_release(
        buf,
        onset_s: float,
        f_start: float,
        f_end: float,
        amp: float,
        rng,
        dur_s: float = 0.065,
        q_start: float = 5.4,
        q_end: float = 2.6,
        lip_mix: float = 0.62,
        droplet_tail: bool = True,
    ) -> None:
        """Impulse-excited sweeping Cytomic SVF Helmholtz suction pop ('blup-POCK!', zero synth whistle)."""
        n = max(128, int(round(dur_s * SAMPLE_RATE)))
        t = np.arange(n, dtype=np.float64) / SAMPLE_RATE

        # Smooth negative-to-positive air-inrush pressure pulse exciting the cavity naturally.
        p_len = max(24, int(round(0.0075 * SAMPLE_RATE)))
        exc = np.zeros(n, dtype=np.float64)
        pt = np.linspace(0.0, 1.0, p_len)
        exc[:p_len] = -0.35 * np.sin(math.pi * pt) + 1.15 * np.sin(math.pi * np.clip((pt - 0.28) / 0.72, 0.0, 1.0)) ** 1.4
        # Soft wet air-inrush burst right at cavity break.
        exc += rng.standard_normal(n) * 0.26 * (1.0 - np.exp(-t / 0.0012)) * np.exp(-t / 0.0065)

        u = np.clip(t / max(dur_s * 0.45, 0.014), 0.0, 1.0)
        s = u * u * (3.0 - 2.0 * u)
        fc = f_start * np.power(max(f_end, 60.0) / max(f_start, 60.0), s)
        q_arr = q_start + (q_end - q_start) * s

        cav = svf_filter(exc, fc, q_arr, mode="bp")
        cav *= raised_cosine_env(n, 0.0015, min(0.018, dur_s * 0.35))
        c_pk = float(np.max(np.abs(cav)))
        if c_pk > 1e-8:
            cav = np.tanh((cav / c_pk) * 1.2) / math.tanh(1.2)
            mix_at(buf, cav, onset_s, amp)

        # Wet glossy lip-smack opening burst (moves smoothly upward in 12 ms for authentic wet 'pock!').
        lip_n = int(round(0.024 * SAMPLE_RATE))
        lt = np.arange(lip_n, dtype=np.float64) / SAMPLE_RATE
        lip_exc = rng.standard_normal(lip_n) * (1.0 - np.exp(-lt / 0.0008)) * np.exp(-lt / 0.0045)
        lip_fc = np.linspace(min(f_end * 2.5, 1600.0), min(f_end * 6.5, 4200.0), lip_n)
        lip = svf_filter(lip_exc, lip_fc, 2.2, mode="bp")
        l_pk = float(np.max(np.abs(lip)))
        if l_pk > 1e-8:
            mix_at(buf, lip / l_pk, onset_s + 0.002, amp * lip_mix)

        if droplet_tail:
            for idx in range(4):
                dt = onset_s + 0.016 + idx * float(rng.uniform(0.012, 0.022))
                add_minnaert_bubble(buf, dt, float(rng.uniform(420.0, 980.0)), amp * 0.24 * (0.78**idx), rng, viscosity=0.55)

    def add_minnaert_bubble(
        buf,
        onset_s: float,
        f_base: float,
        amp: float,
        rng,
        viscosity: float = 0.72,
    ) -> None:
        """Physically modeled damped Minnaert fluid bubble (smooth syrup glug -> crisp water bloop)."""
        visc = min(max(viscosity, 0.1), 0.98)
        decay_s = (0.011 + 0.016 * (1.0 - visc)) * float(rng.uniform(0.82, 1.20))
        dur = max(decay_s * 5.5, 0.028)
        n = int(round(dur * SAMPLE_RATE))
        t = np.arange(n, dtype=np.float64) / SAMPLE_RATE
        lift = 1.12 + 0.24 * (1.0 - visc) * float(rng.uniform(0.85, 1.15))
        phase = gentle_chirp_phase(t, f_base, f_base * lift, decay_s * 2.1)
        att = 0.0020 + 0.0045 * visc
        sig = np.sin(phase) * (1.0 - np.exp(-t / att)) * np.exp(-t / decay_s)
        sig *= raised_cosine_env(n, 0.0015, min(0.010, dur * 0.30))
        pk = float(np.max(np.abs(sig)))
        if pk > 1e-8:
            mix_at(buf, sig / pk, onset_s, amp)
        # Delicate wet film break on bubble top so it sits inside liquid naturally.
        fn = int(round(0.008 * SAMPLE_RATE))
        ft = np.arange(fn, dtype=np.float64) / SAMPLE_RATE
        film = svf_filter(rng.standard_normal(fn) * np.exp(-ft / 0.002), min(f_base * 3.2, 3400.0), 2.4, mode="bp")
        f_pk = float(np.max(np.abs(film)))
        if f_pk > 1e-8:
            mix_at(buf, film / f_pk, onset_s + 0.001, amp * 0.22)

    def add_wood_plank_body(
        buf,
        onset_s: float,
        base_hz: float,
        amp: float,
        rng,
        brittle: bool = False,
        decay_scale: float = 1.0,
    ) -> None:
        """Warm dry Minecraft-style thin wood knock/splinter via damped inharmonic SVF plate modes."""
        modes = (
            [(1.00, 3.8, 1.00), (1.83, 4.2, 0.72), (2.76, 4.6, 0.48), (4.08, 4.0, 0.28)]
            if not brittle
            else [(1.00, 3.2, 0.85), (1.94, 3.8, 0.88), (3.12, 4.2, 0.72), (4.65, 4.5, 0.52)]
        )
        dur = max(0.055 * decay_scale, 0.035)
        n = int(round(dur * SAMPLE_RATE))
        t = np.arange(n, dtype=np.float64) / SAMPLE_RATE
        ex_tau = 0.0011 if not brittle else 0.00055
        exc = rng.standard_normal(n) * np.exp(-t / ex_tau)

        out = np.zeros(n, dtype=np.float64)
        for mult, q_m, wt in modes:
            fc = base_hz * mult * float(rng.uniform(0.96, 1.04))
            part = svf_filter(exc, fc, q_m * decay_scale, mode="bp")
            p_pk = float(np.max(np.abs(part)))
            if p_pk > 1e-8:
                out += (part / p_pk) * wt

        # Crisp dry wood-surface contact transient (gives real plank/trapdoor articulation).
        tap = svf_filter(exc, float(rng.uniform(1650.0, 3100.0)), 1.6, mode="bp")
        t_pk = float(np.max(np.abs(tap)))
        if t_pk > 1e-8:
            out += (tap / t_pk) * (0.48 if not brittle else 0.72)

        out = soft_bandpass(out, 85.0, 5600.0 if not brittle else 7200.0, order=2) * raised_cosine_env(n, 0.0006, 0.012)
        pk = float(np.max(np.abs(out)))
        if pk > 1e-8:
            mix_at(buf, out / pk, onset_s, amp)

    def add_silky_sand_avalanche(
        buf,
        start_s: float,
        dur_s: float,
        amp: float,
        rng,
        amp_pts: list[tuple[float, float]] | None = None,
        bulk_mix: float = 0.30,
    ) -> None:
        """Continuous shimmering granular quicksand shift + muffled bulk sand weight."""
        n = max(256, int(round(dur_s * SAMPLE_RATE)))
        macro = smooth_curve(n, amp_pts) if amp_pts is not None else raised_cosine_env(n, 0.03, 0.06)

        # Fine silky shifting sand grains (dense continuous micro-textured granular shimmer 1.2 - 7.8 kHz).
        flutter1 = 0.35 + 0.65 * smooth_random_env(n, rng, cutoff_hz=72.0, contrast=1.35)
        flutter2 = 0.35 + 0.65 * smooth_random_env(n, rng, cutoff_hz=115.0, contrast=1.25)
        fc_lo = smooth_curve(n, [(0.0, 1650.0), (0.35, 2450.0), (0.70, 2100.0), (1.0, 1500.0)])
        fc_hi = smooth_curve(n, [(0.0, 3900.0), (0.40, 5400.0), (0.75, 4800.0), (1.0, 3400.0)])

        sand_mid = normalize_rms(svf_filter(rng.standard_normal(n) * flutter1, fc_lo, 1.6, mode="bp"), 0.28)
        sand_hi = normalize_rms(svf_filter(rng.standard_normal(n) * flutter2, fc_hi, 1.3, mode="bp"), 0.28)
        sand_bulk = normalize_rms(svf_filter(rng.standard_normal(n) * flutter1, 240.0, 1.1, mode="bp"), 0.25)

        out = (0.68 * sand_mid + 0.78 * sand_hi + bulk_mix * sand_bulk) * macro

        # Subtle individual cascading sand grain ticks along the surface.
        for _ in range(36):
            u = float(rng.uniform(0.04, 0.96))
            mg = float(macro[min(n - 1, int(u * n))])
            if mg < 0.08:
                continue
            gn = int(round(0.0022 * SAMPLE_RATE))
            gr = svf_filter(rng.standard_normal(gn) * raised_cosine_env(gn, 0.0003, 0.0012), float(rng.uniform(2200.0, 6800.0)), 1.8, mode="bp")
            g_pk = float(np.max(np.abs(gr)))
            if g_pk > 1e-8:
                mix_at(out, gr / g_pk, u * dur_s, 0.22 * mg * float(rng.uniform(0.4, 1.1)))

        out = soft_bandpass(out, 90.0, 8800.0, order=2) * raised_cosine_env(n, 0.012, 0.032)
        pk = float(np.max(np.abs(out)))
        if pk > 1e-7:
            mix_at(buf, out / pk, start_s, amp)

    def add_taut_silk_pull(
        buf,
        start_s: float,
        dur_s: float,
        amp: float,
        rng,
        amp_pts: list[tuple[float, float]] | None = None,
        snap_count: int = 10,
    ) -> None:
        """Taut dry cobweb silk friction swish + delicate crisp silk-thread snaps."""
        n = max(256, int(round(dur_s * SAMPLE_RATE)))
        macro = smooth_curve(n, amp_pts) if amp_pts is not None else raised_cosine_env(n, 0.018, 0.03)

        rub_env = 0.35 + 0.65 * smooth_random_env(n, rng, cutoff_hz=30.0, contrast=1.5)
        fc_cloth = smooth_curve(n, [(0.0, 920.0), (0.30, 1750.0), (0.60, 1150.0), (0.85, 2050.0), (1.0, 1100.0)])
        fc_air = smooth_curve(n, [(0.0, 3200.0), (0.35, 4900.0), (0.75, 5400.0), (1.0, 3400.0)])

        silk_mid = normalize_rms(svf_filter(rng.standard_normal(n) * rub_env, fc_cloth, 2.2, mode="bp"), 0.26)
        silk_air = normalize_rms(svf_filter(rng.standard_normal(n) * rub_env, fc_air, 1.6, mode="bp"), 0.22)
        out = (0.70 * silk_mid + 0.56 * silk_air) * macro

        # Sparse delicate high-tension silk thread micro-snaps / plucks.
        for _ in range(snap_count):
            u = float(rng.uniform(0.06, 0.92))
            mg = float(macro[min(n - 1, int(u * n))])
            if mg < 0.15:
                continue
            sn = int(round(0.016 * SAMPLE_RATE))
            st = np.arange(sn, dtype=np.float64) / SAMPLE_RATE
            s_exc = rng.standard_normal(sn) * np.exp(-st / 0.0005)
            fc_s = float(rng.uniform(1750.0, 5600.0))
            snap = svf_filter(s_exc, fc_s, float(rng.uniform(4.5, 8.0)), mode="bp")
            s_pk = float(np.max(np.abs(snap)))
            if s_pk > 1e-8:
                mix_at(out, snap / s_pk, u * dur_s, 0.55 * mg * float(rng.uniform(0.55, 1.15)))

        out = soft_bandpass(out, 240.0, 8600.0, order=2) * raised_cosine_env(n, 0.008, 0.022)
        pk = float(np.max(np.abs(out)))
        if pk > 1e-7:
            mix_at(buf, out / pk, start_s, amp)

    def add_water_splash_surge(
        buf,
        start_s: float,
        dur_s: float,
        amp: float,
        rng,
        pitch: float = 1.0,
        bubbles: int = 7,
    ) -> None:
        """Authentic murky liquid thrash: swept turbulent splash wave + Minnaert water bubbles + droplets."""
        n = max(256, int(round(dur_s * SAMPLE_RATE)))
        macro = smooth_curve(n, [(0.0, 0.0), (0.14, 1.0), (0.48, 0.72), (0.82, 0.28), (1.0, 0.0)])
        churn = 0.30 + 0.70 * smooth_random_env(n, rng, cutoff_hz=36.0, contrast=1.5)
        spray = 0.25 + 0.75 * smooth_random_env(n, rng, cutoff_hz=68.0, contrast=1.4)

        fc_body = smooth_curve(n, [(0.0, 420.0 * pitch), (0.20, 1250.0 * pitch), (0.65, 680.0 * pitch), (1.0, 360.0 * pitch)])
        fc_splash = smooth_curve(n, [(0.0, 1800.0 * pitch), (0.18, 4600.0 * pitch), (0.60, 2900.0 * pitch), (1.0, 1600.0 * pitch)])

        w_body = normalize_rms(svf_filter(rng.standard_normal(n) * churn, fc_body, 2.0, mode="bp"), 0.28)
        w_spray = normalize_rms(svf_filter(rng.standard_normal(n) * spray, fc_splash, 1.3, mode="bp"), 0.28)
        out = (0.72 * w_body + 0.76 * w_spray) * macro

        # Lively authentic Minnaert water bubbles embedded inside the splash!
        for _ in range(bubbles):
            bt = float(rng.uniform(0.05, 0.82)) * dur_s
            bf = float(rng.uniform(320.0, 980.0) * pitch)
            add_minnaert_bubble(out, bt, bf, float(rng.uniform(0.32, 0.56)), rng, viscosity=0.22)

        # Fine falling droplet pips in the splash tail.
        for _ in range(8):
            dt = float(rng.uniform(0.28, 0.92)) * dur_s
            add_minnaert_bubble(out, dt, float(rng.uniform(900.0, 1950.0) * pitch), float(rng.uniform(0.14, 0.28)), rng, viscosity=0.18)

        out = soft_bandpass(out, 95.0, 9200.0, order=2) * raised_cosine_env(n, 0.008, 0.030)
        pk = float(np.max(np.abs(out)))
        if pk > 1e-7:
            mix_at(buf, out / pk, start_s, amp)

    def add_natural_air_reflections(x, taps_ms: list[tuple[float, float]]):
        """Subtle warm early air reflections (high-damped so space feels real without metallic comb)."""
        wet = np.zeros_like(x)
        n = len(x)
        for delay_ms, gain in taps_ms:
            d = int(round(delay_ms * 0.001 * SAMPLE_RATE))
            if 0 < d < n:
                wet[d:] += x[:-d] * gain
        wet = soft_bandpass(wet, 120.0, 3200.0, order=2)
        return x + wet

    def finalize_waveform(
        x,
        target_peak: float = 0.82,
        fade_in_s: float = 0.004,
        fade_out_s: float = 0.028,
        hp_hz: float = 58.0,
        lp_hz: float = 9500.0,
    ):
        """Full-bandwidth natural Minecraft-native mastering (clean low-cut, silky air, organic dynamics)."""
        y = x.astype(np.float64, copy=True)
        y -= float(np.mean(y))
        y = soft_bandpass(y, low_hz=hp_hz, high_hz=lp_hz, order=2)
        y -= float(np.mean(y))
        y *= raised_cosine_env(len(y), fade_in_s, fade_out_s)
        y[0] = 0.0
        y[-1] = 0.0
        peak = float(np.max(np.abs(y)))
        if not math.isfinite(peak) or peak < 1e-6:
            raise RuntimeError("Synthesized waveform is silent or non-finite")
        y *= target_peak / peak
        y = np.where(np.abs(y) > 0.85, np.sign(y) * (0.85 + 0.09 * np.tanh((np.abs(y) - 0.85) / 0.09)), y)
        y = np.clip(y, -0.94, 0.94)
        rms = float(np.sqrt(np.mean(y * y)))
        if rms < 0.022:
            raise RuntimeError(f"Synthesized waveform RMS too low ({rms:.4f})")
        return y

    # -----------------------------------------------------------------------
    # All 23 Compositional Foley Synthesizers (75 Organic Variants Total)
    # -----------------------------------------------------------------------

    def synth_glue_enter(variant: int, rng):
        # Heavy creamy wet plop + enveloping cohesive glue squelch + soft viscous settling glugs.
        dur = [0.56, 0.62, 0.52][variant]
        pitch = [1.00, 0.91, 1.08][variant]
        buf = make_buffer(dur)
        add_body_thump(buf, 0.008, 122.0 * pitch, 56.0 * pitch, 0.052, 0.44)
        add_fluid_squelch_gesture(
            buf,
            0.006,
            0.38,
            [(0.0, 560.0 * pitch), (0.30, 310.0 * pitch), (0.68, 430.0 * pitch), (1.0, 210.0 * pitch)],
            [(0.0, 1750.0 * pitch), (0.32, 960.0 * pitch), (0.68, 1380.0 * pitch), (1.0, 740.0 * pitch)],
            0.86,
            rng,
            q1=4.2,
            q2=3.4,
            amp_pts=[(0.0, 0.15), (0.14, 1.0), (0.55, 0.78), (0.85, 0.35), (1.0, 0.0)],
            churn_hz=24.0,
            f1_wt=0.58,
            f2_wt=0.76,
            sheen_wt=0.46,
            sub_wt=0.22,
            wet_pops=6,
        )
        add_organic_suction_release(buf, 0.13 + variant * 0.012, 165.0 * pitch, 295.0 * pitch, 0.52, rng, dur_s=0.072, lip_mix=0.58, droplet_tail=False)
        for i in range(4):
            t0 = 0.25 + i * float(rng.uniform(0.052, 0.075))
            if t0 < dur - 0.075:
                add_minnaert_bubble(buf, t0, float(rng.uniform(195.0, 370.0) * pitch), float(rng.uniform(0.20, 0.34)), rng, viscosity=0.76)
        buf = add_natural_air_reflections(buf, [(6.0, 0.12), (14.5, 0.06)])
        return finalize_waveform(buf, target_peak=0.82, fade_in_s=0.004, fade_out_s=0.030, lp_hz=8600.0)

    def synth_glue_wade(variant: int, rng):
        # 4 distinct slow heavy wet cohesive glue squelches + silky sticky calf-parting peel.
        dur = [0.49, 0.55, 0.45, 0.52][variant]
        pitch = [1.00, 0.91, 1.09, 0.96][variant]
        buf = make_buffer(dur)
        add_body_thump(buf, 0.032, 102.0 * pitch, 58.0 * pitch, 0.040, 0.24)
        # Distinct gesture shapes per variant so repeated wading never feels looped!
        if variant % 2 == 0:
            f1 = [(0.0, 230.0 * pitch), (0.36, 540.0 * pitch), (0.72, 340.0 * pitch), (1.0, 210.0 * pitch)]
            f2 = [(0.0, 780.0 * pitch), (0.38, 1780.0 * pitch), (0.74, 1120.0 * pitch), (1.0, 720.0 * pitch)]
        else:
            f1 = [(0.0, 280.0 * pitch), (0.28, 390.0 * pitch), (0.64, 590.0 * pitch), (1.0, 240.0 * pitch)]
            f2 = [(0.0, 920.0 * pitch), (0.30, 1280.0 * pitch), (0.66, 1950.0 * pitch), (1.0, 820.0 * pitch)]
        add_fluid_squelch_gesture(
            buf,
            0.012,
            dur - 0.038,
            f1,
            f2,
            0.88,
            rng,
            q1=4.5,
            q2=3.6,
            amp_pts=[(0.0, 0.0), (0.22, 0.92), (0.58, 1.0), (0.86, 0.48), (1.0, 0.0)],
            churn_hz=21.0 + variant * 2.0,
            f1_wt=0.56,
            f2_wt=0.78,
            sheen_wt=0.46,
            sub_wt=0.20,
            wet_pops=6,
        )
        # Silky wet sticky parting sheen as thick glue peels off the moving leg.
        add_silky_adhesive_peel(
            buf,
            dur * 0.26,
            dur * 0.56,
            0.46,
            rng,
            f_start=980.0 * pitch,
            f_end=2550.0 * pitch,
            rip_rate_start=24.0,
            rip_rate_end=56.0,
            wet_glide=0.58,
            lip_smacks=5,
        )
        add_organic_suction_release(buf, dur * 0.52, 185.0 * pitch, 330.0 * pitch, 0.42, rng, dur_s=0.058, lip_mix=0.56, droplet_tail=False)
        for _ in range(3):
            t0 = float(rng.uniform(0.12, dur - 0.10))
            add_minnaert_bubble(buf, t0, float(rng.uniform(220.0, 440.0) * pitch), float(rng.uniform(0.16, 0.28)), rng, viscosity=0.72)
        buf = add_natural_air_reflections(buf, [(5.5, 0.10), (13.0, 0.05)])
        return finalize_waveform(buf, target_peak=0.80, fade_in_s=0.006, fade_out_s=0.030, lp_hz=8800.0)

    def synth_glue_struggle(variant: int, rng):
        # 4 energetic double-tug wet glue squelches + hollow suction cavity pulls + glossy strand peel!
        dur = [0.54, 0.60, 0.49, 0.56][variant]
        pitch = [1.00, 0.91, 1.09, 0.96][variant]
        buf = make_buffer(dur)
        mid = dur * [0.48, 0.51, 0.46, 0.50][variant]
        add_body_thump(buf, 0.015, 118.0 * pitch, 58.0 * pitch, 0.042, 0.30)
        add_body_thump(buf, mid, 126.0 * pitch, 62.0 * pitch, 0.038, 0.28)
        # Surge 1: deep downward-to-upward sticky wrench.
        add_fluid_squelch_gesture(
            buf,
            0.008,
            mid + 0.04,
            [(0.0, 260.0 * pitch), (0.45, 620.0 * pitch), (0.85, 380.0 * pitch), (1.0, 240.0 * pitch)],
            [(0.0, 880.0 * pitch), (0.45, 2050.0 * pitch), (0.85, 1320.0 * pitch), (1.0, 820.0 * pitch)],
            0.86,
            rng,
            q1=4.4,
            q2=3.5,
            amp_pts=[(0.0, 0.15), (0.34, 1.0), (0.78, 0.65), (1.0, 0.0)],
            churn_hz=28.0,
            f1_wt=0.56,
            f2_wt=0.78,
            sheen_wt=0.52,
            sub_wt=0.20,
            wet_pops=5,
        )
        # Surge 2: higher urgent counter-pull with glossy peel!
        add_fluid_squelch_gesture(
            buf,
            mid - 0.02,
            dur - mid - 0.01,
            [(0.0, 290.0 * pitch), (0.48, 720.0 * pitch), (0.88, 420.0 * pitch), (1.0, 260.0 * pitch)],
            [(0.0, 960.0 * pitch), (0.48, 2380.0 * pitch), (0.88, 1450.0 * pitch), (1.0, 880.0 * pitch)],
            0.88,
            rng,
            q1=4.6,
            q2=3.6,
            amp_pts=[(0.0, 0.0), (0.35, 1.0), (0.80, 0.58), (1.0, 0.0)],
            churn_hz=31.0,
            f1_wt=0.54,
            f2_wt=0.80,
            sheen_wt=0.55,
            sub_wt=0.18,
            wet_pops=5,
        )
        add_organic_suction_release(buf, mid * 0.52, 190.0 * pitch, 360.0 * pitch, 0.58, rng, dur_s=0.062, lip_mix=0.68, droplet_tail=False)
        add_organic_suction_release(buf, mid + (dur - mid) * 0.42, 225.0 * pitch, 420.0 * pitch, 0.52, rng, dur_s=0.056, lip_mix=0.72, droplet_tail=False)
        add_silky_adhesive_peel(
            buf,
            0.03,
            dur - 0.06,
            0.54,
            rng,
            f_start=1050.0 * pitch,
            f_end=3100.0 * pitch,
            rip_rate_start=30.0,
            rip_rate_end=72.0,
            amp_pts=[(0.0, 0.1), (0.25, 0.90), (0.50, 0.32), (0.75, 1.0), (1.0, 0.0)],
            wet_glide=0.52,
            lip_smacks=7,
        )
        for _ in range(4):
            t0 = float(rng.uniform(0.08, dur - 0.09))
            add_minnaert_bubble(buf, t0, float(rng.uniform(250.0, 540.0) * pitch), float(rng.uniform(0.18, 0.30)), rng, viscosity=0.68)
        buf = add_natural_air_reflections(buf, [(4.8, 0.10), (11.5, 0.05)])
        return finalize_waveform(buf, target_peak=0.83, fade_in_s=0.004, fade_out_s=0.026, lp_hz=9200.0)

    def synth_glue_stretch(variant: int, rng):
        # Silky, glossy, damp thick-glue strands pulling taut: smooth upward wet suction glide + glossy fine peel!
        dur = [0.56, 0.62, 0.50, 0.58][variant]
        pitch = [1.00, 0.92, 1.09, 0.96][variant]
        buf = make_buffer(dur)
        # Smooth upward-stretching wet liquid cavity glide (silky gooey 'ssshluuup' stretch).
        add_fluid_squelch_gesture(
            buf,
            0.012,
            dur - 0.035,
            [(0.0, 260.0 * pitch), (0.45, 460.0 * pitch), (0.85, 720.0 * pitch), (1.0, 520.0 * pitch)],
            [(0.0, 880.0 * pitch), (0.48, 1620.0 * pitch), (0.86, 2550.0 * pitch), (1.0, 1780.0 * pitch)],
            0.74,
            rng,
            q1=4.8,
            q2=4.0,
            amp_pts=[(0.0, 0.0), (0.22, 0.68), (0.76, 1.0), (0.94, 0.36), (1.0, 0.0)],
            churn_hz=18.0 + variant * 2.0,
            f1_wt=0.46,
            f2_wt=0.78,
            sheen_wt=0.58,
            sheen_range=(2200.0, 6800.0),
            sub_wt=0.10,
            wet_pops=4,
        )
        # Silky accelerating glossy adhesive peel sheen (zero buzzing horn, zero dry popcorn).
        add_silky_adhesive_peel(
            buf,
            0.025,
            dur - 0.045,
            0.82,
            rng,
            f_start=1100.0 * pitch,
            f_end=3500.0 * pitch,
            rip_rate_start=24.0,
            rip_rate_end=76.0,
            amp_pts=[(0.0, 0.08), (0.32, 0.72), (0.82, 1.0), (1.0, 0.0)],
            wet_glide=0.56,
            lip_smacks=9,
        )
        add_organic_suction_release(buf, dur * 0.73, 250.0 * pitch, 460.0 * pitch, 0.42, rng, dur_s=0.052, lip_mix=0.68, droplet_tail=False)
        buf = add_natural_air_reflections(buf, [(4.2, 0.09), (9.5, 0.04)])
        return finalize_waveform(buf, target_peak=0.80, fade_in_s=0.008, fade_out_s=0.028, hp_hz=85.0, lp_hz=9200.0)

    def synth_glue_snap(variant: int, rng):
        # Crisp glossy wet strand break-pop + delicate wet rebound slap + tiny glossy droplets.
        dur = [0.23, 0.26, 0.21, 0.25][variant]
        pitch = [1.00, 0.91, 1.11, 1.04][variant]
        buf = make_buffer(dur)
        add_organic_suction_release(buf, 0.004, 340.0 * pitch, 720.0 * pitch, 0.88, rng, dur_s=0.038, q_start=4.8, q_end=2.4, lip_mix=0.85, droplet_tail=False)
        # Quick crisp glossy thread separation shimmer right on break.
        add_silky_adhesive_peel(buf, 0.003, 0.032, 0.56, rng, f_start=1800.0 * pitch, f_end=4200.0 * pitch, rip_rate_start=65.0, rip_rate_end=110.0, wet_glide=0.35, lip_smacks=2)
        # Soft wet glob rebound slap 28 ms later.
        slap_t = 0.028 + variant * 0.004
        add_fluid_squelch_gesture(
            buf,
            slap_t,
            0.075,
            [(0.0, 620.0 * pitch), (0.5, 340.0 * pitch), (1.0, 240.0 * pitch)],
            [(0.0, 1950.0 * pitch), (1.0, 980.0 * pitch)],
            0.54,
            rng,
            q1=3.6,
            q2=3.0,
            amp_pts=[(0.0, 0.35), (0.20, 1.0), (1.0, 0.0)],
            churn_hz=36.0,
            f1_wt=0.48,
            f2_wt=0.72,
            sheen_wt=0.50,
            sub_wt=0.14,
            wet_pops=2,
        )
        for idx in range(3):
            dt = 0.078 + idx * float(rng.uniform(0.022, 0.035))
            if dt < dur - 0.03:
                add_minnaert_bubble(buf, dt, float(rng.uniform(620.0, 1450.0) * pitch), 0.24 * (0.78**idx), rng, viscosity=0.45)
        buf = add_natural_air_reflections(buf, [(3.2, 0.08)])
        return finalize_waveform(buf, target_peak=0.82, fade_in_s=0.002, fade_out_s=0.020, hp_hz=90.0, lp_hz=9200.0)

    def synth_glue_pour(variant: int, rng):
        # Thick glossy syrupy 'gloop-glug-gloop' pour stream + rolling puddle fold!
        dur = [0.76, 0.84][variant]
        pitch = [1.00, 0.92][variant]
        buf = make_buffer(dur)
        add_fluid_squelch_gesture(
            buf,
            0.015,
            dur - 0.04,
            [(0.0, 420.0 * pitch), (0.45, 330.0 * pitch), (1.0, 240.0 * pitch)],
            [(0.0, 1380.0 * pitch), (0.50, 1080.0 * pitch), (1.0, 820.0 * pitch)],
            0.76,
            rng,
            q1=4.4,
            q2=3.4,
            amp_pts=[(0.0, 0.0), (0.14, 0.86), (0.80, 0.94), (1.0, 0.0)],
            churn_hz=17.0,
            f1_wt=0.58,
            f2_wt=0.74,
            sheen_wt=0.40,
            sub_wt=0.20,
            wet_pops=6,
        )
        glugs = [0.08, 0.25, 0.44, 0.62] if variant == 0 else [0.10, 0.29, 0.50, 0.68]
        for idx, gt in enumerate(glugs):
            gp = pitch * (1.06 - 0.045 * idx)
            add_minnaert_bubble(buf, gt, 210.0 * gp, 0.68, rng, viscosity=0.68)
            add_minnaert_bubble(buf, gt + 0.032, 330.0 * gp, 0.36, rng, viscosity=0.62)
            add_organic_suction_release(buf, gt + 0.010, 175.0 * gp, 275.0 * gp, 0.34, rng, dur_s=0.055, lip_mix=0.42, droplet_tail=False)
        buf = add_natural_air_reflections(buf, [(6.5, 0.11), (15.0, 0.05)])
        return finalize_waveform(buf, target_peak=0.80, fade_in_s=0.008, fade_out_s=0.034, hp_hz=72.0, lp_hz=8200.0)

    def synth_glue_scoop(variant: int, rng):
        # Glossy dense liquid scoop squelch + crisp suction break + subtle bucket wall knock.
        dur = [0.52, 0.58][variant]
        pitch = [1.00, 0.92][variant]
        buf = make_buffer(dur)
        add_body_thump(buf, 0.016, 118.0 * pitch, 64.0 * pitch, 0.036, 0.26)
        add_fluid_squelch_gesture(
            buf,
            0.010,
            dur - 0.038,
            [(0.0, 260.0 * pitch), (0.45, 560.0 * pitch), (0.78, 380.0 * pitch), (1.0, 240.0 * pitch)],
            [(0.0, 920.0 * pitch), (0.45, 1920.0 * pitch), (0.80, 1280.0 * pitch), (1.0, 840.0 * pitch)],
            0.84,
            rng,
            q1=4.2,
            q2=3.4,
            amp_pts=[(0.0, 0.10), (0.28, 1.0), (0.72, 0.85), (1.0, 0.0)],
            churn_hz=23.0,
            f1_wt=0.56,
            f2_wt=0.76,
            sheen_wt=0.48,
            sub_wt=0.18,
            wet_pops=5,
        )
        add_organic_suction_release(buf, 0.21, 195.0 * pitch, 370.0 * pitch, 0.66, rng, dur_s=0.064, lip_mix=0.66, droplet_tail=True)
        add_wood_plank_body(buf, 0.022, 330.0 * pitch, 0.20, rng, brittle=False, decay_scale=1.0)
        for _ in range(4):
            t0 = float(rng.uniform(0.11, dur - 0.09))
            add_minnaert_bubble(buf, t0, float(rng.uniform(225.0, 460.0) * pitch), float(rng.uniform(0.18, 0.28)), rng, viscosity=0.68)
        buf = add_natural_air_reflections(buf, [(5.5, 0.10), (12.5, 0.05)])
        return finalize_waveform(buf, target_peak=0.81, fade_in_s=0.005, fade_out_s=0.030, hp_hz=70.0, lp_hz=8800.0)

    def synth_glue_boot_stuck(variant: int, rng):
        # Strained boot-cavity suction pull + deep hollow vacuum pop + leather slip thud + sticky strand peel!
        dur = [0.58, 0.64, 0.55][variant]
        pitch = [1.00, 0.91, 1.07][variant]
        buf = make_buffer(dur)
        pop_t = 0.19 + variant * 0.015
        add_fluid_squelch_gesture(
            buf,
            0.010,
            pop_t + 0.05,
            [(0.0, 220.0 * pitch), (0.72, 420.0 * pitch), (1.0, 260.0 * pitch)],
            [(0.0, 780.0 * pitch), (0.75, 1480.0 * pitch), (1.0, 920.0 * pitch)],
            0.68,
            rng,
            q1=4.6,
            q2=3.6,
            amp_pts=[(0.0, 0.12), (0.62, 0.90), (0.92, 1.0), (1.0, 0.0)],
            churn_hz=20.0,
            f1_wt=0.60,
            f2_wt=0.72,
            sheen_wt=0.40,
            sub_wt=0.24,
            wet_pops=4,
        )
        add_organic_suction_release(buf, pop_t, 140.0 * pitch, 330.0 * pitch, 0.92, rng, dur_s=0.075, q_start=5.8, q_end=2.8, lip_mix=0.72, droplet_tail=True)
        add_body_thump(buf, pop_t + 0.020, 126.0 * pitch, 52.0 * pitch, 0.058, 0.54)
        add_silky_adhesive_peel(buf, pop_t + 0.028, dur - pop_t - 0.065, 0.58, rng, f_start=1100.0 * pitch, f_end=3200.0 * pitch, rip_rate_start=36.0, rip_rate_end=20.0, wet_glide=0.52, lip_smacks=6)
        buf = add_natural_air_reflections(buf, [(6.0, 0.11), (13.5, 0.05)])
        return finalize_waveform(buf, target_peak=0.84, fade_in_s=0.005, fade_out_s=0.030, hp_hz=64.0, lp_hz=8800.0)

    def synth_glue_boot_recover(variant: int, rng):
        # Satisfying crisp hollow wet suction pop + tactile leather boot yank-free!
        dur = [0.41, 0.46, 0.39][variant]
        pitch = [1.00, 1.08, 0.93][variant]
        buf = make_buffer(dur)
        pop_t = 0.100 + variant * 0.010
        add_fluid_squelch_gesture(
            buf,
            0.008,
            pop_t + 0.04,
            [(0.0, 280.0 * pitch), (0.85, 560.0 * pitch), (1.0, 420.0 * pitch)],
            [(0.0, 960.0 * pitch), (0.85, 1950.0 * pitch), (1.0, 1420.0 * pitch)],
            0.56,
            rng,
            q1=4.4,
            q2=3.5,
            amp_pts=[(0.0, 0.18), (0.76, 1.0), (1.0, 0.0)],
            churn_hz=26.0,
            f1_wt=0.54,
            f2_wt=0.76,
            sheen_wt=0.48,
            sub_wt=0.14,
            wet_pops=3,
        )
        add_organic_suction_release(buf, pop_t, 195.0 * pitch, 465.0 * pitch, 0.94, rng, dur_s=0.068, q_start=5.6, q_end=2.6, lip_mix=0.78, droplet_tail=True)
        add_wood_plank_body(buf, pop_t + 0.022, 185.0 * pitch, 0.36, rng, brittle=False, decay_scale=0.82)
        add_silky_adhesive_peel(buf, pop_t + 0.024, dur - pop_t - 0.065, 0.42, rng, f_start=1200.0 * pitch, f_end=3300.0 * pitch, rip_rate_start=45.0, rip_rate_end=24.0, wet_glide=0.45, lip_smacks=4)
        buf = add_natural_air_reflections(buf, [(4.5, 0.09), (10.5, 0.04)])
        return finalize_waveform(buf, target_peak=0.83, fade_in_s=0.004, fade_out_s=0.025, hp_hz=70.0, lp_hz=9200.0)

    def synth_glue_sole_step(variant: int, rng):
        # 4 short glossy tacky shoe-sole squish & peel-offs from floor (clean, tactile, zero irritation).
        dur = [0.20, 0.23, 0.18, 0.21][variant]
        pitch = [1.00, 0.92, 1.10, 1.04][variant]
        buf = make_buffer(dur)
        add_fluid_squelch_gesture(
            buf,
            0.004,
            0.095,
            [(0.0, 360.0 * pitch), (0.55, 640.0 * pitch), (1.0, 420.0 * pitch)],
            [(0.0, 1220.0 * pitch), (0.55, 2250.0 * pitch), (1.0, 1420.0 * pitch)],
            0.54,
            rng,
            q1=3.8,
            q2=3.2,
            amp_pts=[(0.0, 0.32), (0.32, 1.0), (1.0, 0.0)],
            churn_hz=38.0,
            f1_wt=0.46,
            f2_wt=0.76,
            sheen_wt=0.54,
            sub_wt=0.10,
            wet_pops=2,
        )
        add_silky_adhesive_peel(
            buf,
            0.022,
            dur - 0.052,
            0.76,
            rng,
            f_start=1250.0 * pitch,
            f_end=3750.0 * pitch,
            rip_rate_start=38.0,
            rip_rate_end=92.0,
            wet_glide=0.48,
            lip_smacks=5,
        )
        add_organic_suction_release(buf, dur - 0.072, 290.0 * pitch, 560.0 * pitch, 0.44, rng, dur_s=0.042, lip_mix=0.72, droplet_tail=False)
        buf = add_natural_air_reflections(buf, [(3.0, 0.07)])
        return finalize_waveform(buf, target_peak=0.76, fade_in_s=0.0025, fade_out_s=0.017, hp_hz=90.0, lp_hz=9200.0)

    def synth_glue_scrape(variant: int, rng):
        # Smooth putty-knife blade glide across surface + glossy gummy roll-up peel!
        dur = [0.37, 0.42, 0.34][variant]
        pitch = [1.00, 0.93, 1.08][variant]
        buf = make_buffer(dur)
        add_wood_plank_body(buf, 0.004, 540.0 * pitch, 0.40, rng, brittle=True, decay_scale=0.60)
        # Continuous smooth steel/blade edge glide (clean resonant friction via ZDF-SVF, zero static).
        gn = int(round((dur - 0.032) * SAMPLE_RATE))
        g_env = smooth_curve(gn, [(0.0, 0.0), (0.14, 0.92), (0.72, 1.0), (0.94, 0.38), (1.0, 0.0)])
        g_mod = 0.55 + 0.45 * smooth_random_env(gn, rng, cutoff_hz=45.0, contrast=1.2)
        g_fc1 = smooth_curve(gn, [(0.0, 1180.0 * pitch), (0.60, 1620.0 * pitch), (1.0, 1980.0 * pitch)])
        g_fc2 = smooth_curve(gn, [(0.0, 2250.0 * pitch), (0.60, 2950.0 * pitch), (1.0, 3450.0 * pitch)])
        blade = (0.76 * normalize_rms(svf_filter(rng.standard_normal(gn) * g_mod, g_fc1, 5.8, mode="bp"), 0.25)
                 + 0.34 * normalize_rms(svf_filter(rng.standard_normal(gn) * g_mod, g_fc2, 5.2, mode="bp"), 0.22)) * g_env
        b_pk = float(np.max(np.abs(blade)))
        if b_pk > 1e-7:
            mix_at(buf, blade / b_pk, 0.010, 0.58)
        add_silky_adhesive_peel(
            buf,
            0.022,
            dur - 0.056,
            0.74,
            rng,
            f_start=1100.0 * pitch,
            f_end=3500.0 * pitch,
            rip_rate_start=32.0,
            rip_rate_end=78.0,
            wet_glide=0.46,
            lip_smacks=7,
        )
        buf = add_natural_air_reflections(buf, [(3.5, 0.08), (8.2, 0.04)])
        return finalize_waveform(buf, target_peak=0.80, fade_in_s=0.003, fade_out_s=0.022, hp_hz=110.0, lp_hz=9000.0)

    def synth_sticky_board_place(variant: int, rng):
        # Authentic dry thin wooden plank/trapdoor slap onto floor + subtle glossy glue coat settle.
        dur = [0.30, 0.34][variant]
        pitch = [1.00, 0.92][variant]
        buf = make_buffer(dur)
        add_body_thump(buf, 0.005, 118.0 * pitch, 60.0 * pitch, 0.032, 0.42)
        add_wood_plank_body(buf, 0.004, 185.0 * pitch, 0.88, rng, brittle=False, decay_scale=1.0)
        add_wood_plank_body(buf, 0.036 + variant * 0.007, 206.0 * pitch, 0.38, rng, brittle=False, decay_scale=0.80)
        add_silky_adhesive_peel(buf, 0.062, dur - 0.10, 0.28, rng, f_start=1100.0 * pitch, f_end=2400.0 * pitch, rip_rate_start=34.0, rip_rate_end=18.0, wet_glide=0.45, lip_smacks=3)
        buf = add_natural_air_reflections(buf, [(4.2, 0.10), (9.8, 0.04)])
        return finalize_waveform(buf, target_peak=0.82, fade_in_s=0.002, fade_out_s=0.022, hp_hz=68.0, lp_hz=7800.0)

    def synth_sticky_board_break(variant: int, rng):
        # Crisp brittle thin-wood snap/splinter cracks + silky tacky adhesive tear between halves.
        dur = [0.38, 0.43][variant]
        pitch = [1.00, 0.91][variant]
        buf = make_buffer(dur)
        add_body_thump(buf, 0.004, 136.0 * pitch, 64.0 * pitch, 0.028, 0.34)
        add_wood_plank_body(buf, 0.004, 218.0 * pitch, 0.90, rng, brittle=True, decay_scale=0.95)
        splinters = [0.024, 0.049, 0.084, 0.130, 0.170] if variant == 0 else [0.020, 0.045, 0.076, 0.118, 0.162, 0.206]
        for idx, off in enumerate(splinters):
            add_wood_plank_body(buf, off, 240.0 * pitch * float(rng.uniform(0.90, 1.22)), 0.64 * (0.80**idx), rng, brittle=True, decay_scale=0.75)
        add_silky_adhesive_peel(buf, 0.055, dur - 0.10, 0.60, rng, f_start=1200.0 * pitch, f_end=3700.0 * pitch, rip_rate_start=34.0, rip_rate_end=84.0, wet_glide=0.45, lip_smacks=6)
        add_organic_suction_release(buf, dur - 0.105, 230.0 * pitch, 460.0 * pitch, 0.38, rng, dur_s=0.048, lip_mix=0.68, droplet_tail=False)
        buf = add_natural_air_reflections(buf, [(4.2, 0.10), (10.0, 0.05)])
        return finalize_waveform(buf, target_peak=0.84, fade_in_s=0.002, fade_out_s=0.022, hp_hz=72.0, lp_hz=8800.0)

    def synth_sticky_board_step(variant: int, rng):
        # 4 distinct crisp tacky sole-on-glue smacks + hollow thin-wood board tap + sticky seal grab.
        dur = [0.22, 0.25, 0.20, 0.24][variant]
        pitch = [1.00, 0.92, 1.09, 1.03][variant]
        buf = make_buffer(dur)
        add_wood_plank_body(buf, 0.005, 198.0 * pitch, 0.62, rng, brittle=False, decay_scale=0.80)
        add_fluid_squelch_gesture(
            buf,
            0.004,
            0.095,
            [(0.0, 520.0 * pitch), (0.45, 360.0 * pitch), (1.0, 270.0 * pitch)],
            [(0.0, 1720.0 * pitch), (0.50, 1220.0 * pitch), (1.0, 920.0 * pitch)],
            0.56,
            rng,
            q1=3.8,
            q2=3.0,
            amp_pts=[(0.0, 0.45), (0.25, 1.0), (1.0, 0.0)],
            churn_hz=36.0,
            f1_wt=0.48,
            f2_wt=0.76,
            sheen_wt=0.52,
            sub_wt=0.12,
            wet_pops=2,
        )
        add_organic_suction_release(buf, 0.036, 220.0 * pitch, 420.0 * pitch, 0.56, rng, dur_s=0.048, lip_mix=0.70, droplet_tail=False)
        add_silky_adhesive_peel(buf, 0.042, dur - 0.072, 0.48, rng, f_start=1200.0 * pitch, f_end=3200.0 * pitch, rip_rate_start=44.0, rip_rate_end=26.0, wet_glide=0.46, lip_smacks=4)
        buf = add_natural_air_reflections(buf, [(3.2, 0.08)])
        return finalize_waveform(buf, target_peak=0.81, fade_in_s=0.002, fade_out_s=0.019, hp_hz=76.0, lp_hz=8800.0)

    def synth_sticky_board_reveal(variant: int, rng):
        # Sudden wooden trapdoor flip-snap + tacky adhesive grab pop + quick wood board settle rattle.
        dur = [0.39, 0.43][variant]
        pitch = [1.00, 0.93][variant]
        buf = make_buffer(dur)
        add_wood_plank_body(buf, 0.004, 248.0 * pitch, 0.90, rng, brittle=True, decay_scale=0.85)
        add_organic_suction_release(buf, 0.040, 215.0 * pitch, 460.0 * pitch, 0.72, rng, dur_s=0.056, lip_mix=0.76, droplet_tail=False)
        add_silky_adhesive_peel(buf, 0.038, 0.19, 0.54, rng, f_start=1300.0 * pitch, f_end=3600.0 * pitch, rip_rate_start=48.0, rip_rate_end=30.0, wet_glide=0.44, lip_smacks=5)
        rattles = [0.112, 0.174, 0.236, 0.294] if variant == 0 else [0.122, 0.194, 0.262, 0.326]
        for idx, rt in enumerate(rattles):
            add_wood_plank_body(buf, rt, 222.0 * pitch * float(rng.uniform(0.95, 1.08)), 0.46 * (0.68**idx), rng, brittle=False, decay_scale=0.72)
        buf = add_natural_air_reflections(buf, [(4.0, 0.09), (9.5, 0.04)])
        return finalize_waveform(buf, target_peak=0.84, fade_in_s=0.002, fade_out_s=0.022, hp_hz=72.0, lp_hz=8800.0)

    def synth_sticky_board_struggle(variant: int, rng):
        # 4 distinct double-tug silky tape/glue-trap sole peels + glossy wet shear + subtle wood board flex knocks!
        dur = [0.48, 0.54, 0.45, 0.51][variant]
        pitch = [1.00, 0.92, 1.09, 0.97][variant]
        buf = make_buffer(dur)
        mid = dur * [0.47, 0.50, 0.45, 0.48][variant]
        # Tug 1: rising silky sticky peel off the board.
        add_silky_adhesive_peel(
            buf,
            0.012,
            mid - 0.008,
            0.84,
            rng,
            f_start=1150.0 * pitch,
            f_end=3600.0 * pitch,
            rip_rate_start=32.0,
            rip_rate_end=84.0,
            amp_pts=[(0.0, 0.12), (0.35, 0.85), (0.85, 1.0), (1.0, 0.0)],
            wet_glide=0.52,
            lip_smacks=6,
        )
        # Tug 2: sharper counter-pull peel.
        add_silky_adhesive_peel(
            buf,
            mid + 0.016,
            dur - mid - 0.048,
            0.88,
            rng,
            f_start=1280.0 * pitch,
            f_end=4100.0 * pitch,
            rip_rate_start=36.0,
            rip_rate_end=96.0,
            amp_pts=[(0.0, 0.08), (0.35, 0.90), (0.85, 1.0), (1.0, 0.0)],
            wet_glide=0.50,
            lip_smacks=7,
        )
        # Damp tacky shear body underneath.
        add_fluid_squelch_gesture(
            buf,
            0.014,
            dur - 0.036,
            [(0.0, 320.0 * pitch), (0.36, 620.0 * pitch), (0.50, 340.0 * pitch), (0.82, 720.0 * pitch), (1.0, 380.0 * pitch)],
            [(0.0, 1120.0 * pitch), (0.36, 2150.0 * pitch), (0.50, 1180.0 * pitch), (0.82, 2450.0 * pitch), (1.0, 1280.0 * pitch)],
            0.58,
            rng,
            q1=4.0,
            q2=3.4,
            amp_pts=[(0.0, 0.1), (0.28, 0.95), (0.50, 0.30), (0.78, 1.0), (1.0, 0.0)],
            churn_hz=28.0,
            f1_wt=0.44,
            f2_wt=0.72,
            sheen_wt=0.54,
            sub_wt=0.10,
            wet_pops=4,
        )
        add_wood_plank_body(buf, 0.026, 178.0 * pitch, 0.36, rng, brittle=False, decay_scale=0.80)
        add_wood_plank_body(buf, mid + 0.036, 192.0 * pitch, 0.32, rng, brittle=False, decay_scale=0.76)
        add_organic_suction_release(buf, mid - 0.012, 235.0 * pitch, 465.0 * pitch, 0.48, rng, dur_s=0.048, lip_mix=0.74, droplet_tail=False)
        buf = add_natural_air_reflections(buf, [(3.8, 0.09), (8.8, 0.04)])
        return finalize_waveform(buf, target_peak=0.82, fade_in_s=0.004, fade_out_s=0.024, hp_hz=78.0, lp_hz=9200.0)

    def synth_sticky_board_release(variant: int, rng):
        # Decisive accelerating silky peel-zip + clean hollow suction pop off wood + light wood bounce tap!
        dur = [0.36, 0.41, 0.34][variant]
        pitch = [1.00, 1.07, 0.94][variant]
        buf = make_buffer(dur)
        rip_end = 0.19 + variant * 0.015
        add_silky_adhesive_peel(
            buf,
            0.008,
            rip_end,
            0.86,
            rng,
            f_start=1150.0 * pitch,
            f_end=4450.0 * pitch,
            rip_rate_start=36.0,
            rip_rate_end=115.0,
            amp_pts=[(0.0, 0.12), (0.45, 0.85), (0.88, 1.0), (1.0, 0.0)],
            wet_glide=0.46,
            lip_smacks=7,
        )
        pop_t = rip_end - 0.014
        add_organic_suction_release(buf, pop_t, 215.0 * pitch, 520.0 * pitch, 0.92, rng, dur_s=0.064, q_start=5.5, q_end=2.5, lip_mix=0.80, droplet_tail=True)
        add_wood_plank_body(buf, pop_t + 0.024, 210.0 * pitch, 0.38, rng, brittle=False, decay_scale=0.75)
        buf = add_natural_air_reflections(buf, [(3.8, 0.09), (9.0, 0.04)])
        return finalize_waveform(buf, target_peak=0.83, fade_in_s=0.003, fade_out_s=0.023, hp_hz=76.0, lp_hz=9400.0)

    def synth_sticky_board_coat(variant: int, rng):
        # Smooth wet glossy glue spreading stroke across wooden plank + shiny settling bubbles.
        dur = [0.56, 0.62][variant]
        pitch = [1.00, 0.93][variant]
        buf = make_buffer(dur)
        add_wood_plank_body(buf, 0.016, 190.0 * pitch, 0.30, rng, brittle=False, decay_scale=0.90)
        add_fluid_squelch_gesture(
            buf,
            0.012,
            dur * 0.78,
            [(0.0, 340.0 * pitch), (0.38, 740.0 * pitch), (0.75, 520.0 * pitch), (1.0, 340.0 * pitch)],
            [(0.0, 1220.0 * pitch), (0.38, 2550.0 * pitch), (0.75, 1820.0 * pitch), (1.0, 1180.0 * pitch)],
            0.80,
            rng,
            q1=3.8,
            q2=3.0,
            amp_pts=[(0.0, 0.0), (0.18, 0.92), (0.58, 1.0), (0.88, 0.46), (1.0, 0.0)],
            churn_hz=20.0,
            f1_wt=0.50,
            f2_wt=0.78,
            sheen_wt=0.52,
            sub_wt=0.12,
            wet_pops=5,
        )
        add_silky_adhesive_peel(buf, dur * 0.30, dur * 0.54, 0.40, rng, f_start=1100.0 * pitch, f_end=2800.0 * pitch, rip_rate_start=32.0, rip_rate_end=18.0, wet_glide=0.55, lip_smacks=4)
        for i in range(4):
            t0 = dur * 0.42 + i * float(rng.uniform(0.042, 0.062))
            if t0 < dur - 0.068:
                add_minnaert_bubble(buf, t0, float(rng.uniform(280.0, 540.0) * pitch), float(rng.uniform(0.16, 0.26)), rng, viscosity=0.68)
        buf = add_natural_air_reflections(buf, [(5.0, 0.09), (11.5, 0.04)])
        return finalize_waveform(buf, target_peak=0.80, fade_in_s=0.007, fade_out_s=0.032, hp_hz=74.0, lp_hz=8800.0)

    # -----------------------------------------------------------------------
    # 5 Dedicated Multi-Material Struggle Foley Events (4 Variants Each = 20 Clips)
    # -----------------------------------------------------------------------

    def synth_struggle_mud(variant: int, rng):
        # Heavy sloppy earthy wet mud/bog/clay suction churn ('schloooorp-blorp!').
        dur = [0.54, 0.60, 0.49, 0.56][variant]
        pitch = [1.00, 0.90, 1.08, 0.95][variant]
        buf = make_buffer(dur)
        mid = dur * [0.48, 0.51, 0.46, 0.50][variant]
        add_body_thump(buf, 0.016, 102.0 * pitch, 52.0 * pitch, 0.048, 0.36)
        add_body_thump(buf, mid, 110.0 * pitch, 54.0 * pitch, 0.044, 0.32)
        add_fluid_squelch_gesture(
            buf,
            0.008,
            mid + 0.045,
            [(0.0, 190.0 * pitch), (0.45, 450.0 * pitch), (0.85, 260.0 * pitch), (1.0, 180.0 * pitch)],
            [(0.0, 620.0 * pitch), (0.45, 1420.0 * pitch), (0.85, 860.0 * pitch), (1.0, 600.0 * pitch)],
            0.86,
            rng,
            q1=4.2,
            q2=3.4,
            amp_pts=[(0.0, 0.14), (0.34, 1.0), (0.80, 0.62), (1.0, 0.0)],
            churn_hz=23.0 + variant * 2.0,
            f1_wt=0.64,
            f2_wt=0.72,
            sheen_wt=0.38,
            sheen_range=(1800.0, 5200.0),
            sub_wt=0.26,
            wet_pops=5,
        )
        add_fluid_squelch_gesture(
            buf,
            mid - 0.02,
            dur - mid - 0.01,
            [(0.0, 210.0 * pitch), (0.46, 510.0 * pitch), (0.88, 290.0 * pitch), (1.0, 190.0 * pitch)],
            [(0.0, 680.0 * pitch), (0.46, 1600.0 * pitch), (0.88, 940.0 * pitch), (1.0, 640.0 * pitch)],
            0.88,
            rng,
            q1=4.3,
            q2=3.4,
            amp_pts=[(0.0, 0.0), (0.34, 1.0), (0.82, 0.56), (1.0, 0.0)],
            churn_hz=26.0,
            f1_wt=0.62,
            f2_wt=0.74,
            sheen_wt=0.40,
            sheen_range=(1900.0, 5400.0),
            sub_wt=0.24,
            wet_pops=5,
        )
        add_organic_suction_release(buf, mid * 0.54, 155.0 * pitch, 295.0 * pitch, 0.56, rng, dur_s=0.068, lip_mix=0.56, droplet_tail=False)
        add_organic_suction_release(buf, mid + (dur - mid) * 0.44, 175.0 * pitch, 330.0 * pitch, 0.48, rng, dur_s=0.060, lip_mix=0.58, droplet_tail=False)
        for _ in range(5):
            t0 = float(rng.uniform(0.08, dur - 0.09))
            add_minnaert_bubble(buf, t0, float(rng.uniform(165.0, 350.0) * pitch), float(rng.uniform(0.20, 0.34)), rng, viscosity=0.74)
        buf = add_natural_air_reflections(buf, [(5.5, 0.10), (13.0, 0.05)])
        return finalize_waveform(buf, target_peak=0.82, fade_in_s=0.005, fade_out_s=0.028, hp_hz=64.0, lp_hz=7600.0)

    def synth_struggle_sand(variant: int, rng):
        # 4 silky shifting granular quicksand avalanche surges + fine settling sand trickle!
        dur = [0.52, 0.58, 0.47, 0.54][variant]
        pitch = [1.00, 0.93, 1.07, 0.97][variant]
        buf = make_buffer(dur)
        mid = dur * [0.47, 0.50, 0.45, 0.49][variant]
        add_body_thump(buf, 0.018, 96.0 * pitch, 54.0 * pitch, 0.040, 0.28)
        add_body_thump(buf, mid, 104.0 * pitch, 58.0 * pitch, 0.036, 0.24)
        add_silky_sand_avalanche(
            buf,
            0.008,
            dur - 0.026,
            0.90,
            rng,
            amp_pts=[(0.0, 0.08), (0.20, 1.0), (0.44, 0.30), (0.68, 0.96), (0.86, 0.38), (1.0, 0.0)],
            bulk_mix=0.30,
        )
        add_silky_sand_avalanche(
            buf,
            dur * 0.56,
            dur * 0.41,
            0.36,
            rng,
            amp_pts=[(0.0, 0.0), (0.25, 0.85), (1.0, 0.0)],
            bulk_mix=0.10,
        )
        buf = add_natural_air_reflections(buf, [(3.5, 0.07)])
        return finalize_waveform(buf, target_peak=0.80, fade_in_s=0.004, fade_out_s=0.026, hp_hz=85.0, lp_hz=9200.0)

    def synth_struggle_resin(variant: int, rng):
        # Ultra-thick slow heavy syrupy honey/tar/slime suction tug (smoother, deeper, slower than glue).
        dur = [0.58, 0.64, 0.53, 0.60][variant]
        pitch = [1.00, 0.91, 1.07, 0.95][variant]
        buf = make_buffer(dur)
        add_body_thump(buf, 0.022, 94.0 * pitch, 50.0 * pitch, 0.052, 0.28)
        add_fluid_squelch_gesture(
            buf,
            0.010,
            dur - 0.034,
            [(0.0, 185.0 * pitch), (0.34, 410.0 * pitch), (0.62, 245.0 * pitch), (0.86, 445.0 * pitch), (1.0, 195.0 * pitch)],
            [(0.0, 620.0 * pitch), (0.34, 1340.0 * pitch), (0.62, 820.0 * pitch), (0.86, 1460.0 * pitch), (1.0, 660.0 * pitch)],
            0.88,
            rng,
            q1=5.0,
            q2=4.0,
            amp_pts=[(0.0, 0.0), (0.24, 0.94), (0.54, 0.52), (0.78, 1.0), (1.0, 0.0)],
            churn_hz=15.0 + variant * 1.5,
            f1_wt=0.64,
            f2_wt=0.74,
            sheen_wt=0.38,
            sheen_range=(1800.0, 5000.0),
            sub_wt=0.24,
            wet_pops=4,
        )
        add_organic_suction_release(buf, dur * 0.38, 155.0 * pitch, 285.0 * pitch, 0.56, rng, dur_s=0.072, q_start=5.8, q_end=2.8, lip_mix=0.54, droplet_tail=False)
        add_silky_adhesive_peel(buf, 0.08, dur - 0.14, 0.42, rng, f_start=860.0 * pitch, f_end=2300.0 * pitch, rip_rate_start=18.0, rip_rate_end=44.0, wet_glide=0.65, lip_smacks=5)
        for _ in range(4):
            t0 = float(rng.uniform(0.11, dur - 0.09))
            add_minnaert_bubble(buf, t0, float(rng.uniform(165.0, 320.0) * pitch), float(rng.uniform(0.18, 0.30)), rng, viscosity=0.84)
        buf = add_natural_air_reflections(buf, [(6.0, 0.11), (14.0, 0.05)])
        return finalize_waveform(buf, target_peak=0.81, fade_in_s=0.008, fade_out_s=0.032, hp_hz=66.0, lp_hz=7600.0)

    def synth_struggle_web(variant: int, rng):
        # 4 distinct taut dry cobweb silk friction swishes + delicate crisp silk-thread micro-snaps.
        dur = [0.46, 0.52, 0.42, 0.48][variant]
        buf = make_buffer(dur)
        add_taut_silk_pull(
            buf,
            0.008,
            dur - 0.024,
            0.90,
            rng,
            amp_pts=[(0.0, 0.14), (0.22, 1.0), (0.48, 0.28), (0.74, 0.98), (1.0, 0.0)],
            snap_count=9 + variant * 2,
        )
        add_body_thump(buf, 0.014, 130.0, 76.0, 0.024, 0.14)
        buf = add_natural_air_reflections(buf, [(3.2, 0.07)])
        return finalize_waveform(buf, target_peak=0.79, fade_in_s=0.003, fade_out_s=0.022, hp_hz=110.0, lp_hz=9200.0)

    def synth_struggle_liquid(variant: int, rng):
        # 4 lively murky liquid thrash clips: 2 punchy swept splash waves + authentic Minnaert bubbles + spray!
        dur = [0.54, 0.60, 0.48, 0.56][variant]
        pitch = [1.00, 0.92, 1.08, 0.96][variant]
        buf = make_buffer(dur)
        mid = dur * [0.45, 0.48, 0.44, 0.47][variant]
        add_body_thump(buf, 0.015, 118.0 * pitch, 62.0 * pitch, 0.036, 0.26)
        add_body_thump(buf, mid, 128.0 * pitch, 66.0 * pitch, 0.034, 0.22)
        add_water_splash_surge(buf, 0.008, mid + 0.07, 0.86, rng, pitch=pitch, bubbles=6 + (variant % 2))
        add_water_splash_surge(buf, mid - 0.015, dur - mid - 0.01, 0.88, rng, pitch=pitch * 1.05, bubbles=7)
        buf = add_natural_air_reflections(buf, [(5.0, 0.10), (12.0, 0.05)])
        return finalize_waveform(buf, target_peak=0.81, fade_in_s=0.004, fade_out_s=0.028, hp_hz=78.0, lp_hz=9600.0)

    synthesizers = {
        "glue.enter": synth_glue_enter,
        "glue.wade": synth_glue_wade,
        "glue.struggle": synth_glue_struggle,
        "glue.stretch": synth_glue_stretch,
        "glue.snap": synth_glue_snap,
        "glue.pour": synth_glue_pour,
        "glue.scoop": synth_glue_scoop,
        "glue.boot_stuck": synth_glue_boot_stuck,
        "glue.boot_recover": synth_glue_boot_recover,
        "glue.sole_step": synth_glue_sole_step,
        "glue.scrape": synth_glue_scrape,
        "sticky_board.place": synth_sticky_board_place,
        "sticky_board.break": synth_sticky_board_break,
        "sticky_board.step": synth_sticky_board_step,
        "sticky_board.reveal": synth_sticky_board_reveal,
        "sticky_board.struggle": synth_sticky_board_struggle,
        "sticky_board.release": synth_sticky_board_release,
        "sticky_board.coat": synth_sticky_board_coat,
        "struggle.mud": synth_struggle_mud,
        "struggle.sand": synth_struggle_sand,
        "struggle.resin": synth_struggle_resin,
        "struggle.web": synth_struggle_web,
        "struggle.liquid": synth_struggle_liquid,
    }

    def synthesize(event_id: str, variant_index: int, stem: str):
        rng = np.random.default_rng(deterministic_seed(stem))
        samples = synthesizers[event_id](variant_index, rng)
        pcm16 = np.rint(np.clip(samples, -1.0, 1.0) * 32767.0).astype("<i2")
        stats = {
            "duration": len(samples) / SAMPLE_RATE,
            "peak": float(np.max(np.abs(samples))),
            "rms": float(np.sqrt(np.mean(samples * samples))),
            "dc": float(np.mean(samples)),
        }
        return pcm16.tobytes(), stats

    return synthesize


def write_wav(path: Path, pcm16_bytes: bytes) -> None:
    """Write mono 44,100 Hz 16-bit PCM WAV."""
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(CHANNELS)
        wf.setsampwidth(SAMPLE_WIDTH)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(pcm16_bytes)


def encode_wav_to_ogg(ffmpeg_exe: str, wav_path: Path, ogg_path: Path) -> None:
    """Encode a mono 44.1 kHz WAV file to mono 44.1 kHz Ogg Vorbis."""
    ogg_path.parent.mkdir(parents=True, exist_ok=True)
    cmd = [
        ffmpeg_exe,
        "-y",
        "-hide_banner",
        "-loglevel",
        "error",
        "-i",
        str(wav_path),
        "-c:a",
        "libvorbis",
        "-ac",
        "1",
        "-ar",
        str(SAMPLE_RATE),
        "-q:a",
        "5",
        str(ogg_path),
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True)
    if proc.returncode != 0:
        detail = (proc.stderr or proc.stdout).strip()
        raise RuntimeError(f"ffmpeg failed ({proc.returncode}) for {ogg_path.name}: {detail}")


def generate_all(
    ffmpeg_path: str | None = None,
    update_sounds_json: bool = True,
    print_stats: bool = False,
) -> int:
    """Generate all managed Ogg Vorbis files and optionally update sounds.json."""
    ffmpeg_exe = resolve_ffmpeg(ffmpeg_path)
    synthesize = _build_dsp_engine()

    total = 0
    with tempfile.TemporaryDirectory(prefix="mfqm_glue_audio_") as tmp_dir:
        tmp_root = Path(tmp_dir)
        for event_id, stems in EVENT_SPECS:
            for variant_index, stem in enumerate(stems):
                pcm_bytes, stats = synthesize(event_id, variant_index, stem)
                wav_path = tmp_root / f"{stem.replace('/', '_')}.wav"
                ogg_path = SOUNDS_DIR / f"{stem}.ogg"
                write_wav(wav_path, pcm_bytes)
                encode_wav_to_ogg(ffmpeg_exe, wav_path, ogg_path)
                size = ogg_path.stat().st_size
                total += 1
                if print_stats:
                    print(
                        f"  {stem}.ogg: {stats['duration']:.3f}s | peak={stats['peak']:.3f} | "
                        f"rms={stats['rms']:.3f} | dc={stats['dc']:+.2e} | {size} B"
                    )

    if update_sounds_json:
        write_sounds_json(SOUNDS_JSON)

    print(
        f"Generated {total} mono 44100 Hz Ogg Vorbis files across {len(EVENT_SPECS)} events"
        + (" and updated sounds.json." if update_sounds_json else ".")
    )
    return 0


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--verify",
        action="store_true",
        help="Verify sounds.json and all generated Ogg Vorbis files using pure Python stdlib.",
    )
    parser.add_argument(
        "--generate",
        action="store_true",
        help="Generate all glue, sticky_board, and struggle .ogg files (default when --verify and --write-sounds-json are omitted).",
    )
    parser.add_argument(
        "--write-sounds-json",
        action="store_true",
        help="Update src/main/resources/assets/mfqm/sounds.json cleanly preserving existing entries.",
    )
    parser.add_argument(
        "--no-sounds-json",
        action="store_true",
        help="Skip updating sounds.json when generating .ogg files.",
    )
    parser.add_argument(
        "--ffmpeg",
        type=str,
        default=None,
        help="Path to ffmpeg executable (otherwise FFMPEG_EXE, PATH, or imageio_ffmpeg).",
    )
    parser.add_argument(
        "--stats",
        action="store_true",
        help="Print per-file duration, peak, RMS, DC offset, and size during generation.",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)

    if args.verify and (args.generate or args.write_sounds_json):
        print("ERROR: --verify cannot be combined with generation or --write-sounds-json", file=sys.stderr)
        return 2

    if args.verify:
        errors = verify_assets()
        for err in errors:
            print(f"FAIL: {err}", file=sys.stderr)
        return 1 if errors else 0

    if args.write_sounds_json and not args.generate:
        write_sounds_json(SOUNDS_JSON)
        print(f"Updated {SOUNDS_JSON.relative_to(ROOT).as_posix()} preserving existing entries.")
        return 0

    return generate_all(
        ffmpeg_path=args.ffmpeg,
        update_sounds_json=not args.no_sounds_json,
        print_stats=args.stats,
    )


if __name__ == "__main__":
    raise SystemExit(main())
