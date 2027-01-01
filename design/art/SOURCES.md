# 그림·글꼴 출처

그림은 모두 Codex CLI(`codex exec`, 이미지 생성 도구)로 만들었습니다. 글자는 그림에 넣지 않습니다.
원본은 `source-1.0/`(1.0.0, 2027-01-01), 프롬프트는 `prompts/1.0/`. 자홍 바탕으로 그려 `design/scene/key.py`가 바탕을 걷어 냅니다.

| 원본 | 프롬프트 | 쓰는 곳 |
|---|---|---|
| ring | ring1.txt | 홈의 가지 고리와 둥지 |
| moon | moon.txt | 달 |
| flower-01 ~ 12 | flower-01.txt ~ flower-12.txt | 달마다 다른 꽃·봉오리·잎(동백 매화 개나리 벚꽃 라일락 산수국 무궁화 능소화 배롱나무 단풍 은행 호랑가시) |
| birds-a · birds-b | birds-a2.txt · birds-b2.txt | 식구의 새 여섯(큰유리새 양진이 동박새 오목눈이 꾀꼬리 동고비) |
| gold | gold.txt | 알, 금빛 열매, 가운데 단추 |
| wood-slice | wood-slice.txt | 통계의 나이테 |
| categories-a · b | cat-a.txt · cat-b.txt | 카테고리·자산 그림 32종 |
| icon-nest | icon-nest.txt | 런처 아이콘(0.1.15에서 사용자가 고른 '둥지의 금빛 알 하나'를 이어 감) |
| ill-family · ill-empty · ill-capture | 같은 이름 | 가족 연결·빈 화면·자동 기록 |

`prompts/1.0/key1.txt`는 전체 분위기를 먼저 잡은 기준 그림의 프롬프트입니다(앱에는 쓰지 않음).

## 굽는 차례

```bash
python design/scene/bake.py     # 장면 그림: android drawable-nodpi/scene_*.webp, web/src/scene/art/
python design/make_art.py       # 카테고리·빈 화면·아이콘 (android, docs, web/public)
python design/make_docs.py <장면 폴더> <캡처 폴더>   # 소개 페이지 그림
python design/make_play.py      # 스토어 그림과 링크 미리보기
```

단색 테마 아이콘과 상태 표시줄 알림 아이콘은 그림이 아니라 손으로 그린 벡터(`android/app/src/main/res/drawable/ic_launcher_monochrome.xml`, `ic_stat_doran.xml`)입니다.

## 글꼴

[Pretendard](https://github.com/orioncactus/pretendard) 가변 글꼴(SIL Open Font License 1.1, `design/fonts/OFL-Pretendard.txt`)에서 `design/make_font.py`로 글자를 줄인 것. 고친 글꼴이라 이름은 'Doongji Sans'입니다.

## 0.x의 그림

`source/`와 `prompts/`의 나머지는 0.3.25까지 쓴 그림(2026-11-17, 아이콘 2026-11-20)입니다. 지금 앱은 쓰지 않고 기록으로 둡니다.
