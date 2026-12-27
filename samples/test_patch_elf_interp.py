import pathlib
import struct
import tempfile
import unittest

from samples.patch_elf_interp import PAGE_SIZE, patch


class PatchElfInterpTest(unittest.TestCase):
    def make_fixture(self, path: pathlib.Path, interpreter: bytes = b"/lib/ld-musl-aarch64.so.1\0") -> None:
        data = bytearray(120 + len(interpreter))
        data[:16] = b"\x7fELF" + bytes([2, 1, 1]) + bytes(9)
        struct.pack_into("<HHI", data, 16, 2, 183, 1)
        struct.pack_into("<Q", data, 32, 64)
        struct.pack_into("<HHH", data, 52, 64, 56, 1)
        struct.pack_into("<IIQQQQQQ", data, 64, 3, 4, 120, 0, 0, len(interpreter), len(interpreter), 1)
        data[120:] = interpreter
        path.write_bytes(data)

    def test_appends_runtime_resolved_interpreter_and_updates_header(self):
        with tempfile.TemporaryDirectory() as directory:
            source = pathlib.Path(directory) / "guest"
            destination = pathlib.Path(directory) / "guest.patched"
            self.make_fixture(source)
            patch(source, destination, "/proc/self/cwd/libzproot_loader.so")

            data = destination.read_bytes()
            p_offset = struct.unpack_from("<Q", data, 72)[0]
            p_filesz = struct.unpack_from("<Q", data, 96)[0]
            p_memsz = struct.unpack_from("<Q", data, 104)[0]
            self.assertEqual(p_offset % PAGE_SIZE, 0)
            self.assertEqual(p_filesz, len(b"/proc/self/cwd/libzproot_loader.so") + 1)
            self.assertEqual(p_memsz, p_filesz)
            self.assertEqual(
                data[p_offset : p_offset + p_filesz],
                b"/proc/self/cwd/libzproot_loader.so\0",
            )
            self.assertEqual(source.read_bytes()[120:], b"/lib/ld-musl-aarch64.so.1\0")

    def test_rejects_non_aarch64_and_non_elf_sources(self):
        with tempfile.TemporaryDirectory() as directory:
            source = pathlib.Path(directory) / "bad"
            destination = pathlib.Path(directory) / "out"
            source.write_bytes(b"not an elf")
            with self.assertRaises(ValueError):
                patch(source, destination, "/loader")
            self.make_fixture(source)
            data = bytearray(source.read_bytes())
            struct.pack_into("<H", data, 18, 62)
            source.write_bytes(data)
            with self.assertRaises(ValueError):
                patch(source, destination, "/loader")

    def test_rejects_ambiguous_pt_interp_table(self):
        with tempfile.TemporaryDirectory() as directory:
            source = pathlib.Path(directory) / "guest"
            destination = pathlib.Path(directory) / "out"
            self.make_fixture(source)
            data = bytearray(source.read_bytes())
            data.extend(bytes(56))
            struct.pack_into("<H", data, 56, 2)
            struct.pack_into("<IIQQQQQQ", data, 120, 3, 4, 120, 0, 0, 8, 8, 1)
            source.write_bytes(data)
            with self.assertRaises(ValueError):
                patch(source, destination, "/loader")

    def test_rejects_relative_or_oversized_interpreter(self):
        with tempfile.TemporaryDirectory() as directory:
            source = pathlib.Path(directory) / "guest"
            destination = pathlib.Path(directory) / "out"
            self.make_fixture(source)
            with self.assertRaises(ValueError):
                patch(source, destination, "relative-loader")
            with self.assertRaises(ValueError):
                patch(source, destination, "/" + "x" * 512)


if __name__ == "__main__":
    unittest.main()
