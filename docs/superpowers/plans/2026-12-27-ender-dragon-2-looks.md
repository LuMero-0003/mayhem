# 엔더 드래곤 2단계: 모습과 엔드 섬

**목표:** 임시 모델과 임시 맵을 사용자가 고른 시안으로 바꾼다. 드래곤 = `design/models/ender_dragon/concepts/a.png`(흑요석 군주), 맵 = `design/arenas/end_isle/concepts/c.png`(용의 제단).
**설계:** `docs/superpowers/specs/2026-12-27-ender-dragon-boss-design.md` 3·10·11절. 스킬의 수치와 판정 범위는 바꾸지 않는다.

## 정한 것

- 시안 C의 바닥 문양에서 보라색을 뺀다. 용의 숨결 장판과 헷갈리지 않게 방해석·응회암·엔드 돌 벽돌만 쓴다.
- 맵 크기(반지름 60)와 기둥 12개·진지 4곳·상자 8개의 자리는 그대로 두고, 섬 밖 풍경을 놓을 수 있게 구역만 넓힌다.
- 보스 카메라는 남쪽 위에 있으므로 남쪽 섬 밖에는 바닥보다 높은 것을 두지 않는다. 갈비뼈는 동서, 제단은 북쪽.
- 하늘은 맵 정의의 `biome`으로 정한다. 파성거인 맵의 하늘은 그대로다.

## 할 일

- [x] 맵: `gen_boss_arenas.py`의 `end_isle`, 바이옴 `mayhem:end_isle`, `ArenaDefinition.biome`, 지우는 범위.
  테스트 `endIsleHasItsOwnSky`(어두운 바이옴, 보라색 없는 바닥, 남쪽이 트임), `endIsleLayoutIsValid`.
- [x] 모델: `tools/gen_ender_dragon.py` → `EnderDragonGeometry`, 텍스처 6장. 파성거인 모델과 같이 쓰는 `RigModel`.
- [x] 뼈대: `DragonRig`의 관절·판정 상자·자세를 새 모양에 맞춘다(턱·정강이 관절 추가).
  테스트 `RaidClientGameTest`(모든 보스의 관절이 모양과 일치), `dragonHeadIsInReach` 등 기존 드래곤 테스트 전부.
- [x] 게임 화면으로 확인: 대기·할퀴기·포효·들숨·비행·봉인, 1·2페이즈, 보스와 토벌대 시점(날갯짓·돌격·추락 자세는 따로 찍어 보지 않음).
