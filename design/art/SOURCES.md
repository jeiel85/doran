# 그림·글꼴 출처

카테고리 그림과 일러스트는 모두 Codex CLI(`codex exec`, 이미지 생성 도구)로 만들었습니다(2026-11-17). 글자는 그림에 넣지 않습니다.

| 원본(`source/`) | 프롬프트(`prompts/`) | 쓰는 곳 |
|---|---|---|
| categories-a · b | categories-a.txt · categories-b.txt | 카테고리·자산 그림 32종 |
| ill-hero · ill-family-link · ill-empty · ill-capture | 같은 이름 | 첫 화면·가족 연결·빈 화면·자동 기록 |
| `icon/donerdi.svg` · `icon/donerdi-fg.svg` | (손으로 그린 벡터, 2027-01-02) | 런처 아이콘, 홈의 동전, 웹·Play 아이콘 |

## 만드는 차례

```bash
python design/make_icon.py                  # 아이콘과 동전 (android, docs, web, Play 512)
python design/make_art.py                   # 카테고리·일러스트 (android, docs)
python design/make_docs.py <캡처 폴더>      # 소개 페이지 화면
python design/make_play.py                  # 스토어 그림과 링크 미리보기
```

단색 테마 아이콘과 상태 표시줄 알림 아이콘은 같은 동전을 작게도 읽히게 손으로 따로 그린 벡터(`android/app/src/main/res/drawable/ic_launcher_monochrome.xml`, `ic_stat_doran.xml`)입니다.

## 글꼴

[Pretendard](https://github.com/orioncactus/pretendard) 가변 글꼴(SIL Open Font License 1.1, `design/fonts/OFL-Pretendard.txt`)에서 `design/make_font.py`로 글자를 줄인 것. 고친 글꼴이라 이름은 'Doongji Sans'입니다.

## 지난 그림

`prompts/`의 나머지는 이름이 '도란'·'둥지'이던 때 아이콘의 기록입니다. 1.0.0의 달·가지·꽃·새 그림과 프롬프트는 v1.0.0 태그에 있습니다.
