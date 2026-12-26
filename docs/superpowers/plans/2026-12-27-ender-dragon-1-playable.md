# 엔더 드래곤 1차: 플레이 가능한 전투 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 두 번째 보스 엔더 드래곤으로 봉인부터 결과까지 한 판을 할 수 있게 한다. 모습과 맵은 임시다.

**Architecture:** 먼저 파성거인에 맞춰 고정된 공통 코드(페이즈 수, 예고, 이동, 면역)를 보스 정의로 옮기고, 그 위에 `raid/boss/EnderDragon`과 스킬별 클래스를 올린다. 새 판정은 모두 서버의 보스전 tick에서 하고, 클라이언트는 같은 함수나 서버가 보낸 칸 목록으로 그리기만 한다. 임시 모델은 부위 판정 상자를 그대로 그려, 보이는 몸이 곧 맞는 몸이 되게 한다.

**Tech Stack:** Minecraft 26.4, Fabric Loader 0.20.1, Fabric API 0.169.3+26.4, Java 25, Fabric GameTest

**Spec:** `docs/superpowers/specs/2026-12-27-ender-dragon-boss-design.md` (공통 규칙은 `2026-12-25-boss-raid-design.md`)

## 범위

| 계획 | 내용 | 시작 조건 |
|---|---|---|
| **1 (이 문서)** | 공통 구조, 기본 공격과 스킬 4개, 임시 모델·맵·그림 | 바로 |
| 2 | 용 모델·텍스처·동작, 엔드 섬 완성 | 사용자가 시안을 고른 뒤 |
| 3 | 효과음, 음악, 카드·보스바·결과 그림, 컷씬, 릴리스 | 2가 끝나고 사용자가 소리를 고른 뒤 |

계획 1만 끝난 상태로는 릴리스하지 않는다. 작업 브랜치는 `ender-dragon`(`boss-raid`에서 분기)이다. 그동안 파성거인 수정은 `boss-raid`에서 따로 릴리스할 수 있다.

## Global Constraints

- 파성거인의 동작과 수치는 바뀌지 않는다. 기존 보스전 테스트의 기대값을 고치지 않는다(이름만 바뀐 메서드 호출은 고쳐도 된다).
- 26.4 API는 javap으로 있는지 확인하고 쓴다. 구버전 이름 금지.
- 서버 권위: 클라이언트는 조준 지점과 누름만 보낸다.
- 보스의 모든 공격은 예고가 먼저 뜬다. 보이는 범위가 곧 판정이다.
- 시간은 보스전 tick(`BossInput.now()`)으로 세고 static 컬렉션은 `ServerMemory`로 만든다. 판이 끝나면 `forget()`에서 비운다.
- 드래곤의 기본 공격과 스킬은 놓은 블록을 부수지 않는다. 종말의 비행의 폭풍(`Arena.sweep`)만 부순다.
- 블록을 놓는 코드는 `Arena.canPlace`를, 피해는 `AugmentDamage.dealAs`(고정 피해만 `FixedDamage`)를 쓴다.
- `RecordCodecBuilder.group`은 16칸이 한도이고 `BossDefinition`은 이미 16칸이다. 새 값은 `MapCodec` 묶음으로 넣는다(JSON은 평평하게 유지).
- 커밋 메시지는 영어, 끝에 `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`. `design/augments.json`과 `design/music/`은 커밋하지 않는다.
- 확인 명령은 `mod`에서 실행한다. 서버: `.\gradlew.bat runGameTest --console=plain`(약 1분 40초). 클라이언트: `.\gradlew.bat runClientGameTest --console=plain`(약 4분).

## Review Focus

1. 비행 중 보스의 접속이 끊겼다 돌아옴 → 전장 바닥에 보이는 상태로 서고, 쌓인 장판은 3초 뒤 사라진다. (Task 10)
2. 수정이 깨지는 1% 피해로 보스가 죽음 → 보통의 처치처럼 토벌대가 이긴다. (Task 9)
3. 비행 동안 토벌자가 모두 부활 대기 중 → 멈추지 않고 전장 가운데를 가로지른다. (Task 10)
4. 돌격이나 급강하가 기둥이나 놓은 블록 안에서 끝남 → 가까운 빈자리에 선다. (Task 8, 10)
5. 붕괴로 바닥이 사라져 수정이 모두 없어짐 → 추락하지 않는다. (Task 9)

## 파일 구조

| 파일 | 맡는 일 |
|---|---|
| `raid/BossDefinition.java` (수정) | 묶음 `Body`·`Phases`·`Weakness` 추가, `Immunity.stun` |
| `raid/Telegraph.java`, `Telegraphs.java` (수정) | 막힘(`Cover`), 따라가기, 걸으며 하는 시전 |
| `raid/FixedDamage.java` (새) | 아무것도 줄이지 못하는 피해 |
| `raid/BreathPatches.java` (새) | 용의 숨결 장판 |
| `raid/BossFlight.java` (새) | 하늘로 사라진 상태(동기화 첨부) |
| `raid/boss/DragonRig.java` (새) | 뼈대와 부위 상자 |
| `raid/boss/EnderDragon.java` (새) | 등록, 할퀴기·브레스, 날갯짓, 돌격, 공용 피해 |
| `raid/boss/EndCrystals.java`, `DragonCrystal.java` (새) | 수정의 규칙 / 엔티티 |
| `raid/boss/FlightOfTheEnd.java` (새) | 점프 스킬 |
| `network/BreathPatchPayload.java` (새) | S2C `mayhem:breath_patch` |
| `client/raid/BreathPatchRenderer.java`, `RigBoxRenderer.java`, `DragonCrystalRenderer.java` (새) | 장판 / 임시 모델 / 수정과 광선 |
| `data/mayhem/mayhem/boss/ender_dragon.json`, `boss_arena/end_isle.json` (새) | 정의 |
| `src/gametest/.../DragonGameTests.java` (새) | 이 보스의 서버 테스트 |

경로의 앞부분은 서버 `mod/src/main/java/com/mayhem/`, 클라이언트 `mod/src/client/java/com/mayhem/client/`이다.

---

### Task 1: 보스마다 다른 페이즈

**Files:**
- Modify: `raid/BossDefinition.java`, `raid/BossBody.java`, `raid/BossRaid.java`(체력 계산), `raid/RaidNetworking.java`, `network/RaidStatePayload.java`, `client/raid/BossBar.java`, `client/raid/BossSounds.java`, `client/raid/RaidMusic.java`, `data/mayhem/mayhem/boss/siege_giant.json`
- Test: `src/gametest/java/com/mayhem/test/DragonGameTests.java`(새, 게임테스트 `fabric.mod.json` 진입점에 추가)

**Interfaces:**
- Produces:
  - `record BossDefinition.Body(float scale, float speed, float damageTaken, float armor, float health)` — 이미 있는 묶음에 JSON `health`(기본 1)를 더한다
  - `record BossDefinition.Phases(List<Float> at, float speed, int tokens)` — JSON `phases`(기본 `[0.66, 0.33]`, 내림차순, 1~2개), `speed_per_phase`, `phase_tokens`(기본 1)
  - `BossDefinition.body()`, `.phases()`. `basic_interval`의 길이는 `phases.at().size() + 1`이어야 하고 아니면 데이터 오류
  - `RaidStatePayload.Boss`에 `List<Float> marks`(페이즈가 바뀌는 비율)
  - `BossBody.STAGES`는 지운다

- [ ] **Step 1: 실패하는 테스트 작성**

```java
/** 페이즈 경계·보상·체력 배율은 보스마다 다르다 */
@GameTest
public void phasesComeFromTheDefinition(GameTestHelper helper) {
	var giant = BossRegistry.get(helper.getLevel().getServer(), GIANT).orElseThrow();
	check(helper, giant.phases().at().equals(List.of(0.66F, 0.33F)) && giant.phases().tokens() == 1 && giant.body().health() == 1, "the giant is unchanged");
	JsonObject json = JsonParser.parseString(TWO_PHASES).getAsJsonObject();
	var two = BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
	check(helper, two.phases().at().equals(List.of(0.5F)) && two.phases().tokens() == 2 && two.body().health() == 0.9F, "two phases " + two.phases());
	json.add("basic_interval", JsonParser.parseString("[24, 20, 16]"));
	check(helper, BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).isError(), "one interval per phase");
	helper.succeed();
}
```
`TWO_PHASES`는 `siege_giant.json`에서 `phases: [0.5]`, `phase_tokens: 2`, `health: 0.9`, `basic_interval: [24, 20]`으로 바꾼 문자열 상수다.

- [ ] **Step 2: 실패 확인** — `runGameTest`. Expected: `phases()`가 없어 컴파일 오류.
- [ ] **Step 3: 구현.** `BossBody.tick`은 `definition.phases().at()`과 `tokens()`를, `BossRaid.embody`는 표의 체력 × `body().health()`를 쓴다. `BossBar`는 `marks`만큼 눈금을 그리고 틀 번호는 `min(stage, marks.size())`. 심장 소리(`BossSounds`)는 `stage == marks.size()`일 때. `RaidMusic.load`는 `phase_3`과 `shift_23`이 없으면 두 곡으로 만든다. 알림 `mayhem.raid.stage`는 선택권 수를 인자로 받는다("선택권을 %s장씩").
- [ ] **Step 4: 통과 확인** — `runGameTest`. Expected: 전부 통과(기존 `stageDoesNotGoBack`, `scalingTable` 포함).
- [ ] **Step 5: 커밋** — `Boss raid: phases, health and rewards per boss`

### Task 2: 막히는 예고, 따라오는 예고, 걸으며 하는 공격

**Files:**
- Modify: `raid/Telegraph.java`, `raid/Telegraphs.java`, `raid/BossAction.java`, `raid/BossBody.java`, `raid/BossInput.java`, `client/raid/TelegraphRenderer.java`
- Test: `DragonGameTests.java`

**Interfaces:**
- Produces:
  - `enum Telegraph.Cover { NONE, SIGHT, SHADOW }`. 레코드 끝에 `Cover cover, int follow`(엔티티 id, 없으면 -1). 기존 7칸 생성자는 `NONE, -1`로 남긴다
  - `Telegraph covered(Cover cover)`, `Telegraph following(Entity entity)`, `Telegraph at(Vec3 at)`
  - `boolean Telegraph.reaches(Level level, Vec3 feet)` — `NONE`은 항상 참. `SIGHT`는 `at + 1.5`에서 `feet + 1.5`까지 `ClipContext.Block.COLLIDER`로 막히지 않아야 참. `SHADOW`는 `feet + 1.5`에서 `yaw` 반대쪽으로 3칸 안에 막는 블록이 없어야 참
  - `Telegraphs.walk(ServerPlayer, Telegraph, Consumer<List<LivingEntity>>)` — 시전자를 묶지 않지만 다른 공격은 막는다
  - `BossBody.act(ServerPlayer, String name, int ticks, int rest, float walk)` — `walk`는 동작이 끝날 때까지의 이동 속도 비율(0 = 제자리). `BossAction`에 `float walk`
  - `BossInput.pause(int ticks)` — 이번 기본 공격의 간격을 정해진 tick으로 바꾼다
  - 테스트 도우미 `RaidGameTests.target·lost·aimAt·press·plainBoss·planks`를 `static`(패키지 공개)으로

- [ ] **Step 1: 실패하는 테스트 작성**

```java
/** 두 칸을 쌓으면 뒤에 있는 사람은 맞지 않고, 한 칸이면 맞는다 */
@GameTest
public void coverStopsTheBreath(GameTestHelper helper) {
	ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
	LivingEntity low = target(boss, 6, 0);
	LivingEntity high = target(boss, -6, 0);
	planks(boss, 4, 4, 0, 0, -2, 2);
	planks(boss, -4, -4, 0, 1, -2, 2);
	Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, boss.position(), 0, 8, 0, 5, Telegraph.Kind.DAMAGE).covered(Telegraph.Cover.SIGHT);
	List<LivingEntity> hit = Telegraphs.targets(boss, circle);
	check(helper, hit.contains(low) && !hit.contains(high), "one block does not cover, two do");
	endRaid(helper);
	helper.succeed();
}

/** 위에서 쏘는 브레스는 막은 것 바로 뒤 3칸만 가려진다 */
@GameTest
public void shadowIsThreeBlocksLong(GameTestHelper helper) {
	ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
	planks(boss, -2, 2, 0, 2, 4, 4);
	Telegraph line = new Telegraph(Telegraph.Shape.LINE, boss.position(), 0, 12, 5, 5, Telegraph.Kind.DAMAGE).covered(Telegraph.Cover.SHADOW);
	LivingEntity near = target(boss, 0, 6);
	LivingEntity far = target(boss, 0, 9);
	List<LivingEntity> hit = Telegraphs.targets(boss, line);
	check(helper, !hit.contains(near) && hit.contains(far), "only the first three blocks are safe");
	endRaid(helper);
	helper.succeed();
}

/** 예고가 몸을 따라오고, 그동안 절반 속도로 걷되 다른 공격은 못 한다 */
@GameTest
public void walkingAttackFollowsTheBody(GameTestHelper helper) {
	ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
	double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
	LivingEntity left = target(boss, 0, 6);
	LivingEntity reached = target(boss, 10, 6);
	BossBody.act(boss, "test_walk", 10, 0, 0.5F);
	Telegraphs.walk(boss, new Telegraph(Telegraph.Shape.CONE, boss.position(), 0, 8, 90, 10, Telegraph.Kind.DAMAGE).following(boss),
			targets -> targets.forEach(t -> SiegeGiant.melee(boss, t, "test_walk", 8)));
	tickRaid(helper, 1);
	check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed / 2) < 1e-4, "half speed");
	press(boss, 1, 5, 0);
	check(helper, BossInput.cooldown(1) == 0, "no other attack meanwhile");
	boss.setPos(boss.getX() + 10, boss.getY(), boss.getZ());
	float[] lost = lost(helper, 12, left, reached);
	check(helper, lost[0] == 0 && lost[1] > 0, "the range moved with the body");
	check(helper, Math.abs(boss.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 1e-4, "full speed again");
	endRaid(helper);
	helper.succeed();
}
```

- [ ] **Step 2: 실패 확인** — `runGameTest`. Expected: `covered`가 없어 컴파일 오류.
- [ ] **Step 3: 서버 구현.** `Telegraphs.targets`가 `reaches`까지 본다. `Cast`의 `roots`는 `enum Hold { ROOT, WALK, FREE }`로 바꾸고, 매 tick 따라가는 예고의 자리를 시전자의 위치로 옮긴다. `BossBody.root`: 동작의 `walk > 0`이고 진행 중이면 예고·작업이 있어도 이동 속도 배율은 `walk - 1`, 아니면 지금처럼 `-1`. `toggle`은 값이 바뀌면 모디파이어를 갱신해야 한다.
- [ ] **Step 4: 클라이언트 구현.** `cells`에서 `reaches`가 거짓인 칸은 그리지 않는다. 따라가는 예고는 따라갈 엔티티가 0.1칸 넘게 움직인 tick에만 칸을 다시 계산한다.
- [ ] **Step 5: 통과 확인** — `runGameTest`. Expected: 전부 통과(`attacksRootTheBoss`, `walksWhileBouldersFall` 포함).
- [ ] **Step 6: 커밋** — `Boss raid: blocked, following and walking telegraphs`

### Task 3: 고정 피해와 용의 숨결 장판

**Files:**
- Create: `raid/FixedDamage.java`, `raid/BreathPatches.java`, `network/BreathPatchPayload.java`, `client/raid/BreathPatchRenderer.java`
- Modify: `combat/Guards.java`(`loseHealth`를 `public`으로), `raid/BossRaid.java`(tick·forget)
- Test: `DragonGameTests.java`

**Interfaces:**
- Consumes: `Telegraph.reaches` (Task 2)
- Produces:
  - `static boolean FixedDamage.deal(LivingEntity target, float amount, ServerPlayer source, String label)` — 플레이어는 `Guards.loseHealth`, 그 밖은 체력을 직접 깎고 죽을 양이면 `source`의 처치로 마무리. 무적·페이즈 전환 중이면 거짓. 결과 기록용으로 `DamageCredit.CREDITED`에 `Credit(source, target, 양, AUGMENT, label)`을 보낸다
  - `static void BreathPatches.leave(ServerPlayer boss, Telegraph shape)` — 3초 뒤 사라지는 장판
  - `static void BreathPatches.hold(ServerPlayer boss, Telegraph shape)` — `release()`를 부를 때까지 남는 장판
  - `static void BreathPatches.release()` — 남아 있던 `hold` 장판을 모두 60 tick 뒤 같은 tick에 지운다
  - `static int BreathPatches.count()` (테스트용)
  - `record BreathPatchPayload(int id, List<Long> floor)` — 바닥 블록 좌표. 빈 목록이면 지움

장판의 범위는 생기는 순간의 바닥 블록 목록으로 정하고 서버가 그대로 보낸다. 나중에 블록을 놓거나 부숴도 그림과 판정이 어긋나지 않는다. 발이 그 칸 위 0~1.5칸이면 안에 있는 것이다(점프로 피할 수 없음).

- [ ] **Step 1: 실패하는 테스트 작성**

```java
/** 다이아 방어구와 저항이 있어도 초당 2, 겹쳐도 초당 2 */
@GameTest
public void breathPatchDealsFixedDamage(GameTestHelper helper) {
	List<ServerPlayer> players = fightRaid(helper, 1);
	ServerPlayer boss = plainBoss(helper, players);
	ServerPlayer hunter = players.get(1);
	vulnerable(hunter);
	hunter.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
	hunter.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 400, 2));
	hunter.setPos(boss.getX() + 5, boss.getY(), boss.getZ());
	Telegraph circle = new Telegraph(Telegraph.Shape.CIRCLE, hunter.position(), 0, 3, 0, 0, Telegraph.Kind.DAMAGE);
	BreathPatches.leave(boss, circle);
	BreathPatches.leave(boss, circle);
	float before = hunter.getHealth();
	tickRaid(helper, 40);
	check(helper, before - hunter.getHealth() == 4, "2 a second, lost " + (before - hunter.getHealth()));
	tickRaid(helper, 21);
	check(helper, BreathPatches.count() == 0, "gone after 3 seconds");
	endRaid(helper);
	helper.succeed();
}

/** 비행 장판은 끝날 때까지 남았다가 3초 뒤 한꺼번에 사라진다 */
@GameTest
public void heldPatchesVanishTogether(GameTestHelper helper) {
	ServerPlayer boss = plainBoss(helper, fightRaid(helper, 1));
	Telegraph line = new Telegraph(Telegraph.Shape.LINE, boss.position(), 0, 10, 3, 0, Telegraph.Kind.DAMAGE);
	BreathPatches.hold(boss, line);
	tickRaid(helper, 100);
	BreathPatches.hold(boss, line);
	check(helper, BreathPatches.count() == 2, "still there after 5 seconds");
	BreathPatches.release();
	tickRaid(helper, 59);
	check(helper, BreathPatches.count() == 2, "both until 3 seconds later");
	tickRaid(helper, 1);
	check(helper, BreathPatches.count() == 0, "both gone in the same tick");
	endRaid(helper);
	helper.succeed();
}
```

- [ ] **Step 2: 실패 확인** — Expected: `BreathPatches`가 없어 컴파일 오류.
- [ ] **Step 3: 서버 구현.** 대상마다 다음에 다칠 tick을 하나만 기억한다(장판이 몇 개든, 나갔다 들어와도 20 tick에 한 번). 장판은 생긴 지 10 tick 뒤부터 다치게 하고(브레스에 맞자마자 겹쳐 다치지 않게), 그 뒤에는 들어온 순간 첫 피해다. 대상은 `Targets.canHit`.
- [ ] **Step 4: 클라이언트 렌더러.** 바닥 칸마다 보라색 반투명 면(`textures/fx/white.png`, 0x8A2BE2, 알파 0.35~0.5 물결)과 드문 용의 숨결 입자. 예고(빨강)와 헷갈리지 않게 테두리를 그리지 않는다.
- [ ] **Step 5: 통과 확인** — `runGameTest`. Expected: 전부 통과.
- [ ] **Step 6: 커밋** — `Boss raid: fixed damage and breath patches`

### Task 4: 기절 면역, 추락, 물 약점, 새 부위

**Files:**
- Modify: `raid/BossDefinition.java`, `raid/BossGuard.java`, `raid/BossRig.java`, `raid/BossParts.java`, `raid/RaidNetworking.java`, `network/BossDetailPayload.java`
- Test: `DragonGameTests.java`

**Interfaces:**
- Produces:
  - `Immunity.stun()` — JSON `immune_stun`(기본 false)
  - `record BossDefinition.Weakness(float cold, float water)` — JSON `cold_taken`, `water_taken`(둘 다 기본 1). `coldTaken()` 호출은 `weakness().cold()`로
  - `static void BossGuard.topple(ServerPlayer boss, int ticks)` — 면역과 상관없이 쓰러뜨린다(지금 `stun`의 내용). `stun`은 면역이면 아무것도 하지 않고 아니면 `topple`
  - 면역인 보스: `trap`은 거짓, 시간정지 구역은 시간 감속과 같은 40% 둔화이고 공격을 끊지 않는다
  - `BossRig.Part`에 `WING, TAIL`. `BossRig.hasBack()`(기본 참) — 거짓이면 몸통을 등으로 나누지 않는다
  - `static void BossParts.expose(Part part, float multiplier, int ticks)` — 그동안 정의 배율 대신 쓴다. 판이 끝나거나 공격이 끊기면 지운다
  - 물 피해 = 피해 종류 `minecraft:drown`, 또는 직접 맞힌 엔티티가 `ThrownTrident`

- [ ] **Step 1: 실패하는 테스트 작성.** 정의를 바꿔 끼우려고 `RaidTestAccess.define(ServerPlayer boss, BossDefinition def)`(지금 판의 `BossBody.definition`만 교체)를 추가하고, Task 1의 `TWO_PHASES`에 `immune_stun: true, water_taken: 1.5`를 넣은 정의로 확인한다.

```java
@GameTest
public void stunImmuneBossStillTopples(GameTestHelper helper) {
	List<ServerPlayer> players = fightRaid(helper, 1);
	ServerPlayer boss = plainBoss(helper, players);
	RaidTestAccess.define(boss, stunImmune());
	BossGuard.stun(boss, 40);
	check(helper, !BossGuard.stunned(boss) && !BossGuard.trap(boss), "neither stuns nor traps work");
	int[] calls = new int[1];
	castAt(boss, calls);
	BossGuard.inTimeZone(boss, true);
	check(helper, !BossGuard.stunned(boss) && Telegraphs.casting(boss), "a time stop does not break the attack");
	BossGuard.topple(boss, 80);
	check(helper, BossGuard.stunned(boss) && !Telegraphs.casting(boss), "toppling ignores the immunity");
	tickRaid(helper, 81);
	check(helper, !BossGuard.stunned(boss), "for four seconds");
	endRaid(helper);
	helper.succeed();
}

@GameTest
public void waterHurtsMore(GameTestHelper helper) {
	List<ServerPlayer> players = fightRaid(helper, 1);
	ServerPlayer boss = plainBoss(helper, players);
	RaidTestAccess.define(boss, stunImmune());
	ServerPlayer hunter = players.get(1);
	check(helper, BossGuard.modify(boss, boss.damageSources().drown(), 10) == 15, "drowning x1.5");
	var trident = new ThrownTrident(boss.level(), hunter, new ItemStack(Items.TRIDENT));
	float thrown = BossGuard.modify(boss, boss.damageSources().trident(trident, hunter), 10);
	RaidTestAccess.define(boss, dry());
	float dry = BossGuard.modify(boss, boss.damageSources().trident(trident, hunter), 10);
	check(helper, Math.abs(thrown - dry * 1.5F) < 0.01F, "a thrown trident x1.5, " + thrown + " vs " + dry);
	endRaid(helper);
	helper.succeed();
}
```
`dry()`는 `water_taken`만 1인 같은 정의다.

- [ ] **Step 2: 실패 확인** — Expected: `topple`이 없어 컴파일 오류.
- [ ] **Step 3: 구현.** `BossDetailPayload`에 `float water`와 `int phases`(페이즈 수)를 더한다.
- [ ] **Step 4: 통과 확인** — Expected: 전부 통과(`stunIgnoresResistance`, `timeZonesAndTrapsAreControl`, `giantIsWeakToCold` 포함).
- [ ] **Step 5: 커밋** — `Boss raid: stun immunity, toppling, water weakness and new parts`

### Task 5: 엔더 드래곤의 몸, 임시 모델, 임시 맵

**Files:**
- Create: `raid/boss/DragonRig.java`, `raid/boss/EnderDragon.java`, `client/raid/RigBoxRenderer.java`, `data/mayhem/mayhem/boss/ender_dragon.json`, 생성기가 만드는 `boss_arena/end_isle.json`과 `structure/boss_arena/end_isle/*.nbt`
- Modify: `tools/gen_boss_arenas.py`(함수 `end_isle()`), `raid/BossParts.java`(`RIGS`), `raid/BossSkills.java`, `raid/BossBody.java`(전환 파편), `client/raid/BossRenderers.java`, `client/raid/BossSounds.java`, 번역 2개
- Test: `DragonGameTests.java`

**Interfaces:**
- Consumes: Task 1~4 전부
- Produces:
  - 스킬 id: `dragon_claw`(기본), `dragon_wingbeat`, `dragon_rush`, `dragon_crystal`, `dragon_flight`(점프). 이 Task에서는 모두 `false`를 돌려주는 동작으로 등록
  - 보스 id `mayhem:ender_dragon`, 맵 id `mayhem:end_isle`
  - `DragonRig`: 관절 `body, neck, head, head2, wing_left, wing_right, tail, leg_*`. `head2`는 1단계(2페이즈)에만 있는 상자
  - `float BossRig.stride()`(발소리 간격), `BossRig.debris()`(전환 때 떨어지는 블록 둘)
  - `EnderDragon.hurt(ServerPlayer boss, LivingEntity target, String skill, float amount, DamageSource source)` — 관리자 피해 배율을 곱해 `dealAs`. 구속은 걸지 않는다
  - 테스트 도우미 `static ServerPlayer dragon(GameTestHelper helper, int hunters)`: 봉인을 풀고 요란한 효과 없이 선 드래곤. `static ServerPlayer ready(ServerPlayer boss)`: 이미 시작한 판의 드래곤을 같은 상태로(남은 동작을 지우고 +z를 봄). `static void stage(GameTestHelper, ServerPlayer boss, int stage)`: 체력을 그 페이즈로 내리고 전환 장면을 건너뜀. `RaidGameTests.sealRaid`·`fightRaid`에 보스 id를 받는 형태를 추가해 쓴다

정의 JSON(전체):

```json
{
  "arena": "mayhem:end_isle",
  "scale": 4.0, "speed": 1.0, "speed_per_phase": 0.15, "health": 0.9,
  "phases": [0.5], "phase_tokens": 2,
  "immune_stun": true, "immune_effects": ["minecraft:poison"], "excluded_augments": [],
  "water_taken": 1.5,
  "parts": { "head": 1.5, "torso": 1.0, "tail": 0.8, "wing": 0.7, "leg": 0.8 },
  "shield_block": 0.5, "shield_disable": 5, "pull_slow": 0.5,
  "basic": "dragon_claw", "basic_interval": [24, 20],
  "actives": [
    { "skill": "dragon_wingbeat", "cooldown": 260 },
    { "skill": "dragon_rush", "cooldown": 220 },
    { "skill": "dragon_crystal", "cooldown": 480 }
  ],
  "jump": { "skill": "dragon_flight", "cooldown": 1500 }
}
```

맵: 반지름 45칸 원판, 바닥 `end_stone_bricks`와 `end_stone`을 섞고 흑요석 기둥(지름 5, 높이 14) 8개를 가운데에서 16칸에 4개, 31칸에 4개, 45도 엇갈리게 놓는다. 진지 4곳은 가운데에서 35칸 이상, 상자 8개는 진지마다 2개. `pillars`에 8개를 적되 `arena_structure` 태그는 붙이지 않는다(부서지지 않음).

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest
public void dragonHasItsOwnBody(GameTestHelper helper) {
	List<ServerPlayer> players = fightRaid(helper, 3, DRAGON);
	ServerPlayer boss = players.getFirst();
	check(helper, boss.getMaxHealth() == 8190, "90% of the table, got " + boss.getMaxHealth());
	int tokens = AugmentService.data(players.get(1)).tokens();
	double speed = boss.getAttributeValue(Attributes.MOVEMENT_SPEED);
	boss.setHealth(4000);
	tickRaid(helper, 1);
	check(helper, BossBody.stage(boss) == 1 && AugmentService.data(players.get(1)).tokens() == tokens + 2, "one phase, two tokens");
	RaidTestAccess.skipCutscene(boss);
	tickRaid(helper, 1);
	check(helper, boss.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed * 1.1, "faster");
	boss.setHealth(1000);
	tickRaid(helper, 1);
	check(helper, BossBody.stage(boss) == 1, "no third phase");
	endRaid(helper);
	helper.succeed();
}
```
추가로 `endIsleLayoutIsValid`(기존 `canyonLayoutIsValid`와 같은 검사 + 기둥 8개, 기둥 사이 빈 폭 9칸 이상)와 `dragonHeadIsInReach`(1단계 머리 상자의 아래가 바닥에서 3칸 이하, 조준하면 `Part.HEAD`, 2단계에는 머리 상자 2개)를 쓴다.

- [ ] **Step 2: 실패 확인** — Expected: 보스를 고르지 못해 실패.
- [ ] **Step 3: 맵 생성** — `python -X utf8 tools/gen_boss_arenas.py end_isle`. Expected: nbt 조각과 `end_isle.json`, 위에서 본 미리보기 그림. 협곡 파일은 바뀌지 않는다(`git status`로 확인).
- [ ] **Step 4: 구현.** `RigBoxRenderer`는 `BossRig`의 상자를 지금 자세로 부위마다 다른 색(머리 보라, 몸통 짙은 회색, 날개 남색, 꼬리·다리 회색)으로 그린다. 렌더 상태는 `AvatarRenderState`를 상속한다. 번역은 이름, 유형(`비행형`), 카드 문구, 스킬 이름과 설명, 부위 이름 `wing`·`tail`을 한국어와 영어로 넣는다.
- [ ] **Step 5: 통과 확인** — `runGameTest`. Expected: 전부 통과. 보스가 하나라고 가정한 기존 테스트가 있으면 보스를 파성거인으로 지정하게만 고친다.
- [ ] **Step 6: 커밋** — `Ender Dragon: body, placeholder model and End isle`

### Task 6: 할퀴기와 브레스

**Files:** Modify `raid/boss/EnderDragon.java`, `raid/boss/DragonRig.java`(자세) / Test `DragonGameTests.java`

**Interfaces:**
- Consumes: `Telegraphs.walk`, `BossBody.act(…, walk)`, `BossInput.pause`, `BreathPatches.leave`, `BossParts.expose`
- Produces: `static Telegraph EnderDragon.breathCone(Vec3 at, float yaw, int stage, int side)` — `side`는 1페이즈 0, 2페이즈 -1·+1

| 값 (tick) | 1페이즈 | 2페이즈 |
|---|---|---|
| 할퀴기 예고 / 간격 | 14 / 24 | 10 / 20 |
| 할퀴기 범위, 피해 | 8칸 120도, 8 | 같음 |
| 숨 머금기 | 20 | 12 |
| 브레스 범위 | 9칸 70도 | 11칸 45도 두 갈래, 가운데에서 ±37.5도 |
| 브레스 피해 | 4를 0·10·20 tick에 | 같음, 두 갈래에 걸쳐도 한 번 |
| 브레스 뒤 다음 공격 | 끝난 뒤 60 | 같음 |

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest
public void clawClawBreath(GameTestHelper helper) {
	ServerPlayer boss = dragon(helper, 1);
	LivingEntity target = target(boss, 0, 6);
	aimAt(boss, 0, 6, true);
	check(helper, lost(helper, 13, target)[0] == 0, "time to dodge the claw");
	check(helper, lost(helper, 4, target)[0] == 8, "first claw");
	check(helper, lost(helper, 24, target)[0] == 8, "second claw");
	// 48 tick에 숨 머금기 시작, 68부터 세 번
	check(helper, lost(helper, 24, target)[0] == 0, "inhaling");
	check(helper, Math.abs(lost(helper, 26, target)[0] - 12) < 0.01, "three breath hits");
	aimAt(boss, 0, 6, false);
	check(helper, BreathPatches.count() == 0, "no patch while it still breathes");
	tickRaid(helper, 10);
	check(helper, BreathPatches.count() == 1, "leaves a patch when the breath ends");
	check(helper, BossInput.basicCooldown() > 50, "a long pause after the breath, " + BossInput.basicCooldown());
	endRaid(helper);
	helper.succeed();
}

@GameTest
public void twoHeadsLeaveAGap(GameTestHelper helper) {
	ServerPlayer boss = dragon(helper, 1);
	Telegraph left = EnderDragon.breathCone(boss.position(), 0, 1, -1);
	Telegraph right = EnderDragon.breathCone(boss.position(), 0, 1, 1);
	Vec3 front = boss.position().add(0, 0, 6);
	check(helper, !left.contains(front) && !right.contains(front), "right in front is safe");
	for (int angle : new int[] {-50, 50}) {
		Vec3 side = boss.position().add(Vec3.directionFromRotation(0, angle).scale(10));
		check(helper, left.contains(side) ^ right.contains(side), "one head covers " + angle);
	}
	endRaid(helper);
	helper.succeed();
}
```
추가: `breathStopsAtWalls`(두 칸 벽 뒤 표적은 피해 0, 벽은 그대로 서 있고 장판도 벽 뒤에 없음), `inhalingHeadTakesDouble`(숨 머금기 중 머리 배율 2, 브레스가 시작되면 1.5), `breathMovesAtHalfSpeed`(머금는 동안 속도 0, 뿜는 동안 절반, 방향은 그대로), `idleClawStartsOver`(60 tick 쉬면 다시 첫 할퀴기), `breathDoesNotDisableShields`, `clawsLeavePlacedBlocks`(범위 안의 조약돌이 그대로이고 그 뒤 표적은 8을 받음).

- [ ] **Step 2: 실패 확인** — Expected: 피해 0이라 실패.
- [ ] **Step 3: 구현.** 할퀴기와 브레스는 놓은 블록을 부수지 않는다. 브레스는 `BossSkills.start(boss, true, …)` 작업으로 뿜으며 매 타격의 자리는 지금 몸 위치 기준이다. 장판은 브레스가 끝나는 순간 그 자리에 남긴다(두 갈래면 두 장). 방패 무력화는 피해 이름이 브레스면 건너뛴다.
- [ ] **Step 4: 통과 확인** — Expected: 전부 통과.
- [ ] **Step 5: 커밋** — `Ender Dragon: claws and breath`

### Task 7: 날갯짓

**Files:** Modify `raid/boss/EnderDragon.java`, `combat/DamageHooks.java` / Test `DragonGameTests.java`

**Interfaces:**
- Produces: 투사체 태그 `EnderDragon.REFLECTED = "mayhem_reflected"`(피해 절반), `static boolean EnderDragon.reflecting()`

값: 예고 22 tick, 제자리. 안쪽 10 → 13칸 피해 10, `BossGuard.push(대상, 보스, 1.4, 0.7)`, 2페이즈는 1.6·0.8. 2페이즈 바깥 고리 13~18칸 피해 5, 0.8·0.4. 놓은 블록은 그대로 둔다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest
public void wingbeatReflectsForHalfASecond(GameTestHelper helper) {
	ServerPlayer boss = dragon(helper, 1);
	ServerPlayer hunter = RaidTeams.hunters(helper.getLevel().getServer()).getFirst();
	stage(helper, boss, 1);
	press(boss, 0, 0, 5);
	tickRaid(helper, 10);
	Arrow early = arrowAt(boss, hunter);
	tickRaid(helper, 1);
	check(helper, early.getDeltaMovement().z < 0, "not while the warning fills");
	early.discard();
	tickRaid(helper, 12);
	Arrow turned = arrowAt(boss, hunter);
	tickRaid(helper, 1);
	check(helper, turned.getDeltaMovement().z > 0 && turned.getOwner() == boss && turned.entityTags().contains(EnderDragon.REFLECTED), "sent back");
	tickRaid(helper, 12);
	Arrow late = arrowAt(boss, hunter);
	tickRaid(helper, 1);
	check(helper, late.getDeltaMovement().z < 0, "only for half a second");
	endRaid(helper);
	helper.succeed();
}
```
`arrowAt`는 보스 앞 +z 12칸에서 보스 쪽으로 날아오는 토벌자의 화살이다. 추가: `wingbeatRanges`(1페이즈 9칸 10 / 12칸 0, 2페이즈 12칸 10 / 16칸 5 / 19칸 0), `reflectedArrowHurtsHalf`(같은 화살을 토벌자에게 맞혀 태그가 있으면 절반), `firstPhaseDoesNotReflect`, `wingbeatLeavesPlacedBlocks`.

- [ ] **Step 2: 실패 확인** — Expected: 화살 방향이 그대로라 실패.
- [ ] **Step 3: 구현.** 되돌리기는 `DefenseSkills.returnToSender(boss)`와 같은 규칙(삼지창처럼 주인을 지키는 투사체는 방향만)으로 하고, 같은 투사체는 한 번만 되돌린다.
- [ ] **Step 4: 통과 확인**, **Step 5: 커밋** — `Ender Dragon: wingbeat`

### Task 8: 엔더 돌격

**Files:** Create `mixin/PlayerRaidPhasingMixin.java` / Modify `raid/boss/EnderDragon.java`, `raid/BossBody.java`, `mayhem.mixins.json` / Test `DragonGameTests.java`

**Interfaces:**
- Produces:
  - `static boolean BossBody.phasing(Player player)` — 지금 동작이 돌격이거나 비행 중이면 참. 양쪽 사이드에서 `Player.tick`이 `noPhysics`를 정한 직후 참으로 만든다(26.4 서버의 이동 검사는 `noPhysics`를 존중함을 확인했다)
  - `static Vec3 EnderDragon.landing(ServerPlayer boss, Vec3 to)` — 몸이 들어가는 가장 가까운 바닥(기둥과 놓은 블록을 피함). 맵 가장자리 안쪽

값: 예고 24 → 18 tick, 28칸을 18 → 13 tick에. 폭 8. 피해 12 → 15, 두 번째 9와 14칸 7 tick. 옆으로 `push` 1.6·0.4(2페이즈 1.85·0.45). 2페이즈 첫 돌격 뒤 100 tick 동안 `BossInput.again`.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest
public void rushPassesThroughPillars(GameTestHelper helper) {
	ServerPlayer boss = dragon(helper, 1);
	Vec3 pillar = inFrontOfPillar(boss, 10);
	LivingEntity behind = target(boss, 0, 18);
	Vec3 from = boss.position();
	press(boss, 1, 0, 20);
	float[] lost = lost(helper, 46, behind);
	check(helper, lost[0] == 12, "hits behind the pillar, " + lost[0]);
	check(helper, boss.position().distanceTo(from) > 25, "went all the way");
	check(helper, Arena.isProtected(boss.level(), BlockPos.containing(pillar.add(0, 3, 0))), "the pillar still stands");
	check(helper, !BossBody.phasing(boss), "solid again");
	endRaid(helper);
	helper.succeed();
}
```
`inFrontOfPillar`는 보스를 바깥 기둥에서 -z 쪽 10칸에 세우고 기둥 가운데를 돌려준다. 추가: `rushEndsBesideThePillar`(거리 28칸째가 기둥 안이 되게 세우면 `landing`이 기둥 밖 바닥), `secondRushIsHalfAsLong`(2페이즈 첫 번째 28칸 피해 15, 5초 안 두 번째 14칸 피해 9, 세 번째는 쿨타임), `rushPassesPlacedBlocks`(두 칸 벽을 지나 28칸을 다 가고 벽은 그대로, 벽 안에서 끝나게 세우면 옆 바닥), `rushPushesSideways`.

- [ ] **Step 2: 실패 확인**, **Step 3: 구현.** 이동은 파성거인의 돌진처럼 속도 패킷 + 끝에서 자리 맞춤. 높이는 시작한 바닥에서 도착 바닥까지 곧게 잇는다.
- [ ] **Step 4: 통과 확인**, **Step 5: 커밋** — `Ender Dragon: rush through structures`

### Task 9: 엔드 수정

**Files:** Create `raid/boss/DragonCrystal.java`, `raid/boss/EndCrystals.java`, `client/raid/DragonCrystalRenderer.java` / Modify `raid/boss/EnderDragon.java`, `raid/BossRaid.java`, `combat/Targets.java` / Test `DragonGameTests.java`

**Interfaces:**
- Consumes: `FixedDamage.deal`, `BossGuard.topple`
- Produces:
  - `DragonCrystal extends Mob`(`mayhem:dragon_crystal`, 1.6×2.2, 저장 안 함, AI·중력·효과·밀림 없음). 동기화 값 `HITS`(남은 5), `LINK`(광선이 이어진 수정의 엔티티 id, 없으면 -1). 생명체라 증강 스킬과 휩쓸기도 맞는다. 보스는 자기 수정을 맞히지 못한다
  - `EndCrystals.drop(ServerPlayer boss, Vec3 aim, int stage)`, `tick(MinecraftServer)`, `alive()`, `forget()`
  - `EndCrystals.toppleLater()` — 비행·전환 중 마지막 수정이 깨졌을 때 끝난 뒤 추락하게 기억

규칙(스펙 8절): 예고 24 tick, 반경 4, 피해 10. 1페이즈는 커서 좌우 5칸, 2페이즈는 커서 둘레 6칸 삼각형. 20 tick마다 회복 = 최대 체력 × min(0.0015, 0.0005 × 개수), 2페이즈는 50%까지, 붕괴 단계에는 0. 최대 6개. 5대, 때린 사람(소환수는 주인)마다 10 tick에 한 대. 하나에 최대 체력 1% 고정 피해. 토벌대가 마지막 하나를 깨면 80 tick 추락. 광선은 같이 떨어진 셋을 고리로 잇고 20 tick 뒤 켜져 10 tick마다 피해 3(폭 1.4칸, 여러 개여도 한 번).

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest
public void crystalsStayUntilBroken(GameTestHelper helper) {
	List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
	ServerPlayer boss = ready(players.getFirst());
	ServerPlayer hunter = players.get(1);
	boss.setHealth(2500);
	press(boss, 2, 0, 15);
	tickRaid(helper, 26);
	List<DragonCrystal> crystals = EndCrystals.alive();
	check(helper, crystals.size() == 2, "two crystals, got " + crystals.size());
	float health = boss.getHealth();
	tickRaid(helper, 400);
	check(helper, EndCrystals.alive().size() == 2, "still there after 20 seconds");
	// 2700 × 0.05% × 2개 × 20초
	check(helper, Math.abs(boss.getHealth() - health - 54) < 4, "healed " + (boss.getHealth() - health));
	health = boss.getHealth();
	breakCrystal(helper, crystals.get(0), hunter);
	check(helper, !BossGuard.stunned(boss) && health - boss.getHealth() > 20, "1% each (27, less what the crystals heal meanwhile), no fall yet");
	breakCrystal(helper, crystals.get(1), hunter);
	check(helper, EndCrystals.alive().isEmpty() && BossGuard.stunned(boss), "falls when the last one breaks");
	endRaid(helper);
	helper.succeed();
}
```
`breakCrystal`은 10 tick 간격으로 5번 때리고 4번째까지는 남아 있는지 확인한다. 추가:
- `oneHitPerPersonHalfSecond` — 같은 tick에 한 사람이 3번 때려도 1대, 두 사람이면 2대, 늑대는 주인의 몫.
- `healingIsCapped` — 6개여도 초당 0.15%. 2페이즈 체력 49.9%에서 50%를 넘지 않음.
- `seventhCrystalMovesTheOldest` — 7번째 뒤에도 6개, 사라진 것은 첫 번째, 보스는 피해도 추락도 없음.
- `crystalsSurviveThePhase` — 전환 뒤에도 남고 전환 중 마지막을 깨면 전환이 끝난 뒤 추락.
- `crystalBeamsHurtOnce` — 2페이즈 세 개, 1초 전에는 피해 0, 그 뒤 10 tick에 3, 하나를 깨면 그 광선만 끊김.
- `lastCrystalCanWin` — 보스 체력을 최대의 0.5%로 두고 깨면 토벌대 승리(Review Focus 2).
- `collapsedCrystalsDoNotTopple` — 붕괴로 바닥이 사라지면 수정이 없어지고 추락·피해 없음, 붕괴 단계 회복 0(Review Focus 5).
- `crystalsLandOnTheFloor` — 커서가 기둥 위·놓은 블록 위·맵 밖이면 가까운 바닥. 놓은 블록은 그대로.

- [ ] **Step 2: 실패 확인**, **Step 3: 구현.** 임시 모습은 바닐라 아이템 모델 `minecraft:end_crystal`을 크게 그리고 광선은 보라색 가산 띠.
- [ ] **Step 4: 통과 확인**, **Step 5: 커밋** — `Ender Dragon: End crystals`

### Task 10: 종말의 비행

**Files:** Create `raid/BossFlight.java`, `raid/boss/FlightOfTheEnd.java` / Modify `raid/Arena.java`, `raid/BossBody.java`, `raid/BossGuard.java`, `raid/BossParts.java`, `raid/boss/EndCrystals.java`, `client/raid/TopView.java`, `client/raid/BossRenderers.java`, `network`(기존 첨부 동기화만 사용) / Test `DragonGameTests.java`, `RaidClientGameTest.java`

**Interfaces:**
- Consumes: `Telegraph.Cover.SHADOW`, `BreathPatches.hold·release`, `EnderDragon.landing`, `BossBody.phasing`
- Produces: 모두에게 동기화되는 첨부 `BossFlight.STATE` = `record BossFlight(Vec3 focus, boolean hidden)`
  - 있으면: 뚫고 지나감, 페이즈 전환과 추락은 착지할 때까지 미룸, 탑뷰 카메라는 `focus`(시전한 순간의 전장 가운데)를 본다
  - `static int Arena.sweep(int slot, Vec3 from, double inner, double outer)` — `from`에서 수평 거리 `inner` 이상 `outer` 미만인 칸의 놓은 블록을 아이템 없이 지우고 개수를 돌려준다. `isProtected`이거나 부술 수 없는 블록(배리어)은 건너뛴다. 파성거인의 `breakPlaced`와 달리 얇은 블록(덫·지뢰)과 액체도 지우고, 지뢰는 터뜨리지 않는다. 높이는 맵 바닥부터 `build_height`까지
  - `hidden`이면: 그리지 않고, 조준·투사체·범위에 맞지 않고, 피해를 받지 않는다

| 순서 | tick |
|---|---|
| 도약 뒤 `hidden`. 그동안 폭풍이 시전 자리에서 맵 끝까지 퍼지며(tick마다 고리 하나) 놓은 블록을 지움 | 20 |
| 비행마다: 예고 26 → 브레스가 띠를 훑음 16(그동안 보임) → 틈 8 | 50 × 3 |
| 1페이즈: 커서에 착지 | 10 |
| 2페이즈: 커서에 급강하 예고 24, 반경 6, 피해 14 | 24 |

띠: 대상을 지나 커서 쪽을 향하는 직선, 맵 끝에서 끝까지. 1페이즈 폭 7 한 줄, 2페이즈 폭 5 두 줄(가운데에서 ±4.5칸). 피해 12, 한 번의 비행에 한 사람 한 번. 예고가 찼을 때와 훑고 지나갈 때 모두 안에 있어야 맞는다.

- [ ] **Step 1: 실패하는 테스트 작성**

```java
@GameTest
public void flightPatchesVanishAfterItEnds(GameTestHelper helper) {
	List<ServerPlayer> players = fightRaid(helper, 1, DRAGON);
	ServerPlayer boss = ready(players.getFirst());
	press(boss, 3, 5, 5);
	tickRaid(helper, 21);
	check(helper, boss.getAttached(BossFlight.STATE).hidden() && !hit(boss, players.get(1), 50), "gone and untouchable");
	tickRaid(helper, 150);
	check(helper, BreathPatches.count() == 3, "all three passes still burn, " + BreathPatches.count());
	tickRaid(helper, 10);
	check(helper, !boss.hasAttached(BossFlight.STATE) && BreathPatches.count() == 3, "landed");
	tickRaid(helper, 57);
	check(helper, BreathPatches.count() == 3, "not yet");
	tickRaid(helper, 4);
	check(helper, BreathPatches.count() == 0, "all at once, three seconds after landing");
	endRaid(helper);
	helper.succeed();
}
```
추가:
- `stormClearsEveryPlacedBlock` — 보스 옆·맵 반대편 끝·`build_height`의 조약돌, 덫, 지뢰, 물이 21 tick 뒤 모두 없음. 맵 기둥과 보급 상자는 그대로, 떨어진 아이템 0, 토벌자는 피해 0이고 속도 그대로.
- `blocksAfterTheStormStopTheBreath` — 21 tick 뒤에 놓은 두 칸 벽은 남고, 바로 뒤 3칸은 피해 0.
- `diveLeavesPlacedBlocks` — 폭풍 뒤 급강하 자리에 놓은 블록이 그대로이고 보스는 옆 바닥에 섬.
- `flightCrossesItsVictim` — 띠가 대상의 발밑을 지나고, 조준을 바꾸면 다음 띠의 방향이 바뀜. 브레스가 지나간 직후까지 가만히 있으면 12, 예고 중 벗어나면 0.
- `flightPicksEveryoneOnce` — 토벌자 3명이면 세 번의 대상이 모두 다름.
- `flightWithNobodyLeft` — 모두 부활 대기 중이어도 끝까지 진행하고 띠는 가운데를 지남(Review Focus 3).
- `twoLanesInTheSecondPhase` — 대상 자리(가운데)는 안전하고 ±4.5칸은 맞음. 급강하 14는 6칸 안만.
- `diveLandsBesideThePillar` — 커서가 기둥이면 옆 바닥(Review Focus 4).
- `phaseWaitsForTheLanding` — 지나가는 동안 50% 아래로 맞으면 착지한 다음 tick에 전환. 마지막 수정이 깨져도 착지 뒤 추락.
- `leavingInTheAir` — 비행 중 접속을 끊고 돌아오면 첨부가 없고 바닥에 있으며 3초 뒤 장판 0(Review Focus 1).
- `flightEndsWithTheRaid` — 비행 중 판이 끝나면 첨부·장판이 없고 원래 월드로 돌아감.

- [ ] **Step 2: 실패 확인**, **Step 3: 서버 구현.** 폭풍은 보이는 고리와 지우는 고리의 반경을 같은 식으로 계산하고, 입자는 바닥에서 바깥으로 흐르게 한다. 비행 중 몸은 지나갈 때만 띠를 따라 높이 9칸으로 움직이고(속도 패킷) 그 밖에는 `focus` 위에 둔다. 먼 이동은 `BossRaid.teleport`. `BreathPatches.tick`은 비행 첨부가 없는데 `hold` 장판이 남아 있으면 스스로 `release`한다(끊김 대비).
- [ ] **Step 4: 클라이언트 테스트.** `RaidClientGameTest`에 드래곤 판 하나를 더해 확인한다: 비행 중 카메라가 전장 가운데에 머묾, 숨은 동안 토벌대 화면에 보스가 그려지지 않음, 지나갈 때 보임, 돌격이 실제 클라이언트에서 기둥을 통과함, 착지 뒤 서버와 클라이언트의 자리가 1칸 안. 따로 새 월드를 만들지 않고 이미 도는 서버를 쓴다.
- [ ] **Step 5: 통과 확인** — 서버와 클라이언트 전체. Expected: 모두 통과.
- [ ] **Step 6: 커밋** — `Ender Dragon: Flight of the End`

### Task 11: 설명창, 임시 그림, 점검, 문서

**Files:** Modify `client/screen/BossDetailScreen.java`, 번역 2개, `gametest/.../raid/RaidSoak.java`, `CLAUDE.md`, 스펙 / Create 임시 그림(`textures/gui/raid/boss/ender_dragon_*`, `sprites/boss/ender_dragon_*`)

- [ ] **Step 1: 실패하는 클라이언트 테스트** — 드래곤 판의 봉인 중 설명창에서: 스킬 5줄, 주황색(3페이즈) 줄 없음, "체력 50%" 하나, 물 ×1.5 표시, 모든 문구가 칸을 넘지 않음(`font.split` 줄 수가 그리는 줄 수 이하인지 검사).
- [ ] **Step 2: 구현.** 페이즈 수가 1이면 `.phase3` 칸과 셋째 상자를 그리지 않고 초록 칸이 두 배 폭을 쓴다. `mayhem.raid.detail.phase2` 제목은 비율을 인자로 받는다. 문구: 특성 "용의 숨결 / 브레스가 지나간 바닥에서 초당 고정 피해 2", 경고 "수정이 모두 깨지면 4초 동안 추락합니다."
- [ ] **Step 3: 임시 그림.** 파성거인 그림을 보라색으로 물들여 복사한다. 계획 3에서 바꾼다.
- [ ] **Step 4: 제외 증강 후보 목록.** 독, 기절처럼 통하지 않는 증강을 뽑아 사용자에게 보여 주고 확인받은 뒤 `excluded_augments`에 넣는다. **확인 전에는 비워 둔다.**
- [ ] **Step 5: 내구 점검.** `RaidSoak`에 `boss=ender_dragon` 인자를 더하고 `.\gradlew.bat runRaidSoak "-Psoak=quick=true,real=0,rounds=3,boss=ender_dragon" --console=plain`. Expected: 3판 완주, `[soak]` 줄의 결전 평균 tick이 파성거인(1.2ms)의 2배 이하. 만든 월드 `run/server/raid_soak`는 끝나고 지운다.
- [ ] **Step 6: 전체 확인** — `build`, 서버·클라이언트 전체 테스트. Expected: 모두 통과.
- [ ] **Step 7: 문서와 커밋.** `CLAUDE.md` 보스전 항목에 페이즈·막힘·장판·고정 피해·비행·폭풍 규칙을 적고, 구현하며 달라진 수치를 스펙에 맞춘다 — `Ender Dragon: details, soak run and docs`
- [ ] **Step 8: 사용자 플레이.** `runClient`로 직접 해 보고 조작감을 확인받는다. 고칠 것이 없으면 계획 2로 넘어간다.
