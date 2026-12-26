package com.mayhem.network;

import com.mayhem.Mayhem;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C: 게임 종료 결과(서버 계산, 표시 전용). 받으면 결과 화면을 연다.
 *
 * @param headline      종료 사유 문구(협동 클리어·개인전 승자·배틀로얄 우승 등)
 * @param durationTicks 진행 시간(RUNNING tick)
 * @param boss          보스전이면 보스 플레이어
 */
public record GameResultPayload(Component headline, boolean battleRoyale, long durationTicks, List<Entry> players, Optional<Boss> boss)
		implements CustomPacketPayload {
	public static final Type<GameResultPayload> TYPE = new Type<>(Mayhem.id("game_result"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GameResultPayload> CODEC = StreamCodec.composite(
			ComponentSerialization.STREAM_CODEC, GameResultPayload::headline,
			ByteBufCodecs.BOOL, GameResultPayload::battleRoyale,
			ByteBufCodecs.VAR_LONG, GameResultPayload::durationTicks,
			Entry.CODEC.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list(256)), GameResultPayload::players,
			ByteBufCodecs.optional(Boss.CODEC), GameResultPayload::boss,
			GameResultPayload::new);

	/** @param id 보스의 종류, health 남은 체력 비율, stage 도달한 강화 단계(0부터) */
	public record Boss(String name, Optional<Identifier> id, float health, int stage) {
		static final StreamCodec<ByteBuf, Boss> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Boss::name,
				ByteBufCodecs.optional(Identifier.STREAM_CODEC), Boss::id,
				ByteBufCodecs.FLOAT, Boss::health,
				ByteBufCodecs.VAR_INT, Boss::stage,
				Boss::new);
	}

	/**
	 * @param level     증강 레벨. 퇴장한 플레이어는 -1(증강 정보 없음)
	 * @param combat    어시스트·플레이어에게 입힌 피해·받은 피해·줄인 피해(2026-12-20)
	 * @param synergies 켜진 시너지(서버 계산, 증강 현황과 같은 형식)
	 * @param job       보스전에서 고른 직업
	 */
	public record Entry(String name, boolean winner, int mobKills, int playerKills, int deaths, int level,
			List<AugmentRosterPayload.Owned> owned, Combat combat, List<AugmentRosterPayload.Synergy> synergies,
			Optional<Identifier> job) {
		public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Entry::name,
				ByteBufCodecs.BOOL, Entry::winner,
				ByteBufCodecs.VAR_INT, Entry::mobKills,
				ByteBufCodecs.VAR_INT, Entry::playerKills,
				ByteBufCodecs.VAR_INT, Entry::deaths,
				ByteBufCodecs.VAR_INT, Entry::level,
				ByteBufCodecs.<ByteBuf, AugmentRosterPayload.Owned, List<AugmentRosterPayload.Owned>>collection(
						ArrayList::new, AugmentRosterPayload.Owned.CODEC, 1024), Entry::owned,
				Combat.CODEC, Entry::combat,
				ByteBufCodecs.<ByteBuf, AugmentRosterPayload.Synergy, List<AugmentRosterPayload.Synergy>>collection(
						ArrayList::new, AugmentRosterPayload.Synergy.CODEC, 256), Entry::synergies,
				ByteBufCodecs.optional(Identifier.STREAM_CODEC), Entry::job,
				Entry::new);

		/** 배틀로얄 결과 열(피해량은 체력 단위, 1 = 하트 반 칸). */
		/** @param dealtLog 입힌 피해 출처별 합계(키 = "분류|id": w 무기·a 증강·s 시너지·e 효과·p 소환수 증강·pe 동물·o 기타)
		 * @param support 다른 플레이어에게 준 회복과 흡수 체력 */
		public record Combat(int assists, float damageDealt, float damageTaken, float damageReduced,
				java.util.Map<String, Float> dealtLog, float support) {
			public static final Combat NONE = new Combat(0, 0F, 0F, 0F, java.util.Map.of(), 0F);
			public static final StreamCodec<ByteBuf, Combat> CODEC = StreamCodec.composite(
					ByteBufCodecs.VAR_INT, Combat::assists,
					ByteBufCodecs.FLOAT, Combat::damageDealt,
					ByteBufCodecs.FLOAT, Combat::damageTaken,
					ByteBufCodecs.FLOAT, Combat::damageReduced,
					ByteBufCodecs.<ByteBuf, String, Float, java.util.Map<String, Float>>map(java.util.HashMap::new,
							ByteBufCodecs.stringUtf8(128), ByteBufCodecs.FLOAT, 256), Combat::dealtLog,
							ByteBufCodecs.FLOAT, Combat::support,
					Combat::new);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
