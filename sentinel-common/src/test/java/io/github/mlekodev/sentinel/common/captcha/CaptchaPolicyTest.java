/*
 * Sentinel — modern antibot for Paper.
 * Copyright (C) 2026 mlekodev
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.mlekodev.sentinel.common.captcha;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.common.config.SentinelConfig;
import org.junit.jupiter.api.Test;

class CaptchaPolicyTest {

    private static SentinelConfig.Captcha config(final SentinelConfig.Captcha.Mode mode) {
        final SentinelConfig.Captcha config = new SentinelConfig.Captcha();
        config.mode = mode;
        config.suspiciousThreshold = 0.3;
        return config;
    }

    @Test
    void neverAndAlwaysIgnoreRisk() {
        assertThat(CaptchaPolicy.required(config(SentinelConfig.Captcha.Mode.NEVER), 1.0, true))
                .isFalse();
        assertThat(CaptchaPolicy.required(config(SentinelConfig.Captcha.Mode.ALWAYS), 0.0, false))
                .isTrue();
    }

    @Test
    void attackModeOnlyDuringAttacks() {
        final SentinelConfig.Captcha config = config(SentinelConfig.Captcha.Mode.ATTACK);
        assertThat(CaptchaPolicy.required(config, 0.9, false)).isFalse();
        assertThat(CaptchaPolicy.required(config, 0.0, true)).isTrue();
    }

    @Test
    void suspiciousUsesTheThresholdOrAnAttack() {
        final SentinelConfig.Captcha config = config(SentinelConfig.Captcha.Mode.SUSPICIOUS);
        assertThat(CaptchaPolicy.required(config, 0.29, false)).isFalse();
        assertThat(CaptchaPolicy.required(config, 0.3, false)).isTrue();
        assertThat(CaptchaPolicy.required(config, 0.0, true)).isTrue();
    }

    @Test
    void defaultsAreTheStrictest() {
        final SentinelConfig.Captcha defaults = new SentinelConfig.Captcha();
        assertThat(defaults.mode).isEqualTo(SentinelConfig.Captcha.Mode.ALWAYS);
        assertThat(CaptchaPolicy.required(defaults, 0.0, false)).isTrue();
        assertThat(CaptchaPolicy.difficulty(defaults, 0.0, false)).isEqualTo(1.0);
    }

    @Test
    void minimumDifficultyIsAFloor() {
        final SentinelConfig.Captcha config = config(SentinelConfig.Captcha.Mode.ALWAYS);
        config.minDifficulty = 0.0;
        assertThat(CaptchaPolicy.difficulty(config, 0.0, false)).isEqualTo(CaptchaPolicy.difficulty(0.0, false));
        config.minDifficulty = 0.9;
        assertThat(CaptchaPolicy.difficulty(config, 0.0, false)).isEqualTo(0.9);
    }

    @Test
    void difficultyGrowsWithRiskAndAttackAndStaysInRange() {
        assertThat(CaptchaPolicy.difficulty(0.0, false)).isLessThan(CaptchaPolicy.difficulty(0.6, false));
        assertThat(CaptchaPolicy.difficulty(0.6, false)).isLessThan(CaptchaPolicy.difficulty(0.6, true));
        assertThat(CaptchaPolicy.difficulty(5.0, true)).isEqualTo(1.0);
        assertThat(CaptchaPolicy.difficulty(-1.0, false)).isBetween(0.0, 1.0);
    }
}
