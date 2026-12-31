# F06 payload ECC, solved

![A damaged block being repaired by the decoder](docs/repair.svg)

<p align="center">
  <a href="https://github.com/kiddevkr/f06-ecc/actions/workflows/tests.yml"><img src="https://github.com/kiddevkr/f06-ecc/actions/workflows/tests.yml/badge.svg" alt="tests"></a>
  <img src="https://img.shields.io/badge/python-3-3776ab?logo=python&logoColor=white" alt="Python 3">
  <img src="https://img.shields.io/badge/dependencies-none-2ea44f" alt="no dependencies">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-8250df" alt="MIT license"></a>
</p>

<p align="center">
  <b>KidDev</b> ·
  <a href="https://kiddev.kr">kiddev.kr</a> ·
  <a href="https://github.com/kiddevkr">GitHub</a> ·
  <a href="https://www.youtube.com/@kiddevkr">YouTube</a>
</p>

> "the ECC algorithm is not known"
> ([priyom.org, F06 protocol](https://priyom.org/number-stations/digital/f06/protocol), read on 31 December 2026)

It is **Reed-Solomon RS(15,9) over GF(16)**, with the nibbles written as exponents.

F06 is a digital shortwave mode for encrypted messages (FSK, 200 baud, 1000 Hz shift). A third of every block is error correction data. This repository has the rule, a small encoder and decoder, and the tests. It recovers damaged blocks. It does not decrypt messages.

[한국어 설명](README.ko.md)

The animation above is the example block from priyom.org with 3 nibbles damaged in each of its 4 pieces, before and after `repair()`. This is how the pieces are laid out:

![F06 block layout and one codeword](docs/block.svg)

## Try it

Python 3, no dependencies.

```
$ python f06_ecc.py
published example: ECC 1d4f7fa2f0c603a56bbf64cd matches; CRC and index check match
0 wrong nibbles in every piece: 500 / 500 restored
1 wrong nibbles in every piece: 500 / 500 restored
2 wrong nibbles in every piece: 500 / 500 restored
3 wrong nibbles in every piece: 500 / 500 restored
4 wrong nibbles in every piece: 0 / 500 restored
```

```python
from f06_ecc import ecc, repair, crc_ok

ecc("1f2ab981ebe994c78a5900eb32bb5ded40dd")   # '1d4f7fa2f0c603a56bbf64cd'

fixed = repair(received)                      # 60 hex digits, on-air order
if fixed and crc_ok(fixed):
    ...                                       # block recovered
```

### Java

[`F06Ecc.java`](F06Ecc.java) does the same in one file, no dependencies (`java F06Ecc.java` runs its self-test). If your decoder keeps the 288-bit block as 36 bytes, sync included, it is one call before you read the data:

```java
F06Ecc.repairFrame(frame);   // repairs int[36] in place; false = could not, frame unchanged
```

It only changes the block when the repaired payload also passes the CRC. The block index is outside the ECC and the CRC, so check it separately with `indexCheck`. Both versions give the same result on 3,000 random damaged blocks and on 3,961 blocks from my recordings.

## The rule

| Parameter | Value |
|---|---|
| Code | RS(15,9) over GF(16), 4 interleaved codewords per block |
| Field polynomial | x^4 + x + 1 |
| Generator roots | a^1 to a^6 |
| Generator | z^6 + 7z^5 + 9z^4 + 3z^3 + 12z^2 + 10z + 12 (field values in the usual polynomial basis, a = 2) |
| Order | first data nibble = highest power, then the 6 ECC nibbles |
| **Nibble mapping** | **0 means 0, and v means a^(v-1)** |

The last row is the catch. If you read the nibbles as ordinary field elements, none of the Reed-Solomon codes I tried fits, and the ECC does not look linear in the data bits.

## Does it hold up?

The rule reproduces all 96 ECC bits of the example block on priyom.org. After finding it, I tested it on 24 new recordings from 22 to 31 December 2026:

| Test | Result |
|---|---|
| Distinct nonzero payloads with a valid CRC | 541 |
| of these, at least one received copy matches in all 96 ECC bits | **539** |
| Control: ECC taken from a different payload | 0 of 541 |
| Blocks with a bad CRC | 1042 |
| of these, the decoder returns a result | 735 |
| of these, the CRC is then valid | **514** |
| Corrected blocks that can be compared with a clean copy | 310, **all identical** |

<details>
<summary>Details for the sceptical</summary>

- **The two payloads without a perfect copy.** In one, the decoder changes only ECC nibbles. The other was received once and has 10 wrong ECC nibbles.
- **Clean copy** means a block in the same recording with the same index, a valid index check and a valid CRC before any correction. The pairing uses the index only, never the corrected payload.
- **Other codes.** I tried 1440 parameter sets on 40 payloads: 2 field polynomials, 15 first roots, 8 root steps, 3 nibble mappings, both nibble orders. Four fit all 40 and the rest fit none. The four are the same code: the same six roots listed in either direction, or the reciprocal roots with the nibbles reversed.
- **Limits.** The code corrects up to 3 wrong nibbles per piece. With more errors the decoder can return a wrong codeword. That is what the 221 results with a bad CRC are, so always check the CRC after correcting.

</details>

## Also in here

### F06 block index check (partial)

priyom.org says the basics of this one are understood, so it may not be new. The 5 check bits are the XOR of one fixed value per index bit that is set:

| Index bit | 1 | 2 | 4 | 8 | 16 | 32 | 64 | 128 | 256 |
|---|---|---|---|---|---|---|---|---|---|
| Value | 10011 | 10101 | 11001 | 10110 | 11110 | 11000 | 10001 | 10010 | 10100 |

The value for 256 comes from the table of known index checks that linkfanel (Priyom.org) shared on 31 December 2026. The formula matches all 479 entries of that table, index 0 to 478.

In my own recordings it matches 2895 of 2917 CRC-valid blocks, over all index values from 0 to 187. The CRC does not cover the index, so a damaged index can still come with a valid CRC. Of the 22 others, 15 have a payload that also arrived with a valid index 1 or 2 bits away, and 7 have nothing to compare with. Two more blocks showed an index above 255 and were left out.

**Still open:** the values for index bits 512 and 1024. One clean block with that bit set is enough to get each of them.

### F01 checksums

F01 is a different mode. Its [protocol page](https://priyom.org/number-stations/digital/f01/protocol) describes two checksums but gives no formula. Both use this one, over ASCII values with positions counted from 1:

```python
s = 0
for i, ch in enumerate(chars, 1):
    s = (s + (ord(ch) ^ i)) ^ i
    if s > 990:
        s -= 990
```

- **First checksum:** the 15 payload characters. The header block has only this checksum, over its 25 payload characters.
- **Second checksum** (normal blocks only): the first 22 characters of the block, including the padding spaces.

Both example blocks on priyom.org match. So do all 790 distinct blocks that I received at least twice between 22 and 31 December 2026. The code is in `f01_checksum.py`.

## Credits

The block layout, the interleaving and the example blocks come from the [Priyom.org](https://priyom.org) team. Their protocol page made this possible. No other broadcast data is included here.

Found by **KidDev** together with AI, December 2026: [kiddev.kr](https://kiddev.kr), [github.com/kiddevkr](https://github.com/kiddevkr), [YouTube @kiddevkr](https://www.youtube.com/@kiddevkr).

MIT License: use it anywhere, just keep the name.
