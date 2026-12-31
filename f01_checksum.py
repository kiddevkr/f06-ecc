"""F01 (FSK 200/500) checksums. ASCII values, position counted from 1. No dependencies.

    python f01_checksum.py   # self-test
"""


def checksum(chars):
    s = 0
    for i, ch in enumerate(chars, 1):
        s = (s + (ord(ch) ^ i)) ^ i
        if s > 990:
            s -= 990
    return s


def block_ok(b):
    """25-character block: type, checksum 1, index (3, space padded), payload (15), checksum 2 (3, space padded)."""
    return checksum(b[7:22]) == int(b[1:4]) and checksum(b[:22]) == int(b[22:25])


def header_ok(b):
    """29-character header block: "(", checksum, payload (25)."""
    return checksum(b[4:29]) == int(b[1:4])


if __name__ == "__main__":
    # Examples from https://priyom.org/number-stations/digital/f01/protocol
    assert block_ok("=81439 973441830128062148")
    assert header_ok("(2161117700116593161201901599")
    print("published examples match")
