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
package io.github.mlekodev.sentinel.common.limbo;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.chat.ChatTypes;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessageLegacy;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_16;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.nbt.NBTInt;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMapData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import io.github.mlekodev.sentinel.api.captcha.CaptchaChallenge;
import io.github.mlekodev.sentinel.api.captcha.CaptchaGenerator;
import io.github.mlekodev.sentinel.api.captcha.CaptchaStyle;
import io.github.mlekodev.sentinel.common.captcha.LookAlikes;
import io.github.mlekodev.sentinel.common.concurrent.Background;
import io.netty.channel.Channel;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jspecify.annotations.Nullable;

/**
 * Shows a map captcha inside the limbo and checks the answers a player types in chat.
 *
 * <p>The map is put in the first hotbar slot; animated challenges are replayed frame by frame. Chat messages
 * never reach the server. A wrong answer draws a completely new challenge, so retrying the same image is
 * pointless. Challenges render off the network thread; everything else runs on the channel's event loop.
 */
public final class CaptchaStage {

    /**
     * Renders captchas off the event loops. Its own bounded pool, not the JVM-wide common pool the server and other
     * plugins share: during an attack a full queue fails the new session instead of growing without limit.
     */
    private static final ExecutorService RENDERER = new ThreadPoolExecutor(
            Math.max(1, Runtime.getRuntime().availableProcessors() / 2),
            Math.max(1, Runtime.getRuntime().availableProcessors() / 2),
            30,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1024),
            Background.daemonThreads("Sentinel Captcha"),
            new ThreadPoolExecutor.AbortPolicy());

    /** Receives the outcome; called on the event loop, at most once. */
    public interface Listener {
        void solved();

        void failed(String reason);

        void error(RuntimeException error);
    }

    private static final SecureRandom SEEDS = new SecureRandom();

    /** Index of the first hotbar slot in the player inventory container. */
    private static final int HOTBAR_CONTAINER_SLOT = 36;
    /** The sender of messages that come from the server, not a player. */
    private static final java.util.UUID NO_SENDER = new java.util.UUID(0, 0);

    /** Keeps the client from timing out while the player reads the map. */
    private static final long KEEP_ALIVE_MILLIS = 10_000;

    private final LimboHost plugin;
    private final User user;
    private final Channel channel;
    private final String locale;
    private final double difficulty;
    private final List<CaptchaGenerator> generators;
    private final Listener listener;
    /** Fits 16 bits: clients up to 1.12 read it from the item's damage value, a short. */
    private final int mapId = 1 + SEEDS.nextInt(Short.MAX_VALUE);

    private int attemptsLeft;
    private int generation;
    private int frame;
    private boolean finished;
    private @Nullable CaptchaChallenge challenge;
    private @Nullable ScheduledFuture<?> animation;
    private @Nullable ScheduledFuture<?> keepAlive;

    public CaptchaStage(
            final LimboHost plugin,
            final User user,
            final Channel channel,
            final String locale,
            final double difficulty,
            final List<CaptchaGenerator> generators,
            final Listener listener) {
        if (generators.isEmpty()) {
            throw new IllegalArgumentException("no captcha generators");
        }
        this.plugin = plugin;
        this.user = user;
        this.channel = channel;
        this.locale = locale;
        this.difficulty = difficulty;
        this.generators = List.copyOf(generators);
        this.listener = listener;
    }

    /** Returns the registered generators of every family enabled in the config. */
    public static List<CaptchaGenerator> available(final LimboHost plugin) {
        final List<CaptchaGenerator> found = new ArrayList<>();
        for (final String id : plugin.sentinelConfig().captcha.families) {
            plugin.captchas().get(id).ifPresent(found::add);
        }
        return found;
    }

    public void start() {
        this.attemptsLeft = Math.max(1, this.plugin.sentinelConfig().captcha.attempts);
        final ItemStack map = mapItem(this.user.getClientVersion(), this.mapId);
        if (LegacyMapSlot.needed(this.user.getClientVersion())) {
            this.user.sendPacketSilently(
                    new LegacyMapSlot(this.user.getClientVersion(), HOTBAR_CONTAINER_SLOT, this.mapId));
        } else {
            this.user.sendPacketSilently(new WrapperPlayServerSetSlot(0, 0, HOTBAR_CONTAINER_SLOT, map));
        }
        this.user.sendPacketSilently(new WrapperPlayServerHeldItemChange(0));
        this.keepAlive = this.channel
                .eventLoop()
                .scheduleAtFixedRate(
                        () -> this.user.sendPacketSilently(new WrapperPlayServerKeepAlive(SEEDS.nextLong())),
                        KEEP_ALIVE_MILLIS,
                        KEEP_ALIVE_MILLIS,
                        TimeUnit.MILLISECONDS);
        next();
    }

    /** Handles a play packet from the client; only chat messages matter. */
    public void onPacket(final PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.CHAT_MESSAGE) {
            answer(new WrapperPlayClientChatMessage(event).getMessage());
        }
    }

    /** Stops animations and keep-alives; idempotent. */
    public void stop() {
        this.finished = true;
        stopAnimation();
        if (this.keepAlive != null) {
            this.keepAlive.cancel(false);
            this.keepAlive = null;
        }
    }

    private void answer(final String input) {
        final CaptchaChallenge current = this.challenge;
        if (this.finished || current == null) {
            return;
        }
        if (LookAlikes.matches(current, input)) {
            stop();
            this.listener.solved();
            return;
        }
        if (--this.attemptsLeft <= 0) {
            stop();
            this.listener.failed("captcha-failed");
            return;
        }
        chat(this.plugin.render(
                this.locale,
                "captcha.attempts-left",
                Placeholder.unparsed("attempts", String.valueOf(this.attemptsLeft))));
        next();
    }

    private void next() {
        stopAnimation();
        this.challenge = null;
        final int expected = ++this.generation;
        final CaptchaGenerator generator = this.generators.get(SEEDS.nextInt(this.generators.size()));
        final CaptchaStyle style = new CaptchaStyle(this.plugin.captchaSeed().current(), this.difficulty);
        final long seed = SEEDS.nextLong();
        CompletableFuture<CaptchaChallenge> render;
        try {
            render = CompletableFuture.supplyAsync(
                    () -> generator.generate(style, new SplittableRandom(seed)), RENDERER);
        } catch (final java.util.concurrent.RejectedExecutionException saturated) {
            render = CompletableFuture.failedFuture(saturated);
        }
        render.whenComplete((generated, error) -> this.channel.eventLoop().execute(() -> {
            if (this.finished || expected != this.generation) {
                return;
            }
            try {
                if (error != null) {
                    throw new IllegalStateException("captcha generator " + generator.id() + " failed", error);
                }
                show(generated);
            } catch (final RuntimeException failure) {
                stop();
                this.listener.error(failure);
            }
        }));
    }

    private void show(final CaptchaChallenge generated) {
        this.challenge = generated;
        this.frame = 0;
        sendFrame(generated);
        chat(prompt(generated));
        if (generated.frames().size() > 1) {
            final long period = generated.frameDelayTicks() * 50L;
            this.animation =
                    this.channel.eventLoop().scheduleAtFixedRate(this::advance, period, period, TimeUnit.MILLISECONDS);
        }
    }

    private void advance() {
        final CaptchaChallenge current = this.challenge;
        if (this.finished || current == null) {
            return;
        }
        this.frame = (this.frame + 1) % current.frames().size();
        sendFrame(current);
    }

    private void sendFrame(final CaptchaChallenge current) {
        // Multi-canvas challenges are not produced yet; only the first canvas is shown.
        final byte[] canvas = current.frames().get(this.frame).get(0);
        final int size = CaptchaChallenge.MAP_SIZE;
        if (this.user.getClientVersion().isOlderThan(ClientVersion.V_1_8)) {
            for (int column = 0; column < size; column++) {
                this.user.sendPacketSilently(new LegacyMapColumn(this.mapId, canvas, size, column));
            }
            return;
        }
        this.user.sendPacketSilently(
                new WrapperPlayServerMapData(this.mapId, (byte) 0, false, true, List.of(), size, size, 0, 0, canvas));
    }

    private Component prompt(final CaptchaChallenge current) {
        final List<TagResolver> resolvers = new ArrayList<>();
        // Argument values are translation keys (for example a colour name) resolved in the player's language.
        current.promptArgs()
                .forEach((name, value) ->
                        resolvers.add(Placeholder.component(name, this.plugin.render(this.locale, value))));
        return this.plugin.render(this.locale, current.promptKey(), resolvers.toArray(TagResolver[]::new));
    }

    private void chat(final Component message) {
        if (this.user.getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_19)) {
            this.user.sendPacketSilently(new WrapperPlayServerSystemChatMessage(false, message));
        } else {
            // System chat only exists since 1.19; older clients read the classic chat packet, with a sender since 1.16.
            this.user.sendPacketSilently(new WrapperPlayServerChatMessage(
                    this.user.getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_16)
                            ? new ChatMessage_v1_16(message, ChatTypes.SYSTEM, NO_SENDER)
                            : new ChatMessageLegacy(message, ChatTypes.SYSTEM)));
        }
    }

    /**
     * The filled map showing canvas {@code mapId}. Each era of clients reads the map id from a different place:
     * the durability up to 1.12, the "map" NBT tag on 1.13-1.20.4, the item component since 1.20.5.
     */
    static ItemStack mapItem(final ClientVersion version, final int mapId) {
        final ItemStack.Builder builder =
                ItemStack.builder().type(ItemTypes.FILLED_MAP).amount(1);
        if (version.isOlderThan(ClientVersion.V_1_13)) {
            builder.legacyData(mapId);
        } else if (version.isOlderThan(ClientVersion.V_1_20_5)) {
            builder.nbt("map", new NBTInt(mapId));
        } else {
            builder.component(ComponentTypes.MAP_ID, mapId);
        }
        return builder.build();
    }

    private void stopAnimation() {
        if (this.animation != null) {
            this.animation.cancel(false);
            this.animation = null;
        }
    }
}
