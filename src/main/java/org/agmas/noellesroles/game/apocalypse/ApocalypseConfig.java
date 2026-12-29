package org.agmas.noellesroles.game.apocalypse;

public final class ApocalypseConfig {
    public int act1RequiredSeals = 4;
    public int act1FallbackAwakenings = 6;
    public int act1FallbackSeals = 3;
    public int act2RequiredSeals = 2;
    public float act2HostWeightBoost = 1.5F;
    public int act2RevelationChance = 2500;
    public int act2InscribedRevelationChance = 1500;
    public int act2SoulCallChance = 10000;
    public int act2TrialStartDelaySeconds = 120;
    public boolean act2AmbientOmenEnabled = true;
    public boolean seventhSealAllowChangeVote = false;
    public int judgementWinMinKills = 3;
    public float judgementWinKillPercent = 0.5F;
    public int seventhSealDefeatBufferSeconds = 10;
    public int seventhSealBufferSeconds = 20;

    boolean firstActComplete(int seals, int awakenings) {
        return seals >= act1RequiredSeals || (awakenings >= act1FallbackAwakenings && seals >= act1FallbackSeals);
    }

    boolean secondActComplete(int seals, int awakenings) {
        return seals >= act2RequiredSeals;
    }

    public int whiteKills = 3;
    public int whiteResonanceKills = 1;
    public int whiteSimultaneousPoison = 2;
    public int whiteTrialSeconds = 10;
    public int whiteResonanceSeconds = 5;
    public int whiteStartingArrows = 4;
    public int whiteArrowPrice = 60;
    public int whiteArrowPack = 1;
    public int whiteBowCooldownSeconds = 16;
    public int whiteMarkSeconds = 30;
    public int whiteMistSeconds = 30;
    public double whiteMistRadius = 4.5;
    public double whiteMistExposureSeconds = 2.5;
    public int whitePulseCooldownSeconds = 40;
    public double whitePulseRadius = 5.5;
    public int whitePulseReductionSeconds = 15;
    public int whiteKnightSlowSeconds = 3;

    public int redHeals = 2;
    public int redBalance = 600;
    public int redSurvivorPercent = 40;
    public int redSacrifice = 300;
    public int redTrialSeconds = 5;
    public int redResonanceHeals = 1;
    public int redResonanceBalance = 350;
    public int redResonanceSacrifice = 150;
    public int redResonanceSeconds = 3;
    public int redSwordCooldownSeconds = 14;
    public int redBountyCost = 100;
    public int redBountyCooldownSeconds = 30;
    public int redBountySeconds = 45;
    public int redBountyHighlightSeconds = 10;
    public int redBountyReward = 150;
    public int redKnightBountyReward = 300;
    public int redBountyRefund = 100;
    public int redBountyPenalty = 200;
    public int redBountyPenaltySeconds = 6;
    public int redRageCost = 50;
    public int redRageCooldownSeconds = 35;
    public int redRageSeconds = 10;

    public int blackUniqueMinimum = 3;
    public int blackUniqueMaximum = 6;
    public int blackUniqueBelowVictory = 2;
    public int blackHeld = 4;
    public int blackResonanceHeld = 2;
    public int blackTrialSeconds = 30;
    public int blackResonanceSeconds = 15;
    public int blackHeartbeatSeconds = 3;
    public int blackDigestSeconds = 25;
    public int blackDigestWarningSeconds = 8;
    public int blackDigestReductionSeconds = 12;
    public int blackDevourCooldownSeconds = 12;
    public int blackScavengeCooldownSeconds = 6;
    public int blackMaximumTemporaryShields = 2;
    public int blackDigestSpeedSeconds = 8;
    public int blackVictoryTarget = 0;
    public double blackDevourRange = 3.5;
    public double blackScavengeRange = 3.5;
    public double blackAuraRadius = 8.0;
    public float blackAuraMoodLossPerSecond = 0.015F;
    public float blackAuraStaminaRecovery = 0.15F;

    public int paleRevives = 1;
    public int paleCorpses = 6;
    public int paleResonanceCorpses = 3;
    public int paleTrialSeconds = 8;
    public int paleResonanceSeconds = 5;
    public int paleMaximumSoulfire = 6;
    public double paleSpeedPerSoul = 0.04;
    public double paleCooldownReductionPerSoul = 0.06;
    public double paleKnockbackResistance = 0.55;
    public int paleKillSpeedSeconds = 3;
    public int paleScytheCooldownSeconds = 16;
    public int paleHookCooldownSeconds = 14;
    public double paleHookRange = 12.0;
    public double paleHookSlowSeconds = 2.5;
    public int paleHookDarknessSeconds = 2;
    public int paleReapCooldownSeconds = 26;
    public int paleReapReductionSeconds = 5;
    public int paleReapSpeedSeconds = 4;
    public double paleReapRange = 8.0;
    public double paleReapAutoRange = 7.0;
    public int paleSoulburnSpeedSeconds = 5;

    void normalizePaleSettings() {
        paleKnockbackResistance = positive(paleKnockbackResistance, 0.55);
        paleHookRange = positive(paleHookRange, 12.0);
        paleHookSlowSeconds = positive(paleHookSlowSeconds, 2.5);
        paleReapAutoRange = positive(paleReapAutoRange, 7.0);
        if (paleKillSpeedSeconds <= 0) paleKillSpeedSeconds = 3;
        if (paleHookCooldownSeconds <= 0) paleHookCooldownSeconds = 14;
        if (paleHookDarknessSeconds <= 0) paleHookDarknessSeconds = 2;
        if (paleSoulburnSpeedSeconds <= 0) paleSoulburnSpeedSeconds = 5;
    }

    private static double positive(double value, double fallback) {
        return Double.isFinite(value) && value > 0 ? value : fallback;
    }

    public double ritualCorpseRange = 3.0;
    public int soulDeaths = 3, soulGold = 300;
    public int soulResonanceDeaths = 3, soulResonanceGold = 300;
    public double soulHighlightRange = 12.0;
    public double soulBellExposeRange = 20.0;

    void normalizeAct2Settings() {
        if (act2InscribedRevelationChance <= 0) act2InscribedRevelationChance = 1500;
        if (act2SoulCallChance <= 0) act2SoulCallChance = 10000;
        if (act2TrialStartDelaySeconds <= 0) act2TrialStartDelaySeconds = 120;
        soulHighlightRange = positive(soulHighlightRange, 12.0);
        soulBellExposeRange = positive(soulBellExposeRange, 20.0);
    }

    public int judgeKills = 2, judgeSurvivorPercent = 70, judgeTrialSeconds = 4;
    public int judgeBaseTimeSeconds = 90;
    public int judgeTimePerTargetSeconds = 8;
    public int judgeMinTimeSeconds = 110;
    public int judgeMaxTimeSeconds = 180;
    public int judgeWarrantKillBonusSeconds = 8;
    public int reviveCost = 150, reviveLimit = 3, reviveCooldownSeconds = 55, reviveTicks = 70;
    public int sanctuaryCooldownSeconds = 45, sanctuarySeconds = 12, waveCooldownSeconds = 14;
    public int courtCooldownSeconds = 26, courtMaxTargets = 3, courtSilenceTicks = 70;
    public double courtRange = 16.0, courtPerimeterRange = 10.0;
    public int judgementCooldownSeconds = 8, judgementKillCooldownReductionSeconds = 4;
    public double judgementRange = 28.0;
    public int judgementAwakeningShields = 3, judgementMaxTemporaryShields = 2;
    public double judgementBaseSpeedBonus = 0.12, judgementDominanceSpeedBonus = 0.04, judgementKnockbackResistance = 0.35;
    public int trumpetSeconds = 65;
    public int exposureSeconds = 6;
    public int awakeningShieldLayers = 2;
    public double knightBaseSpeedBonus = 0.08;
    public int temporaryShieldSeconds = 25;
}
