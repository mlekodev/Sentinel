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
 * Checks every raw frame right after the platform's frame splitter, before decompression, ViaVersion and
 * packet decoding. A violating connection is closed without decoding anything.
 */
public final class FrameLimitHandler extends ChannelInboundHandlerAdapter {

    public static final String NAME = "sentinel-limiter";

    /** The frame splitter this handler sits behind ({@code splitter} on Paper, {@code frame-decoder} on Velocity). */
    private final String anchor;

    private final FrameLimiter limiter;
    private final Consumer<Verdict> onViolation;
    private boolean closed;

    public FrameLimitHandler(final String anchor, final FrameLimiter limiter, final Consumer<Verdict> onViolation) {
        this.anchor = anchor;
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
        // On Paper, enabling compression inserts "decompress" directly after the splitter, which would put
        // it in front of us. Move back so we keep seeing compressed frames.
        if (event instanceof final Enum<?> constant && constant.name().equals("COMPRESSION_THRESHOLD_SET")) {
            reposition(ctx.pipeline());
        }
    }

    private void reposition(final ChannelPipeline pipeline) {
        final List<String> names = pipeline.names();
        final int splitter = names.indexOf(this.anchor);
        if (splitter < 0
                || (splitter + 1 < names.size() && names.get(splitter + 1).equals(NAME))) {
            return;
        }
        // Netty refuses to re-add a non-sharable handler instance, so hand our state to a new one.
        pipeline.remove(this);
        pipeline.addAfter(this.anchor, NAME, new FrameLimitHandler(this.anchor, this.limiter, this.onViolation));
    }
}
