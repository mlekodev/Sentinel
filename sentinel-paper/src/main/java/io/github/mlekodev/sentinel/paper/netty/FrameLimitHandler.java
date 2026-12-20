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
package io.github.mlekodev.sentinel.paper.netty;

import io.github.mlekodev.sentinel.common.limiter.FrameLimiter;
import io.github.mlekodev.sentinel.common.limiter.FrameLimiter.Verdict;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.util.ReferenceCountUtil;
import java.util.List;
import java.util.function.Consumer;

/**
 * Checks every raw frame right after the frame splitter, before decompression, ViaVersion and
 * packet decoding. A violating connection is closed without decoding anything.
 */
final class FrameLimitHandler extends ChannelInboundHandlerAdapter {

    static final String NAME = "sentinel-limiter";
    static final String SPLITTER = "splitter";

    private final FrameLimiter limiter;
    private final Consumer<Verdict> onViolation;
    private boolean closed;

    FrameLimitHandler(final FrameLimiter limiter, final Consumer<Verdict> onViolation) {
        this.limiter = limiter;
        this.onViolation = onViolation;
    }

    @Override
    public void channelRead(final ChannelHandlerContext ctx, final Object msg) {
        if (this.closed) {
            ReferenceCountUtil.release(msg);
            return;
        }
        if (msg instanceof final ByteBuf frame) {
            final Verdict verdict = this.limiter.check(frame.readableBytes(), System.nanoTime());
            if (verdict != Verdict.ALLOWED) {
                this.closed = true;
                ReferenceCountUtil.release(msg);
                ctx.channel().config().setAutoRead(false);
                ctx.channel().close();
                this.onViolation.accept(verdict);
                return;
            }
        }
        ctx.fireChannelRead(msg);
    }

    @Override
    public void userEventTriggered(final ChannelHandlerContext ctx, final Object event) {
        ctx.fireUserEventTriggered(event);
        // Enabling compression inserts "decompress" directly after the splitter, which would put
        // it in front of us. Move back so we keep seeing compressed frames.
        if (event instanceof final Enum<?> constant && constant.name().equals("COMPRESSION_THRESHOLD_SET")) {
            reposition(ctx.pipeline());
        }
    }

    private void reposition(final ChannelPipeline pipeline) {
        final List<String> names = pipeline.names();
        final int splitter = names.indexOf(SPLITTER);
        if (splitter < 0
                || (splitter + 1 < names.size() && names.get(splitter + 1).equals(NAME))) {
            return;
        }
        // Netty refuses to re-add a non-sharable handler instance, so hand our state to a new one.
        pipeline.remove(this);
        pipeline.addAfter(SPLITTER, NAME, new FrameLimitHandler(this.limiter, this.onViolation));
    }
}
