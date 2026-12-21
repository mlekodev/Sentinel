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
package io.github.mlekodev.sentinel.common.netty;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mlekodev.sentinel.common.limiter.FrameLimiter;
import io.github.mlekodev.sentinel.common.limiter.LimiterSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FrameLimitHandlerTest {

    private final List<FrameLimiter.Verdict> violations = new ArrayList<>();

    private EmbeddedChannel channel() {
        final FrameLimiter limiter = new FrameLimiter(new LimiterSettings(16, 100, 10_000, 1.0), System.nanoTime());
        final EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline().addLast("frame-decoder", new ChannelInboundHandlerAdapter());
        channel.pipeline()
                .addAfter(
                        "frame-decoder",
                        FrameLimitHandler.NAME,
                        new FrameLimitHandler("frame-decoder", limiter, this.violations::add));
        return channel;
    }

    @Test
    void passesFramesWithinLimits() {
        final EmbeddedChannel channel = channel();

        channel.writeInbound(Unpooled.wrappedBuffer(new byte[8]));

        final ByteBuf passed = channel.readInbound();
        assertThat(passed).isNotNull();
        passed.release();
        assertThat(channel.isOpen()).isTrue();
        assertThat(this.violations).isEmpty();
    }

    @Test
    void closesOnOversizedFrameAndReleasesIt() {
        final EmbeddedChannel channel = channel();
        final ByteBuf frame = Unpooled.wrappedBuffer(new byte[64]);

        channel.writeInbound(frame);

        final Object dropped = channel.readInbound();
        assertThat(dropped).isNull();
        assertThat(frame.refCnt()).isZero();
        assertThat(channel.isOpen()).isFalse();
        assertThat(this.violations).hasSize(1).doesNotContain(FrameLimiter.Verdict.ALLOWED);
    }
}
