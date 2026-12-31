"""Makes a WebM video, because the Android emulator package has none. As in those that Lemmy's servers make, the index comes last."""

import base64
import struct

WIDTH, HEIGHT = 320, 180
PICTURES_PER_SECOND = 10
# A blue and a red picture, as VP8 stores them.
PICTURES = [base64.b64decode(data) for data in (
    "0A8AnQEqQAG0AABHCIWFiIWEiAICAnWqA/gD+gIGtqT3BoFkn2vbmyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4"
    "eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eyc4eycuAP740Av/y47Y6Tef/Lj//w4+owoP/C/g",
    "kA8AnQEqQAG0AABHCIWFiIWEiAICAnWqA/gCBoaE9waBZJ9r25snOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsn"
    "OHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnOHsnLgD+/Z2v/5Ka/xty1f/zIr+ZFfzIr/5iAA==")]


def element(ident, content):
    """A part of the file. The size always takes eight bytes."""
    return bytes.fromhex(ident) + struct.pack(">Q", 1 << 56 | len(content)) + content


def number(ident, value):
    return element(ident, struct.pack(">Q", value))


def text(ident, value):
    return element(ident, value.encode())


def make_webm(seconds, bytes_per_second):
    """Its color changes every second. Each second is a cluster, filled up with nothing."""
    header = element("1A45DFA3", number("4286", 1) + number("42F7", 1) + number("42F2", 4) + number("42F3", 8) + text("4282", "webm")
                     + number("4287", 2) + number("4285", 2))
    # A moment takes a millisecond.
    info = element("1549A966", number("2AD7B1", 1_000_000) + element("4489", struct.pack(">d", seconds * 1000)) + text("4D80", "check")
                   + text("5741", "check"))
    tracks = element("1654AE6B", element("AE", number("D7", 1) + number("73C5", 1) + number("83", 1) + text("86", "V_VP8")
                                         + element("E0", number("B0", WIDTH) + number("BA", HEIGHT))))

    def start(index):
        """Tells where the index is, counted from here."""
        return element("114D9B74", element("4DBB", element("53AB", bytes.fromhex("1C53BB6B")) + number("53AC", index))) + info + tracks

    content, places = b"", []
    for second in range(seconds):
        cluster = number("E7", second * 1000) + b"".join(
            element("A3", struct.pack(">BhB", 0x81, place * 1000 // PICTURES_PER_SECOND, 0x80) + PICTURES[second % 2])
            for place in range(PICTURES_PER_SECOND))
        places.append(len(start(0)) + len(content))
        content += element("1F43B675", cluster + element("EC", bytes(bytes_per_second - len(cluster))))
    index = element("1C53BB6B", b"".join(
        element("BB", number("B3", second * 1000) + element("B7", number("F7", 1) + number("F1", place))) for second, place in enumerate(places)))
    return header + element("18538067", start(len(start(0)) + len(content)) + content + index)
