package com.mayhem.mixin;

import com.mayhem.raid.Arena;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** 보스전 전투맵은 월드 설정과 관계없이 어려움이다. 바닐라는 인터페이스의 기본 메서드로 월드 설정을 읽는다. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelRaidDifficultyMixin implements LevelAccessor {
	@Override
	public Difficulty getDifficulty() {
		return Arena.hard((ServerLevel) (Object) this) ? Difficulty.HARD : getLevelData().getDifficulty();
	}
}
