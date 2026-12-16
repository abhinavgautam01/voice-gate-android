import io
import unittest
import wave
from server import authorized, read_voice

class RelayTest(unittest.TestCase):
    def test_token(self):
        self.assertTrue(authorized("Bearer abc", "abc"))
        self.assertFalse(authorized("Bearer ábc", "abc"))
        self.assertFalse(authorized("", "abc"))

    def test_wave(self):
        b = io.BytesIO()
        with wave.open(b, "wb") as f:
            f.setparams((1, 2, 16000, 0, "NONE", "not compressed"))
            f.writeframes(bytes(160000))
        raw = b.getvalue()
        self.assertTrue(read_voice(raw))
        self.assertFalse(read_voice(raw[:-2]))
        self.assertFalse(read_voice(b"X" * len(raw)))
