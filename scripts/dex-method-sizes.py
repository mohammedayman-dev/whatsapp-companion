#!/usr/bin/env python3
"""List the largest methods in an APK's dex files, by instruction units.

Why this exists: build 448 crashed on the user's phone with

    java.lang.VerifyError: Verifier rejected class rr3: void rr3.o(...) failed to verify,
    "copy-reference v15<-v163 type=BooleanConstant"

and build 448's R8 mapping says rr3 is HomeScreenKt and o is its HomeScreen composable: one
method of 12,345 instruction units with 200 registers. ART's verifier lost track of a register's
type inside that method. The emulator passed every build that failed on that phone, so CI cannot
catch this by running the app; the next best thing is to record how big our biggest methods are
and watch the number come down as the two giant screens are split into composables.

Usage:
    dex-method-sizes.py APK [--top N] [--max UNITS] [--mapping mapping.txt]

Prints the N largest methods. With --mapping, names are shown as the source declared them.
With --max, exits non-zero when the largest method exceeds that many instruction units.
"""

import argparse
import re
import struct
import sys
import zipfile


def uleb(data, off):
    result = 0
    shift = 0
    while True:
        byte = data[off]
        off += 1
        result |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return result, off
        shift += 7


class Dex:
    def __init__(self, data):
        self.data = data
        self.string_ids_size, self.string_ids_off = struct.unpack_from('<II', data, 56)
        self.type_ids_off = struct.unpack_from('<I', data, 68)[0]
        self.proto_ids_off = struct.unpack_from('<I', data, 76)[0]
        self.method_ids_off = struct.unpack_from('<I', data, 92)[0]
        self.class_defs_size, self.class_defs_off = struct.unpack_from('<II', data, 96)

    def string(self, index):
        off = struct.unpack_from('<I', self.data, self.string_ids_off + 4 * index)[0]
        _, off = uleb(self.data, off)
        end = self.data.index(b'\x00', off)
        return self.data[off:end].decode('utf-8', 'replace')

    def type_name(self, index):
        return self.string(struct.unpack_from('<I', self.data, self.type_ids_off + 4 * index)[0])

    def methods(self):
        """Yield (class_descriptor, method_name, instruction_units)."""
        for class_index in range(self.class_defs_size):
            base = self.class_defs_off + 32 * class_index
            descriptor = self.type_name(struct.unpack_from('<I', self.data, base)[0])
            class_data_off = struct.unpack_from('<I', self.data, base + 24)[0]
            if class_data_off == 0:
                continue
            off = class_data_off
            static_fields, off = uleb(self.data, off)
            instance_fields, off = uleb(self.data, off)
            direct_methods, off = uleb(self.data, off)
            virtual_methods, off = uleb(self.data, off)
            for _ in range(static_fields + instance_fields):
                _, off = uleb(self.data, off)
                _, off = uleb(self.data, off)
            # Direct and virtual methods are two separate lists, and each one starts with an
            # absolute method index rather than a difference.
            for count in (direct_methods, virtual_methods):
                method_index = 0
                for _ in range(count):
                    diff, off = uleb(self.data, off)
                    _, off = uleb(self.data, off)
                    code_off, off = uleb(self.data, off)
                    method_index += diff
                    if code_off == 0:
                        continue
                    name_index = struct.unpack_from(
                        '<I', self.data, self.method_ids_off + 8 * method_index + 4)[0]
                    name = self.string(name_index)
                    insns = struct.unpack_from('<I', self.data, code_off + 12)[0]
                    yield descriptor, name, insns


def load_mapping(path):
    """(obfuscated class, obfuscated member) -> original signature, from an R8 mapping file."""
    names = {}
    current = None
    class_line = re.compile(r'^(\S+) -> (\S+):$')
    member_line = re.compile(r'^\s+(?:\d+:\d+:)?(.+) -> (\S+)$')
    with open(path, 'r', encoding='utf-8', errors='replace') as handle:
        for line in handle:
            match = class_line.match(line)
            if match:
                current = match.group(2)
                names[(current, '')] = match.group(1)
                continue
            if current is None:
                continue
            match = member_line.match(line)
            if match:
                names[(current, match.group(2))] = match.group(1)
    return names


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('apk')
    parser.add_argument('--top', type=int, default=10)
    parser.add_argument('--max', type=int, default=0, help='fail above this many instruction units')
    parser.add_argument('--mapping', default=None)
    args = parser.parse_args()

    names = load_mapping(args.mapping) if args.mapping else {}
    found = []
    with zipfile.ZipFile(args.apk) as apk:
        for entry in apk.namelist():
            if entry.startswith('classes') and entry.endswith('.dex'):
                for descriptor, name, insns in Dex(apk.read(entry)).methods():
                    found.append((insns, descriptor, name))
    found.sort(reverse=True)

    print('largest methods in %s (instruction units):' % args.apk)
    for insns, descriptor, name in found[:args.top]:
        # Mapping files name classes without the dex descriptor's L...; wrapper.
        key = descriptor[1:-1] if descriptor.startswith('L') and descriptor.endswith(';') else descriptor
        original_class = names.get((key, ''), descriptor)
        original_member = names.get((key, name), name)
        print('%8d  %s.%s   [dex: %s.%s]' % (insns, original_class, original_member, descriptor, name))

    largest = found[0][0] if found else 0
    print('largest method: %d instruction units' % largest)
    if args.max and largest > args.max:
        print('FAIL: above the %d unit ceiling' % args.max)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
