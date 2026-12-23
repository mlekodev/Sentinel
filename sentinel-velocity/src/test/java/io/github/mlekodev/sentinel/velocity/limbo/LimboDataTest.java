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
package io.github.mlekodev.sentinel.velocity.limbo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LimboDataTest {

    @Test
    void bundlesDataForEverySupportedProtocol() {
        for (int protocol = 766; protocol <= 779; protocol++) {
            final LimboData data = LimboData.forProtocol(protocol);
            assertThat(data).as("protocol %d", protocol).isNotNull();
            assertThat(data.indexOf("minecraft:dimension_type", "minecraft:overworld"))
                    .isNotNegative();
        }
    }

    @Test
    void bundlesRegistriesForEveryOlderProtocol() {
        for (final int protocol :
                new int[] {735, 736, 751, 753, 754, 755, 756, 757, 758, 759, 760, 761, 762, 763, 764, 765}) {
            final LegacyRegistries data = LegacyRegistries.forProtocol(protocol);
            assertThat(data).as("protocol %d", protocol).isNotNull();
            assertThat(data.codec()).as("protocol %d", protocol).isNotNull();
        }
        assertThat(LegacyRegistries.forProtocol(47).codec()).isNull();
    }

    @Test
    void keepsTagsOfSyncedAndBuiltInRegistriesOnly() {
        final LimboData data = LimboData.parse(List.of(
                "registry minecraft:enchantment",
                "entry minecraft:mending",
                "registry minecraft:worldgen/structure",
                "entry minecraft:village",
                "tag minecraft:enchantment minecraft:exclusive_set/armor",
                "tag minecraft:item minecraft:enchantable/head_armor",
                "tag minecraft:worldgen/structure minecraft:village"));

        assertThat(data.tagsFor(Set.of("minecraft:enchantment")))
                .containsOnlyKeys("minecraft:enchantment", "minecraft:item");
    }

    @Test
    void the1214DataHasTheTagsTheClientMissed() {
        final LimboData data = LimboData.forProtocol(769);
        assertThat(data).isNotNull();
        assertThat(data.tagsFor(Set.of("minecraft:enchantment", "minecraft:worldgen/biome")))
                .containsKeys("minecraft:enchantment", "minecraft:worldgen/biome", "minecraft:item")
                .doesNotContainKey("minecraft:worldgen/structure");
    }
}
