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
package io.github.mlekodev.sentinel.common.network;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * Immutable set of IP ranges, each carrying a non-negative {@code int} value.
 *
 * <p>Ranges live in parallel primitive arrays sorted by start address (IPv4 as unsigned {@code
 * int}, IPv6 as two unsigned {@code long}s), so a lookup is one binary search with no allocation
 * besides the address bytes.
 */
public final class RangeIndex {

    /** Returned by {@link #find(InetAddress)} when no range contains the address. */
    public static final int NOT_FOUND = -1;

    private final int[] v4Start;
    private final int[] v4End;
    private final int[] v4Value;
    private final long[] v6StartHi;
    private final long[] v6StartLo;
    private final long[] v6EndHi;
    private final long[] v6EndLo;
    private final int[] v6Value;

    private RangeIndex(final List<Builder.V4> v4, final List<Builder.V6> v6) {
        this.v4Start = new int[v4.size()];
        this.v4End = new int[v4.size()];
        this.v4Value = new int[v4.size()];
        for (int i = 0; i < v4.size(); i++) {
            final Builder.V4 range = v4.get(i);
            this.v4Start[i] = (int) range.start();
            this.v4End[i] = (int) range.end();
            this.v4Value[i] = range.value();
        }
        this.v6StartHi = new long[v6.size()];
        this.v6StartLo = new long[v6.size()];
        this.v6EndHi = new long[v6.size()];
        this.v6EndLo = new long[v6.size()];
        this.v6Value = new int[v6.size()];
        for (int i = 0; i < v6.size(); i++) {
            final Builder.V6 range = v6.get(i);
            this.v6StartHi[i] = range.startHi();
            this.v6StartLo[i] = range.startLo();
            this.v6EndHi[i] = range.endHi();
            this.v6EndLo[i] = range.endLo();
            this.v6Value[i] = range.value();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static RangeIndex empty() {
        return new RangeIndex(List.of(), List.of());
    }

    /** Returns the value of the range containing {@code address}, or {@link #NOT_FOUND}. */
    public int find(final InetAddress address) {
        final byte[] bytes = address.getAddress();
        return bytes.length == 4 ? findV4(toInt(bytes)) : findV6(toLong(bytes, 0), toLong(bytes, 8));
    }

    public boolean contains(final InetAddress address) {
        return find(address) != NOT_FOUND;
    }

    public int size() {
        return this.v4Start.length + this.v6StartHi.length;
    }

    private int findV4(final int ip) {
        int low = 0;
        int high = this.v4Start.length - 1;
        int candidate = -1;
        while (low <= high) {
            final int mid = (low + high) >>> 1;
            if (Integer.compareUnsigned(this.v4Start[mid], ip) <= 0) {
                candidate = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return candidate >= 0 && Integer.compareUnsigned(ip, this.v4End[candidate]) <= 0
                ? this.v4Value[candidate]
                : NOT_FOUND;
    }

    private int findV6(final long hi, final long lo) {
        int low = 0;
        int high = this.v6StartHi.length - 1;
        int candidate = -1;
        while (low <= high) {
            final int mid = (low + high) >>> 1;
            if (compare(this.v6StartHi[mid], this.v6StartLo[mid], hi, lo) <= 0) {
                candidate = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return candidate >= 0 && compare(hi, lo, this.v6EndHi[candidate], this.v6EndLo[candidate]) <= 0
                ? this.v6Value[candidate]
                : NOT_FOUND;
    }

    static int compare(final long aHi, final long aLo, final long bHi, final long bLo) {
        final int high = Long.compareUnsigned(aHi, bHi);
        return high != 0 ? high : Long.compareUnsigned(aLo, bLo);
    }

    static int toInt(final byte[] bytes) {
        return (bytes[0] & 0xFF) << 24 | (bytes[1] & 0xFF) << 16 | (bytes[2] & 0xFF) << 8 | (bytes[3] & 0xFF);
    }

    static long toLong(final byte[] bytes, final int offset) {
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = value << 8 | (bytes[offset + i] & 0xFFL);
        }
        return value;
    }

    /** Collects ranges; single use. */
    public static final class Builder {

        private record V4(long start, long end, int value) {}

        private record V6(long startHi, long startLo, long endHi, long endLo, int value) {}

        private final List<V4> v4 = new ArrayList<>();
        private final List<V6> v6 = new ArrayList<>();

        private Builder() {}

        /** Adds an inclusive range; both ends must be the same address family. */
        public Builder addRange(final InetAddress start, final InetAddress end, final int value) {
            checkValue(value);
            final byte[] s = start.getAddress();
            final byte[] e = end.getAddress();
            if (s.length != e.length) {
                throw new IllegalArgumentException("range mixes IPv4 and IPv6: " + start + " - " + end);
            }
            if (s.length == 4) {
                final long from = Integer.toUnsignedLong(toInt(s));
                final long to = Integer.toUnsignedLong(toInt(e));
                if (from > to) {
                    throw new IllegalArgumentException("range start after end: " + start + " - " + end);
                }
                this.v4.add(new V4(from, to, value));
            } else {
                final long sHi = toLong(s, 0);
                final long sLo = toLong(s, 8);
                final long eHi = toLong(e, 0);
                final long eLo = toLong(e, 8);
                if (compare(sHi, sLo, eHi, eLo) > 0) {
                    throw new IllegalArgumentException("range start after end: " + start + " - " + end);
                }
                this.v6.add(new V6(sHi, sLo, eHi, eLo, value));
            }
            return this;
        }

        /**
         * Adds a CIDR range such as {@code 10.0.0.0/8} or {@code 2001:db8::/32}. A bare address is
         * a single-address range.
         *
         * @throws IllegalArgumentException if {@code cidr} is not a valid range
         */
        public Builder addCidr(final String cidr, final int value) {
            checkValue(value);
            final String text = cidr.strip();
            final int slash = text.indexOf('/');
            final InetAddress base = Addresses.parseLiteral(slash < 0 ? text : text.substring(0, slash))
                    .orElseThrow(() -> new IllegalArgumentException("not an IP range: " + cidr));
            final byte[] bytes = base.getAddress();
            final int bits = bytes.length * 8;
            final int prefix;
            if (slash < 0) {
                prefix = bits;
            } else {
                try {
                    prefix = Integer.parseInt(text.substring(slash + 1));
                } catch (final NumberFormatException exception) {
                    throw new IllegalArgumentException("not an IP range: " + cidr, exception);
                }
            }
            if (prefix < 0 || prefix > bits) {
                throw new IllegalArgumentException("prefix out of range: " + cidr);
            }

            if (bytes.length == 4) {
                final int mask = prefix == 0 ? 0 : -1 << (32 - prefix);
                final int start = toInt(bytes) & mask;
                this.v4.add(new V4(Integer.toUnsignedLong(start), Integer.toUnsignedLong(start | ~mask), value));
            } else {
                final long hiMask = prefix == 0 ? 0 : prefix >= 64 ? -1L : -1L << (64 - prefix);
                final long loMask = prefix <= 64 ? 0 : -1L << (128 - prefix);
                final long hi = toLong(bytes, 0) & hiMask;
                final long lo = toLong(bytes, 8) & loMask;
                this.v6.add(new V6(hi, lo, hi | ~hiMask, lo | ~loMask, value));
            }
            return this;
        }

        /**
         * Builds the index.
         *
         * @param merge join overlapping and adjacent ranges, keeping the first range's value. Use it
         *     for membership sets. Without it, a range overlapping an earlier one is dropped, which
         *     keeps lookups correct for tables whose ranges should never overlap, such as ASN data.
         */
        public RangeIndex build(final boolean merge) {
            this.v4.sort((a, b) -> Long.compare(a.start(), b.start()));
            this.v6.sort((a, b) -> compare(a.startHi(), a.startLo(), b.startHi(), b.startLo()));
            return merge
                    ? new RangeIndex(mergeV4(this.v4), mergeV6(this.v6))
                    : new RangeIndex(disjointV4(this.v4), disjointV6(this.v6));
        }

        /** Keeps each range only if it starts after the end of the last kept one. */
        private static List<V4> disjointV4(final List<V4> sorted) {
            final List<V4> out = new ArrayList<>(sorted.size());
            for (final V4 range : sorted) {
                if (out.isEmpty() || range.start() > out.get(out.size() - 1).end()) {
                    out.add(range);
                }
            }
            return out;
        }

        private static List<V6> disjointV6(final List<V6> sorted) {
            final List<V6> out = new ArrayList<>(sorted.size());
            for (final V6 range : sorted) {
                final V6 last = out.isEmpty() ? null : out.get(out.size() - 1);
                if (last == null || compare(range.startHi(), range.startLo(), last.endHi(), last.endLo()) > 0) {
                    out.add(range);
                }
            }
            return out;
        }

        private static List<V4> mergeV4(final List<V4> sorted) {
            final List<V4> out = new ArrayList<>();
            V4 current = null;
            for (final V4 range : sorted) {
                if (current != null && range.start() <= current.end() + 1) {
                    current = new V4(current.start(), Math.max(current.end(), range.end()), current.value());
                } else {
                    if (current != null) {
                        out.add(current);
                    }
                    current = range;
                }
            }
            if (current != null) {
                out.add(current);
            }
            return out;
        }

        private static List<V6> mergeV6(final List<V6> sorted) {
            final List<V6> out = new ArrayList<>();
            V6 current = null;
            for (final V6 range : sorted) {
                if (current != null && touches(current, range)) {
                    final boolean extends_ =
                            compare(range.endHi(), range.endLo(), current.endHi(), current.endLo()) > 0;
                    current = extends_
                            ? new V6(
                                    current.startHi(), current.startLo(), range.endHi(), range.endLo(), current.value())
                            : current;
                } else {
                    if (current != null) {
                        out.add(current);
                    }
                    current = range;
                }
            }
            if (current != null) {
                out.add(current);
            }
            return out;
        }

        /** Whether {@code next} (sorted after {@code current}) overlaps or directly follows it. */
        private static boolean touches(final V6 current, final V6 next) {
            if (compare(next.startHi(), next.startLo(), current.endHi(), current.endLo()) <= 0) {
                return true;
            }
            if (current.endHi() == -1L && current.endLo() == -1L) {
                return true;
            }
            final long lo = current.endLo() + 1;
            final long hi = lo == 0 ? current.endHi() + 1 : current.endHi();
            return next.startHi() == hi && next.startLo() == lo;
        }

        private static void checkValue(final int value) {
            if (value < 0) {
                throw new IllegalArgumentException("values must be non-negative");
            }
        }
    }
}
