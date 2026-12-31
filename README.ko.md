# 문서에 「모른다」고 적힌 계산법을 풀었습니다

![깨진 블록이 고쳐지는 모습](docs/repair.svg)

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

F06은 단파 라디오로 암호문을 보내는 디지털 방송입니다. 이 방송을 연구하는 [Priyom.org](https://priyom.org/number-stations/digital/f06/protocol) 문서에는 오류 정정 계산법을 모른다고 적혀 있습니다(2026년 12월 31일 확인).

답은 **리드-솔로몬**입니다. QR코드에 때가 묻어도 읽히게 해 주는 그 방식입니다.

![블록 구조와 부호어 하나](docs/block.svg)

## 뭐가 함정이었나

숫자를 있는 그대로 안 보내고 한 번 바꿔서 보냅니다. 0은 0이고, v는 a를 v-1번 곱한 값입니다. 이걸 모르고 교과서대로 맞추면 하나도 안 맞습니다.

## 진짜 맞나

- Priyom 문서에 실린 예시 블록의 오류 정정 96비트가 전부 맞습니다.
- 계산법을 찾은 뒤에 새로 받은 방송에서, 서로 다른 내용 541개 중 539개는 전부 맞는 사본이 있습니다. 나머지 둘은 수신 상태가 나빴던 것으로 보입니다.
- 일부러 엉뚱한 블록과 짝지으면 541개 중 하나도 안 맞습니다.
- 깨져서 못 쓰던 블록 1042개 중 514개가 되살아났습니다.

암호를 푸는 도구는 아닙니다. 지지직거려서 깨진 글자를 되돌리는 도구입니다. 암호 내용은 이걸로 못 읽습니다.

## 돌려 보기

파이썬 3만 있으면 됩니다.

```
python f06_ecc.py
python f01_checksum.py
```

자세한 규칙, 시험 방법, 아직 못 푼 자리는 [영어 설명](README.md)에 있습니다.

만든 사람은 **KidDev**입니다: [kiddev.kr](https://kiddev.kr), [github.com/kiddevkr](https://github.com/kiddevkr), [유튜브 @kiddevkr](https://www.youtube.com/@kiddevkr). 2026년 12월에 AI와 함께 풀었고, MIT 라이선스라서 이름만 남기면 어디든 써도 됩니다.
