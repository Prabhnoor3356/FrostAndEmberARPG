#!/usr/bin/env python3
"""
Generates launcher icon and streams an aligned Android APK directly to disk
(low RAM usage even for 200+ MB HD asset APKs).
- resources.arsc: STORED, 4-byte aligned
- assets/**/*.wav|ogg|mp3|png: STORED, 4-byte aligned (required for Android AssetFileDescriptor audio streaming)
- lib/**/*.so: STORED, 16384-byte aligned
- classes.dex / text / shader resources: DEFLATED
"""
import os
import struct
import sys
import zipfile
import zlib


def write_png(path, width, height, rgba_rows):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = bytearray()
    for row in rgba_rows:
        raw.append(0)
        raw.extend(row)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = bytearray(b"\x89PNG\r\n\x1a\n")
    png.extend(chunk(b"IHDR", ihdr))
    png.extend(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
    png.extend(chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def generate_icon(out_path):
    size = 96
    rows = []
    cx = cy = size / 2.0
    for y in range(size):
        row = bytearray()
        for x in range(size):
            dx = x - cx
            dy = y - cy
            dist = (dx * dx + dy * dy) ** 0.5
            if max(abs(dx), abs(dy)) > 43:
                r, g, b, a = 0, 0, 0, 0
            elif max(abs(dx), abs(dy)) > 40:
                r, g, b, a = 56, 189, 248, 255
            elif abs(dx) + abs(dy) < 26:
                if dx < -2:
                    r, g, b, a = 56, 189, 248, 255
                elif dx > 2:
                    r, g, b, a = 249, 115, 22, 255
                else:
                    r, g, b, a = 250, 204, 21, 255
            elif dist < 34:
                r, g, b, a = 15, 23, 42, 255
            else:
                r, g, b, a = 30, 41, 59, 255
            row.extend((r, g, b, a))
        rows.append(row)
    write_png(out_path, size, size, rows)


def _write_entry(fout, central_dir, entry_count, name, data, store, align):
    name_b = name.encode("utf-8")
    crc = zlib.crc32(data) & 0xFFFFFFFF
    if store:
        method = 0
        comp = data
    else:
        method = 8
        co = zlib.compressobj(6, zlib.DEFLATED, -15)
        comp = co.compress(data) + co.flush()

    offset = fout.tell()
    extra = b""
    if align > 0:
        data_start = offset + 30 + len(name_b)
        rem = data_start % align
        if rem != 0:
            pad = align - rem
            if pad < 4:
                pad += align
            extra = struct.pack("<HH", 0xFFFF, pad - 4) + (b"\x00" * (pad - 4))

    lfh = struct.pack(
        "<IHHHHHIIIHH",
        0x04034B50, 20, 0, method, 0, 0, crc, len(comp), len(data), len(name_b), len(extra)
    )
    fout.write(lfh)
    fout.write(name_b)
    if extra:
        fout.write(extra)
    fout.write(comp)

    cdh = struct.pack(
        "<IHHHHHHIIIHHHHHII",
        0x02014B50, 20, 20, 0, method, 0, 0, crc, len(comp), len(data),
        len(name_b), 0, 0, 0, 0, 0, offset
    )
    central_dir.extend(cdh)
    central_dir.extend(name_b)
    return entry_count + 1


def align_and_build_apk(res_apk_path, dex_path, lib_dir, assets_dir, out_apk_path, resource_jars=()):
    seen_names = set()
    central_dir = bytearray()
    entry_count = 0

    with open(out_apk_path, "wb") as fout:
        with zipfile.ZipFile(res_apk_path, "r") as zin:
            for info in zin.infolist():
                data = zin.read(info.filename)
                align = 4 if info.filename == "resources.arsc" else 0
                store = info.filename == "resources.arsc" or info.filename.endswith(".png")
                entry_count = _write_entry(fout, central_dir, entry_count, info.filename, data, store, align)
                seen_names.add(info.filename)

        with open(dex_path, "rb") as f:
            entry_count = _write_entry(fout, central_dir, entry_count, "classes.dex", f.read(), False, 0)
            seen_names.add("classes.dex")

        for jar_path in resource_jars:
            if not os.path.isfile(jar_path):
                continue
            with zipfile.ZipFile(jar_path, "r") as zjar:
                for info in zjar.infolist():
                    fn = info.filename
                    if fn.endswith("/") or fn.endswith(".class") or fn.endswith(".gwt.xml"):
                        continue
                    if fn.startswith("META-INF/") or fn in seen_names:
                        continue
                    seen_names.add(fn)
                    entry_count = _write_entry(fout, central_dir, entry_count, fn, zjar.read(fn), False, 0)

        if assets_dir and os.path.isdir(assets_dir):
            for root, _, files in sorted(os.walk(assets_dir)):
                for fn in sorted(files):
                    full = os.path.join(root, fn)
                    rel = "assets/" + os.path.relpath(full, assets_dir).replace("\\", "/")
                    if rel in seen_names:
                        continue
                    seen_names.add(rel)
                    low = fn.lower()
                    store = low.endswith((".wav", ".ogg", ".mp3", ".png"))
                    align = 4 if store else 0
                    with open(full, "rb") as f:
                        entry_count = _write_entry(fout, central_dir, entry_count, rel, f.read(), store, align)

        if lib_dir and os.path.isdir(lib_dir):
            for root, _, files in sorted(os.walk(lib_dir)):
                for fn in sorted(files):
                    if fn.endswith(".so"):
                        full = os.path.join(root, fn)
                        rel = os.path.relpath(full, os.path.dirname(lib_dir)).replace("\\", "/")
                        with open(full, "rb") as f:
                            entry_count = _write_entry(fout, central_dir, entry_count, rel, f.read(), True, 16384)

        cd_offset = fout.tell()
        fout.write(central_dir)
        eocd = struct.pack(
            "<IHHHHIIH",
            0x06054B50, 0, 0, entry_count, entry_count, len(central_dir), cd_offset, 0
        )
        fout.write(eocd)


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "icon":
        generate_icon(sys.argv[2])
    elif cmd == "pack":
        align_and_build_apk(sys.argv[2], sys.argv[3], sys.argv[4], sys.argv[5], sys.argv[6], sys.argv[7:])
