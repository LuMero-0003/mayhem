# 보스전 1차 구현 계획: 처음부터 끝까지 한 판

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 파성거인 1종과 협곡 투기장 1개로, 보스 선택부터 결과 화면까지 보스전 한 판을 할 수 있게 한다.

**Architecture:** 보스전은 야생·배틀로얄과 나란한 세 번째 모드다. 서버 패키지 `com.mayhem.raid`가 단계·승패·예고·보스 스킬을 모두 판정하고, 클라이언트 `com.mayhem.client.raid`는 탑뷰 카메라·입력 전송·예고와 모델 그리기만 한다. 전투맵은 구조물 파일로 저장해 빈 차원 `mayhem:boss_arena`에 매 판 새로 놓는다.

**Tech Stack:** Java 25, Minecraft 26.4, Fabric Loader 0.20.1, Fabric API 0.169.3+26.4, MixinExtras, Fabric GameTest, Python(맵 생성), Codex(모델·아이콘·효과음)

**Spec:** `docs/superpowers/specs/2026-12-25-boss-raid-design.md`

**범위 밖(2차 계획):** 장송군주·묘지 성당, 성좌술사·천문대. 1차를 실제로 플레이해 본 뒤 바뀐 규칙에 맞춰 쓴다. 그때까지 보스 선택 창에는 파성거인 1장만 나온다.

## Global Constraints

- 작업 브랜치 `boss-raid`. 각 작업 끝의 커밋은 이 브랜치에만 한다. `main` 병합·푸시·릴리스는 사용자가 요청할 때만.
- 커밋 메시지 끝: `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`
- 26.4 클래스·메서드는 javap로 확인한 뒤 쓴다. `src/main`에서 클라이언트 클래스를 import하지 않는다.
- 서버 static 컬렉션은 `ServerMemory.map()/set()/list()`. 플레이어 첨부는 모드 초기화 때 등록한다.
- 클라이언트는 의도만 보낸다. 조준 지점은 유한한 수인지, 사거리 안인지 서버가 확인한다.
- 야생과 배틀로얄의 동작은 바뀌지 않는다. 기존 서버 GameTest 312개가 계속 통과해야 한다.
- 증강 풀: 배틀로얄 321개 − 제외 68개 = **253개**(대기만성은 나중에 추가로 뺌).
- 시간: 보스 선택 30초, 봉인 5분, 결전 15분, 붕괴 최대 3분. 토벌대 목숨 2, 부활 대기 15초, 시작 선택권 7.
- 예고: 기본 공격 0.45초(9 tick), 액티브 0.8~1.5초(16~30 tick).
- 모든 문구는 ko/en 둘 다. 새 소리는 바닐라 이벤트를 먼저 쓰고, 전용 효과음은 Codex 후보를 사용자가 고른 뒤에만 넣는다.
- 서버 GameTest와 클라이언트 GameTest를 동시에 실행하지 않는다.

검증 명령(이하 "컴파일", "서버 테스트", "클라이언트 테스트"):

```powershell
$env:JAVA_HOME="$HOME\.jdks\openjdk-26.0.2"; cd mod
.\gradlew.bat compileJava compileClientJava compileGametestJava   # 종료 코드 0
.\gradlew.bat runGameTest                                         # "All N required tests passed"
.\gradlew.bat runClientGameTest                                   # 종료 코드 0
```

## Review Focus

1. **보스가 고르는 중·봉인 중·결전 중에 접속을 끊거나 서버가 꺼짐** → 판이 멈춘 채 남지 않고, 전원이 원래 월드로 돌아오며 탑뷰·모델·체력 한도 효과가 남지 않는다. (Task 5)
2. **조작된 입력**(NaN, 매우 먼 지점, 보스가 아닌 사람이 보낸 입력, 쿨다운 무시 연타) → 조용히 무시하고 상태가 바뀌지 않는다. (Task 9)
3. **8명이 같은 순간에 때림** → 각자의 피해가 모두 들어가고, 한 사람의 연타는 예전처럼 무적 시간에 막힌다. (Task 7)
4. **보스전이 끝난 뒤 배틀로얄·야생을 바로 시작** → 보스 능력치·군중 제어 저항·증강 풀이 섞이지 않는다. (Task 6)
5. **예고 중 대상이 범위를 나가거나 보스가 기절·사망** → 맞지 않고, 예고 표시가 화면에 남지 않는다. (Task 8)

---

### Task 1: 기술 시험 (통과하지 못하면 설계로 돌아간다)

**Files:**
- Create: `mod/src/main/resources/data/mayhem/dimension/boss_arena.json`, `.../dimension_type/boss_arena.json`
- Create: `mod/src/main/java/com/mayhem/raid/RaidDimension.java`
- Create: `mod/src/main/java/com/mayhem/mixin/RangedAttributeAccessor.java`(등록: `mayhem.mixins.json`)
- Test: `mod/src/gametest/java/com/mayhem/test/RaidGameTests.java`(gametest `fabric.mod.json`에 등록)

**Interfaces:**
- Produces: `RaidDimension.KEY: ResourceKey<Level>`, `RaidDimension.level(MinecraftServer): ServerLevel`, `RaidDimension.register()`(최대 체력 한도를 양쪽에서 100,000으로 올림. `Mayhem.onInitialize`에서 호출)

차원: 바닐라 `the_void` 평지 설정과 같은 빈 세계, 바이옴 `minecraft:the_void`, 고정 시각 정오, 하늘빛 있음, 높이 0~256, 자연 스폰 없음.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void arenaDimensionExists(GameTestHelper h) {
	ServerLevel arena = RaidDimension.level(h.getLevel().getServer());
	check(h, arena != null, "dimension registered");
	check(h, arena.getBlockState(new BlockPos(0, 64, 0)).isAir(), "empty world");
	h.succeed();
}
@GameTest public void maxHealthCapRaised(GameTestHelper h) {
	ServerPlayer p = player(h);
	p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(3100);
	check(h, p.getMaxHealth() == 3100F, "above the vanilla 1024 cap, got " + p.getMaxHealth());
	h.succeed();
}
```

- [ ] **Step 2: 실패 확인.** Run: 서버 테스트. Expected: 컴파일 실패(`RaidDimension` 없음)
- [ ] **Step 3: 차원 JSON과 `RaidDimension`, 접근자 믹스인 구현.** `RangedAttribute.maxValue`는 `private final`이므로 `@Mutable @Accessor`.
- [ ] **Step 4: 통과 확인.** Run: 서버 테스트. Expected: `All 314 required tests passed`. GameTest 서버에 모드 차원이 없으면 이 테스트를 `RaidClientGameTest`(싱글플레이 월드)로 옮기고 이유를 주석에 적는다.
- [ ] **Step 5: 기존 월드 확인.** 이전 버전으로 만든 `mod/run` 월드를 복사해 `runServer`로 연 뒤 콘솔에서 `execute in mayhem:boss_arena run seed`. Expected: 차원 오류가 나지 않음. 원본 월드는 건드리지 않는다.
- [ ] **Step 6: 배치 속도 측정.** 임시 코드로 96×40×96 돌 구조물(48칸 이하 조각)을 놓고 걸린 시간을 기록한다. Expected: 한 tick 최대 50ms 이하가 되는 조각 크기를 찾아 Task 4에 적는다.
- [ ] **Step 7: 커밋** `Boss raid: void arena dimension, raised max health cap`

### Task 2: 세 번째 모드와 규칙 분리

**Files:**
- Create: `mod/src/main/java/com/mayhem/raid/RaidTeams.java`
- Modify: `mod/src/main/java/com/mayhem/game/GameState.java`, `game/BrTeams.java`, `game/ClearService.java`, `command/MayhemCommand.java`, `game/Presets.java`
- Modify: 아래 표의 파일
- Test: `RaidGameTests.java`

**Interfaces:**
- Produces:
  - `GameState.bossRaid(): boolean`, `GameState.setBossRaid(boolean): boolean`(대기실에서만, 켜면 배틀로얄을 끔. `setBattleRoyale(true)`는 보스전을 끔)
  - `GameState.duelRules(): boolean` = `battleRoyale() || bossRaid()`: 플레이어끼리 싸우는 모드의 증강 수치·전용 증강
  - `RaidTeams.isBoss(MinecraftServer, UUID): boolean`, `RaidTeams.hunters(MinecraftServer, UUID a, UUID b): boolean`(Task 5 전까지 보스 없음 = 전원 토벌대)

`GameState.CODEC`은 지금 필드가 15개이고 한 묶음의 한도는 16개다. 여기에는 `boss_raid` 하나만 넣고, 보스전 설정과 진행 상태는 Task 5의 별도 저장 데이터에 둔다.

`battleRoyale()`을 `duelRules()`로 바꿀 곳:

| 파일 | 이유 |
|---|---|
| `AugmentService` 505·632·713·770·826·854·902·912·995, `SkillService` 163, `ScaledEffects` 57, `UnlockCondition` 104, `EmeraldUnlocks` 125, `ModAdvancements` 65 | 증강·효과·시너지의 모드 판정 |
| `Archery` 392·436, `BloodArts` 75, `Fighter` 172, `Phoenix` 133, `Minions` 239, `Races` 134, `Scout` 106, `Musician` 184, `Cleric` 70, `GoldenCrownItem` 86 | 플레이어 상대 수치 또는 아군 판정 |
| `AugmentNetworking` 76·134 | 클라이언트가 배틀로얄 추가 효과 문구를 보이게 |

나머지(자기장, 미니맵, 목숨, 결과, 위치 공개, 현상금, 도끼 줍기 해제, 스폰 보호)는 그대로 둔다. `MonsterDraft` 82는 보스전에서도 꺼지게 한다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void raidModeIsSeparate(GameTestHelper h) {
	GameState s = GameState.get(server(h)); s.reset();
	s.setBattleRoyale(true); s.setBossRaid(true);
	check(h, s.bossRaid() && !s.battleRoyale() && s.duelRules(), "raid replaces battle royale");
	s.setBattleRoyale(true);
	check(h, !s.bossRaid() && s.battleRoyale(), "and back");
	s.setBattleRoyale(false);
	check(h, !s.duelRules(), "survival has no duel rules");
	h.succeed();
}
@GameTest public void huntersCannotHurtEachOther(GameTestHelper h) // 보스전 RUNNING, 토벌대 둘
	// Targets.canHit(a, b) == false, BrTeams.teammates(a, b) == true
@GameTest public void raidEndsPlay(GameTestHelper h) // state.end() 뒤 isPlaying() == false, allowsSkills() == false
```

- [ ] **Step 2: 실패 확인.** Expected: `setBossRaid` 없음으로 컴파일 실패
- [ ] **Step 3: 구현.** `isPlaying()`의 `!battleRoyale`을 `!duelRules()`로. `ClearService`의 두 PVP 판정에 보스전 분기(보스↔토벌대만 허용, 봉인 중은 모두 금지).
- [ ] **Step 4: 통과 확인.** 서버 테스트 전체. Expected: 기존 테스트 포함 모두 통과
- [ ] **Step 5: 커밋** `Boss raid: separate mode, duel rules shared with battle royale`

### Task 3: 보스전 증강 풀

**Files:**
- Modify: `augment/AugmentDefinition.java`, `augment/SynergyDefinition.java`, `augment/AugmentService.java`
- Modify: 스펙 4.2의 증강 JSON 67개, 스펙 4.3의 시너지 JSON
- Modify: `design/augment-editor.html`(체크박스 "보스전 제외"), `design/augments.json`
- Test: `RaidGameTests.java`

**Interfaces:**
- Consumes: `GameState.bossRaid()`
- Produces: `AugmentDefinition.bossRaid(): boolean`(JSON `boss_raid`, 기본 true), `SynergyDefinition.Level.bossRaid(): boolean`(같은 규칙)

`drawable`·`acquirablePool`·`graveyardPool`·`tagCounts` 뒤 단계 판정에서 거른다. 닿을 수 없는 시너지 단계는 서버가 현황을 보낼 때 뺀다(풀 안의 그 태그 증강 수 < 단계 개수).

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void raidPoolHas254Augments(GameTestHelper h) {
	// 배틀로얄에서 허용되는 증강(no_augment 제외) 321개, 그중 bossRaid() 254개
	check(h, br == 321 && raid == 254, "br " + br + ", raid " + raid);
	h.succeed();
}
@GameTest public void excludedNeverDrawnInRaid(GameTestHelper h)
	// 보스전에서 forceOffer 300번·grantRandom 100번: sans, ore_god, zone_walker 등 제외 id가 한 번도 나오지 않음
@GameTest public void merchantSynergyHiddenInRaid(GameTestHelper h)
	// rosterEntry의 시너지에 merchant·miner·wanderer 없음, warrior 있음
```

- [ ] **Step 2: 실패 확인.** Expected: `bossRaid` 없음으로 컴파일 실패
- [ ] **Step 3: 구현.** JSON 67개는 스펙 목록을 읽는 일회성 스크립트로 고친다. `AugmentDefinition` 코덱은 14 → 15 필드.
- [ ] **Step 4: 통과 확인.** 서버 테스트. 편집기는 브라우저에서 열어 체크 → 저장 → 다시 열었을 때 유지되는지 확인
- [ ] **Step 5: 효과가 없어지는 증강 훑기.** 증강 레벨·경험치에 기대는 증강(`late_bloomer` 등)을 뽑아 사용자에게 추가 제외 여부를 묻는다. 답이 254를 바꾸면 테스트와 스펙의 숫자를 함께 고친다.
- [ ] **Step 6: 커밋** `Boss raid: augment pool of 254`

### Task 4: 전투맵 파일, 배치, 삭제

**Files:**
- Create: `mod/tools/gen_boss_arenas.py` → `mod/src/main/resources/data/mayhem/structure/boss_arena/canyon/<x>_<y>_<z>.nbt`
- Create: `mod/src/main/resources/data/mayhem/mayhem/boss_arena/canyon.json`
- Create: `raid/ArenaDefinition.java`, `raid/Arena.java`
- Modify: `command/MayhemCommand.java`(개발 환경 전용 `/mayhem arena load|save|clear <id>`)
- Test: `RaidGameTests.java`

**Interfaces:**
- Consumes: `RaidDimension.level`
- Produces:
  - `ArenaDefinition(Vec3i size, BlockPos boss, List<BlockPos> camps, List<BlockPos> chests, List<BlockPos> pillars, int buildHeight)`: 좌표는 맵 모서리 기준
  - `Arena.place(MinecraftServer, Identifier, int slot, Consumer<Boolean> done)`: 여러 tick에 나눠 놓고 성공 여부를 알림
  - `Arena.clear(MinecraftServer, int slot)`, `Arena.origin(int slot): BlockPos`(x = slot × 1024, y = 64, z = 0)
  - `Arena.isProtected(BlockPos): boolean`(맵 블록이면 true, 토벌대가 놓은 블록이면 false)

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest(maxTicks = 400) public void arenaPlacesAndClears(GameTestHelper h)
	// place(canyon, slot 7) 뒤: 보스 자리 아래가 단단한 블록, 보스 자리 위 12칸이 공기, 상자 8개, 진지 4개, 기둥 6개
	// clear 뒤 같은 영역이 모두 공기
@GameTest public void arenaBlocksAreProtected(GameTestHelper h)
	// 맵 블록은 파괴 거부, 토벌자가 놓은 돌은 파괴 가능, buildHeight(30) 위에는 설치 거부
@GameTest public void canyonLayoutIsValid(GameTestHelper h)
	// 보스와 각 진지 거리 ≥ 28, 바닥 위에 지붕 없음(보스 자리·진지·통로 표본 위 40칸이 공기)
```

- [ ] **Step 2: 실패 확인**
- [ ] **Step 3: 생성 스크립트와 배치 구현.** 지름 96, 기둥 6개(지름 5, 높이 9), 가운데 깊이 2의 구덩이, 무너진 관중석이 가장자리 벽. 돌·석회암·이끼 계열. 설치 기록은 메모리 집합(판이 끝나면 비움). 실패하면 `done(false)`.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: 사용자 확인.** 개발 클라이언트에서 위에서 본 화면과 진지 높이 화면을 찍어 보여 주고, 확정 전에는 Task 10으로 넘어가지 않는다(Task 5~9는 진행 가능).
- [ ] **Step 6: 커밋** `Boss raid: canyon arena files, placement and cleanup`

### Task 5: 판의 단계와 승패

**Files:**
- Create: `raid/RaidPhase.java`, `raid/RaidSettings.java`, `raid/RaidState.java`, `raid/BossRaid.java`, `raid/BossDefinition.java`, `raid/BossRegistry.java`
- Create: `mod/src/main/resources/data/mayhem/mayhem/boss/siege_giant.json`
- Modify: `raid/RaidTeams.java`, `command/MayhemCommand.java`(`doStartGame`·`resetGame`), `Mayhem.java`
- Test: `RaidGameTests.java`

**Interfaces:**
- Consumes: `Arena.*`, `GameState.bossRaid()`
- Produces:
  - `RaidPhase { NONE, PICK, BUILD, SEAL, FIGHT, COLLAPSE }`
  - `RaidSettings(int pickSeconds, int sealSeconds, int fightSeconds, int collapseSeconds, int lives, int respawnSeconds, int startTokens, int startFragments, int healthPercent, int damagePercent)`, `DEFAULT = (30, 300, 900, 180, 2, 15, 7, 5, 100, 100)`
  - `RaidState.get(server)`: SavedData `mayhem:boss_raid`. `phase()`, `bossId(): Optional<UUID>`, `boss(): Optional<Identifier>`, `lives(UUID)`, `slot()`, `phaseTicks()`
  - `BossRaid.start(server, @Nullable UUID chosenBoss)`, `pickBoss(ServerPlayer, Identifier): boolean`, `ready(ServerPlayer)`, `onUnseal(server)`, `finish(server, boolean huntersWin)`, `abort(server, Component reason)`
  - `BossDefinition(Identifier arena, float scale, float speed, float damageTaken, String basic, int basicInterval, List<Active> actives)`, `Active(String skill, int cooldown)`는 정확히 3개
  - `BossRegistry.get(server, id): Optional<BossDefinition>`(재로드 레지스트리, `AugmentRegistry`와 같은 방식)
  - `RaidTeams.boss(server): Optional<ServerPlayer>`, `RaidTeams.hunterCount(server): int`

시작 순서는 `PlayerReset` → `BossRaid.start`. 시작 효과(`StartEffects`)와 배틀로얄 시작은 보스전에서 건너뛴다. 부활은 `AFTER_RESPAWN`의 `Mayhem.AFTER_COPY` 단계, 대기는 `SpectatorHold`를 쓴다.

- [ ] **Step 1: 실패하는 테스트 작성** (시간은 `RaidSettings`를 작게 넣어 줄인다)

```java
@GameTest public void needsTwoPlayers(GameTestHelper h)          // 1명이면 시작 거부, phase NONE
@GameTest public void pickTimeoutChoosesBoss(GameTestHelper h)    // 시간 초과 → boss() 채워지고 BUILD
@GameTest public void allReadyEndsSealEarly(GameTestHelper h)     // 마지막 토벌자 ready → FIGHT, 보스의 ready는 무시
@GameTest public void bossDeathWinsForHunters(GameTestHelper h)   // winners = 토벌대 전원, ENDED
@GameTest public void lastLifeLostWinsForBoss(GameTestHelper h)   // 목숨 2 × 2명 소진 → winners = 보스
@GameTest public void simultaneousDeathWinsForHunters(GameTestHelper h)
@GameTest public void bossLeavingEndsRaid(GameTestHelper h)       // 60초 뒤 토벌대 승리, 그 전에 돌아오면 계속
@GameTest public void savedRaidIsAbortedOnRestart(GameTestHelper h) // FIGHT로 저장된 상태를 서버 시작 처리에 넣으면 NONE + 대기실, 접속자는 오버월드
```

- [ ] **Step 2: 실패 확인**
- [ ] **Step 3: 구현.** 1초마다 단계 판정. 승패는 그 tick의 사망 처리가 끝난 뒤 한 번만 계산한다(동시 사망 = 토벌대 승리). 붕괴 단계는 바깥 고리부터 바닥을 지우고, 시간이 끝나면 토벌대에게 1초마다 2씩 늘어나는 피해.
- [ ] **Step 4: 통과 확인.** 서버 테스트 전체
- [ ] **Step 5: 데디케이티드 서버 기동 확인.** `runServer`. Expected: `Done`까지 오류 없음
- [ ] **Step 6: 커밋** `Boss raid: phases, lives, win conditions`

### Task 6: 보스의 몸과 인원 보정

**Files:**
- Create: `raid/RaidScaling.java`, `raid/BossBody.java`
- Modify: `raid/BossRaid.java`(봉인 시작·해제·종료에서 `BossBody` 호출)
- Test: `RaidGameTests.java`

**Interfaces:**
- Consumes: `BossRaid.onUnseal`, `RaidTeams.hunterCount`, `BossDefinition`
- Produces:
  - `RaidScaling.row(int hunters): Row(float health, float reduction, float cooldownCut)`
  - `BossBody.apply(ServerPlayer, BossDefinition, Row)`, `BossBody.remove(ServerPlayer)`, 동기화 첨부 `BossBody.BOSS: AttachmentType<Identifier>`
  - `BossBody.stage(ServerPlayer): int`(0 기본, 1 = 66% 이하, 2 = 33% 이하. 회복해도 내려가지 않음)

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void scalingTable(GameTestHelper h) {
	check(h, RaidScaling.row(1).equals(new Row(400, 0F, 0F)), "1");
	check(h, RaidScaling.row(4).equals(new Row(1500, 0.14F, 0.15F)), "4");
	check(h, RaidScaling.row(8).equals(new Row(3100, 0.30F, 0.32F)), "8");
	check(h, RaidScaling.row(10).equals(new Row(3900, 0.30F, 0.35F)), "10 = 3100 + 2 x 400");
	h.succeed();
}
@GameTest public void bossBodyAppliesAndRemoves(GameTestHelper h) // 크기 3.2, 체력 1500, 인벤토리 비움 → remove 뒤 크기 1·체력 20
@GameTest public void stageDoesNotGoBack(GameTestHelper h)        // 60% → 1, 회복해 80% → 1, 30% → 2
@GameTest public void nextGameIsClean(GameTestHelper h)           // 보스전 종료 → 배틀로얄 시작: 최대 체력 20, 크기 1, 보스 첨부 없음
```

- [ ] **Step 2: 실패 확인**
- [ ] **Step 3: 구현.** 능력치는 transient 모디파이어. 단계가 오를 때마다 토벌자 전원에게 선택권 1.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: 커밋** `Boss raid: boss body, player count scaling`

### Task 7: 보스 보호 규칙

**Files:**
- Create: `raid/BossGuard.java`
- Modify: `mixin/LivingEntityDamageMixin.java`, `combat/Frost.java`, `combat/WaterPrison.java`, `combat/TimeWarp.java`, `skill/ExtraSkills.java`(중력장)
- Create: `mixin/LivingEntityEffectMixin.java`(상태 효과 추가 시점. 같은 역할의 기존 믹스인이 있으면 거기에 넣는다)
- Test: `RaidGameTests.java`

**Interfaces:**
- Consumes: `BossBody.BOSS`
- Produces:
  - `BossGuard.isBoss(Entity): boolean`
  - `BossGuard.enterHit(LivingEntity, DamageSource)` / `exitHit(LivingEntity)`: 맞는 동안 무적 시간을 때린 사람의 것으로 바꿔 끼움
  - `BossGuard.controlTicks(ServerPlayer boss, String kind, int ticks): int`: 70% 감소, 같은 종류는 끝난 뒤 160 tick 동안 0
  - `BossGuard.stun(ServerPlayer boss, int ticks)`: 저항을 무시하는 약점 기절. `BossGuard.stunned(ServerPlayer): boolean`

바꿔 끼울 필드는 `LivingEntity.damageCooldownTime`과 `lastHurt`(26.4). 공격자가 없는 피해는 `DamageCredit.attacker`로 주인을 찾고, 그래도 없으면 공용 칸을 쓴다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void eachAttackerHasOwnInvulnerability(GameTestHelper h)
	// 같은 tick에 토벌자 8명이 각각 10 피해(감소 0) → 80 감소. 한 명이 두 번 연속 10 → 10만 감소
@GameTest public void controlIsReducedThenImmune(GameTestHelper h)
	// 구속 100 tick → 30 tick. 끝난 뒤 100 tick에 다시 → 0. 161 tick에 → 30
@GameTest public void stunIgnoresResistance(GameTestHelper h)      // stun(60) → 60 tick 동안 stunned
@GameTest public void bossIsNotKnockedBack(GameTestHelper h)
@GameTest public void ratioDamageIsCapped(GameTestHelper h)        // 최대 체력 3100인 보스에게 출혈 한 번 ≤ 31
@GameTest public void sealedBossTakesNothing(GameTestHelper h)     // SEAL 중 피해·효과 0
```

- [ ] **Step 2: 실패 확인**
- [ ] **Step 3: 구현.** 시간정지는 10 tick 기절, 시간 감속은 이동 속도 −20%.
- [ ] **Step 4: 통과 확인.** 서버 테스트 전체(피해 경로를 건드리므로 치명타·쌍검·증강 피해 테스트를 특히 확인)
- [ ] **Step 5: 커밋** `Boss raid: per-attacker invulnerability, control resistance`

### Task 8: 예고 후 시전

**Files:**
- Create: `raid/Telegraph.java`, `raid/Telegraphs.java`, `network/TelegraphPayload.java`
- Create: `mod/src/client/java/com/mayhem/client/raid/TelegraphRenderer.java`
- Create: `mod/tools/gen_telegraph_textures.py` → `assets/mayhem/textures/fx/telegraph/*.png`
- Test: `RaidGameTests.java`

**Interfaces:**
- Produces:
  - `Telegraph(Shape shape, Vec3 at, float yaw, float length, float width, int ticks, Kind kind)`. `Shape { CIRCLE, RING, CONE, LINE }`, `Kind { DAMAGE, SPECIAL, TASK }`
  - `Telegraph.contains(Vec3 point): boolean`
  - `Telegraphs.cast(ServerPlayer caster, Telegraph t, Consumer<List<LivingEntity>> onHit): int id`
  - `Telegraphs.cancel(ServerPlayer caster)`(기절·사망·판 종료), `Telegraphs.casting(ServerPlayer): boolean`
  - `TelegraphPayload`(S2C): id, 모양, 위치, 방향, 크기, tick, 종류. tick 0이면 취소

뜻: 원은 `length` = 반지름. 고리는 `length` = 바깥, `width` = 안쪽 반지름. 부채꼴은 `width` = 전체 각도(도). 직선은 `width` = 폭이고 `at`에서 `yaw` 쪽으로 뻗는다. 높이 판정은 `at.y − 3` ~ `at.y + 6`.

```java
boolean contains(Vec3 p) {
	double dx = p.x - at.x, dz = p.z - at.z, dy = p.y - at.y;
	if (dy < -3 || dy > 6) return false;
	double rad = Math.toRadians(yaw), fx = -Math.sin(rad), fz = Math.cos(rad); // 마인크래프트 yaw 0 = +z
	double forward = dx * fx + dz * fz, side = dx * fz - dz * fx, dist = Math.hypot(dx, dz);
	return switch (shape) {
		case CIRCLE -> dist <= length;
		case RING -> dist <= length && dist >= width;
		case CONE -> dist <= length && forward >= dist * Math.cos(Math.toRadians(width / 2));
		case LINE -> forward >= 0 && forward <= length && Math.abs(side) <= width / 2;
	};
}
```

대상 판정은 발 위치에서 몸 너비 절반만큼 관대하게 한다(중심이 밖이어도 몸이 0.3칸 넘게 걸치면 맞음).

그리기: 범위 안 각 칸에서 가장 위의 단단한 면을 찾아(중심 높이 ±4) 그 면에 텍스처를 투영한다. UV는 모양의 로컬 좌표로 계산하고, 안쪽 채움은 같은 텍스처를 진행도만큼 줄여 겹친다. 면은 예고마다 한 번만 만든다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void telegraphShapes(GameTestHelper h) {
	Vec3 o = Vec3.ZERO;
	check(h, new Telegraph(CIRCLE, o, 0, 4, 0, 10, DAMAGE).contains(new Vec3(0, 0, 3.9)), "circle in");
	check(h, !new Telegraph(RING, o, 0, 6, 3, 10, DAMAGE).contains(new Vec3(2, 0, 0)), "ring hole");
	var cone = new Telegraph(CONE, o, 0, 5, 90, 10, DAMAGE);
	check(h, cone.contains(new Vec3(1, 0, 3)) && !cone.contains(new Vec3(3, 0, 1)) && !cone.contains(new Vec3(0, 0, -2)), "cone");
	var line = new Telegraph(LINE, o, -90, 16, 3, 10, DAMAGE); // -90 = +x
	check(h, line.contains(new Vec3(15, 0, 1.4)) && !line.contains(new Vec3(-1, 0, 0)), "line");
	h.succeed();
}
@GameTest public void hitsOnlyWhenFull(GameTestHelper h)     // 9 tick 예고: 8 tick엔 피해 0, 10 tick엔 피해
@GameTest public void leavingAvoidsTheHit(GameTestHelper h)  // 5 tick에 밖으로 이동 → 피해 0
@GameTest public void deathOrStunCancels(GameTestHelper h)   // 예고 중 stun → onHit 불리지 않음, casting false
@GameTest public void aimIsLocked(GameTestHelper h)          // 예고 중 보스 이동·회전 → 위치·방향 그대로, 이동 속도 절반
```

- [ ] **Step 2: 실패 확인**
- [ ] **Step 3: 서버 구현 후 통과 확인**
- [ ] **Step 4: 클라이언트 그리기.** 개발 환경 전용 `/mayhem telegraph <shape>`로 평지·계단·낮/밤 화면을 찍는다. Expected: 계단 위에서도 끊기지 않고, 테두리가 채워지는 순간과 타격이 같음
- [ ] **Step 5: 커밋** `Boss raid: ground telegraphs before every boss attack`

### Task 9: 탑뷰와 보스 입력

**Files:**
- Create: `client/raid/TopView.java`, `network/BossInputPayload.java`, `network/BossSkillPayload.java`, `raid/BossInput.java`
- Create(클라이언트 믹스인, `mayhem.client.mixins.json`에 등록): `CameraTopViewMixin`, `MouseHandlerTopViewMixin`, `KeyboardInputTopViewMixin`
- Test: `RaidGameTests.java`, `mod/src/gametest/java/com/mayhem/test/RaidClientGameTest.java`

**Interfaces:**
- Consumes: `BossBody.BOSS`, `Telegraphs`, `BossDefinition`
- Produces:
  - `BossInputPayload(double x, double y, double z, boolean attacking)`(C2S, 최대 2 tick마다), `BossSkillPayload(int slot, double x, double y, double z)`(C2S)
  - `BossInput.aim(ServerPlayer boss, double range): Vec3`(사거리로 줄인 지점), `BossInput.tick(server)`
  - `BossSkills.register(String id, BossSkill)`, `interface BossSkill { boolean cast(ServerPlayer boss, Vec3 aim, int stage); }`(시전 못 하면 false = 쿨다운 없음)
  - `TopView.active(): boolean`(내 플레이어에 `BOSS` 첨부가 있고 화면이 열려 있지 않음)

카메라: 월드 기준 방향 고정(yaw 180, pitch 60), 높이 14~26(기본 20), 벽에 막혀 당겨지지 않음.
커서 지점: 화면 좌표를 카메라의 역투영 행렬로 광선으로 바꿔, 전투맵 블록과 만나는 곳. 만나지 않으면 보스 발 높이 평면.
이동: 화면 기준 입력 벡터를 보스가 보는 방향만큼 돌려 `KeyboardInput`의 이동 벡터에 넣는다.
커서는 `grabMouse`를 막아 풀어 두고, `onButton`은 게임으로 넘기지 않고 `attacking`으로만 쓴다.

- [ ] **Step 1: 실패하는 서버 테스트 작성**

```java
@GameTest public void badInputIsIgnored(GameTestHelper h)   // NaN·무한대·비보스·slot 3 → 상태 변화 없음, 예외 없음
@GameTest public void farAimIsClamped(GameTestHelper h)     // 1000칸 밖 → 보스에서 range 거리의 같은 방향
@GameTest public void cooldownIsServerSide(GameTestHelper h) // 같은 slot 두 번 → 한 번만 시전
@GameTest public void bossCannotUseVanillaActions(GameTestHelper h) // 공격·채굴·설치·아이템 사용 모두 거부
@GameTest public void heldAttackRespectsInterval(GameTestHelper h)  // 60 tick 누름, 간격 22 → 3번
```

- [ ] **Step 2: 실패 확인 → 서버 구현 → 통과 확인**
- [ ] **Step 3: 클라이언트 테스트 작성.** 싱글플레이에서 첨부를 붙이면 `TopView.active()`·커서 풀림·카메라 높이 확인, 채팅을 열면 `attacking` 전송이 멈춤, 첨부를 떼면 1인칭·커서 잡힘으로 복귀
- [ ] **Step 4: 카메라·입력 구현 후 클라이언트 테스트 통과**
- [ ] **Step 5: 커밋** `Boss raid: top-down camera and boss input`

### Task 10: 파성거인 스킬

**Files:**
- Create: `raid/boss/SiegeGiant.java`
- Modify: `raid/BossSkills.java`(등록), `skill/ModSounds.java`·`sounds.json`(바닐라 이벤트), 언어 파일
- Test: `RaidGameTests.java`

**Interfaces:**
- Consumes: `Telegraphs.cast`, `BossSkills.register`, `BossGuard.stun`, `Arena.isProtected`, `BossBody.stage`
- Produces: 스킬 id `giant_fist`, `giant_charge`, `giant_upheaval`, `giant_boulder`

| 스킬 | 예고 | 효과 |
|---|---|---|
| `giant_fist` | 부채꼴 5칸 100°, 9 tick. 세 번째는 원 4칸, 12 tick | 근접 피해 9 / 13. 단계 2: 맞는 순간 고리 3~6칸에 피해 4 추가 |
| `giant_charge` | 직선 18×4칸, 18 tick | 돌진하며 피해 14, 놓은 블록 파괴. 단계 1부터: 끝난 뒤 2초 안에 한 번 더 쓸 수 있음 |
| `giant_upheaval` | 직선 16×3칸, 16 tick | 앞에서부터 차례로 피해 10 + 띄우기. 돌벽 6초 |
| `giant_boulder` | 원 5칸, 28 tick, 사거리 26 | 피해 16 |

고유 능력: 놓은 블록 10개를 부술 때마다 바위 갑옷 1겹(최대 5), 피해 한 번당 한 겹이 그 피해를 50% 줄인다.
약점: 돌진 중 `ArenaDefinition.pillars`의 기둥에 닿으면 `stun(60)` + 갑옷 0겹.
피해는 관리자 배율(`damagePercent`)을 곱하고, 근접으로 처리해 방패로 막힌다. 낙석은 투사체로 처리한다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void fistThirdHitIsSlam(GameTestHelper h)          // 피해 9, 9, 13. 세 번째는 등 뒤 3칸도 맞음
@GameTest public void chargeBreaksOnlyPlacedBlocks(GameTestHelper h)
@GameTest public void chargeIntoPillarStuns(GameTestHelper h)       // 60 tick 기절, 갑옷 5 → 0
@GameTest public void placedWallDoesNotStun(GameTestHelper h)       // 놓은 벽은 뚫고 지나감
@GameTest public void rockArmorHalvesOneHit(GameTestHelper h)       // 10개 파괴 → 1겹, 다음 20 피해 → 10, 그다음 20 → 20
@GameTest public void upheavalWallsDisappear(GameTestHelper h)      // 6초 뒤 원래 블록으로
@GameTest public void shieldBlocksFist(GameTestHelper h)
```

- [ ] **Step 2: 실패 확인 → 구현 → 통과 확인**
- [ ] **Step 3: 커밋** `Boss raid: Siege Giant kit`

### Task 11: 파성거인 모델

**Files:**
- Create: `design/models/siege_giant/`(시안, 원본, UV 배치)
- Create: `client/raid/BossRenderers.java`, `client/raid/SiegeGiantModel.java`, `client/raid/SiegeGiantAnimations.java`, `client/mixin/EntityRenderDispatcherBossMixin.java`
- Create: `assets/mayhem/textures/entity/boss/siege_giant.png`, `siege_giant_glow.png`(단계별 `_1`, `_2`)
- Modify: `raid/BossBody.java`(동기화 첨부 `ACTION`: 동작 id + 시작 시각, 케르베로스의 `ACTION`과 같은 방식)

**Interfaces:**
- Consumes: `BossBody.BOSS`, `BossBody.stage`, 예고 tick
- Produces: `BossRenderers.register(Identifier boss, EntityRendererProvider<...>)`: 2차 보스도 여기에 등록

플레이어 렌더러는 상태 종류로 다시 찾으므로 두 곳을 모두 바꾼다: `getRenderer(엔티티)`는 `BOSS` 첨부가 있으면 보스 렌더러, `getRenderer(상태)`는 `BossRenderState`이면 보스 렌더러.
크기 속성 3.2배가 이미 곱해지므로, 모델은 플레이어 높이(32픽셀) 안에서 만든 뒤 3.2배로 그리지 않고 **실제 크기로 만들고 1/3.2로 되돌린다**(픽셀 굵기를 블록과 맞추기 위해).

- [ ] **Step 1: Codex 시안 3장.** 스펙 6.4의 파성거인 설명을 넣고 "특정 게임·모드의 캐릭터를 따라 그리지 않는다"를 적는다. 앞·옆·위에서 본 그림을 한 장에. 사용자가 고를 때까지 다음 단계로 가지 않는다.
- [ ] **Step 2: 고른 시안으로 블록 모델·텍스처·빛 층 제작.** 텍스처 256×256 이하, 부위: 몸통, 성문, 핵, 머리, 왼어깨 성탑(위·아래), 왼팔 2마디, 오른팔 공성추, 다리 2개씩.
  페이즈마다 부위와 텍스처를 바꾼다(고른 시안의 `<a|b|c>_phases.png` 그대로): 2 = 성탑 윗부분 떨어짐·창살 휨·속돌, 3 = 성문 뜯김·핵 노출·떠다니는 돌조각·온몸의 금. 단계는 모든 클라이언트에 동기화하고 바뀔 때 포효와 파편을 낸다.
- [ ] **Step 3: 렌더러와 애니메이션.** `idle walk fist slam charge upheaval boulder roar stun death sealed`. 공격 동작의 타격 시점 = 예고 tick 끝.
- [ ] **Step 4: 클라이언트 테스트.** 첨부가 있으면 보스 모델, 떼면 플레이어 모델. 다른 플레이어 화면과 본인 탑뷰 모두 확인. 이름표·갑옷·손에 든 아이템은 그리지 않음
- [ ] **Step 5: 화면 확인.** 앞·위·밤·단계 0/1/2를 찍어 사용자에게 보여 준다.
- [ ] **Step 6: 커밋** `Boss raid: Siege Giant model and animations`

### Task 12: 화면, 관리자 메뉴, 결과

**Files:**
- Create: `client/raid/RaidHud.java`, `client/screen/BossPickScreen.java`, `network/RaidStatePayload.java`, `network/BossPickPayload.java`
- Modify: `client/screen/AdminScreen.java`, `network/AdminNetworking.java`·`AdminSettings`, `game/Presets.java`, `game/GameResults.java`, `network/GameResultPayload.java`, `game/GameHistory.java`, `client/screen/GameResultScreen.java`
- Test: `RaidGameTests.java`, `RaidClientGameTest.java`

**Interfaces:**
- Consumes: `RaidState`, `RaidSettings`, `BossRaid.pickBoss`·`ready`
- Produces: `RaidStatePayload`(S2C, 바뀐 때만: 단계, 남은 초, 보스 이름·체력·최대 체력·단계·갑옷, 쿨다운 3개, 토벌대 목숨, 준비 인원)

- 전원: 화면 위 보스 체력바(66%·33% 눈금)와 남은 시간. 봉인 중에는 준비 인원과 "준비 완료" 키.
- 보스: 바닐라 하트·허기·단축바·액티브 칸을 숨기고 큰 체력바와 스킬 칸 3개. 봉인 중에는 스킬 설명.
- 관리자: 게임 설정 탭의 모드 버튼(야생 → 배틀로얄 → 보스전), 보스전 탭에 `RaidSettings` 10개와 보스 지정("무작위" 포함), 기본템.
- 결과: 보스 피해량 순위. `GameResultPayload` 형식이 바뀌므로 `GameHistory.FORMAT`을 1 올린다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest public void settingsOutOfRangeRejected(GameTestHelper h)   // 봉인 -1초, 목숨 0 → 아무것도 바뀌지 않음
@GameTest public void presetKeepsRaidSettings(GameTestHelper h)      // 저장 → 바꿈 → 불러오기 → 원래 값
@GameTest public void onlyBossCanPick(GameTestHelper h)
@GameTest public void resultRanksByBossDamage(GameTestHelper h)
@GameTest public void oldHistoryStillLists(GameTestHelper h)         // 이전 FORMAT 기록은 요약만 보이고 오류 없음
```

- [ ] **Step 2: 실패 확인 → 구현 → 통과 확인**
- [ ] **Step 3: 클라이언트 테스트.** 보스 선택 창, 보스 HUD, 토벌대 HUD, 관리자 탭 스크린샷
- [ ] **Step 4: 커밋** `Boss raid: HUD, admin tab, results`

### Task 13: 한 판 확인과 문서

**Files:**
- Modify: `CLAUDE.md`(3.4에 보스전 절), `docs/design/game-modes.md`
- Test: `RaidClientGameTest.java`

- [ ] **Step 1: 전체 흐름 클라이언트 테스트.** 짧은 설정(봉인 5초)으로 시작 → 선택 → 이동 → 봉인 해제 → 기본 공격 → 보스 사망 → 결과 → 대기실 → 배틀로얄 시작까지
- [ ] **Step 2: 전체 검증.** 컴파일, 서버 테스트, 클라이언트 테스트, `build`, `runServer`를 차례로. Expected: 모두 성공, 실행 로그에 모델·텍스처·구조물 누락 경고 없음
- [ ] **Step 3: 봇으로 서버 부담 확인.** 개발 서버에 봇 8명, 예고·스킬 연속 사용. Expected: tick 평균 50ms 미만
- [ ] **Step 4: 문서 갱신 후 커밋** `Boss raid: end-to-end test and docs`
- [ ] **Step 5: 사용자 플레이.** 개발 클라이언트를 띄우고 다음을 확인받는다: 탑뷰 조작감, 예고 시간, 거인 크기와 모델, 인원별 체력. 결과를 스펙의 [임시] 값에 반영하고 2차 계획을 쓴다.
