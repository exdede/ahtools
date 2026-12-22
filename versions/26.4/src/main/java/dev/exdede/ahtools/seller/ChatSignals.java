package dev.exdede.ahtools.seller;

import dev.exdede.ahtools.tracker.SaleParser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads chat for the signals the sell cycle needs: listings are full (park),
 * something sold (a slot freed), the listing went up, the price was refused,
 * the hand was empty, the server wants a pause, and /ah does not exist here.
 * What each of those lines looks like is the {@link ServerProfile}'s business.
 *
 * The lines in the built in profiles were copied from real server output: the
 * price refusals on 2026-08-12, the rest from real chat logs of 2026-07 to
 * 2026-09. Nothing there is guessed, and nothing should be widened without a
 * fresh capture, since a false positive silently changes what the cycle does
 * next.
 *
 * Every pattern is matched against the whole line. Scam bots whisper players
 * on busy servers all day ("Name whispers to you: ..."), so a pattern that
 * matched anywhere in a line would hand any stranger a remote control: one
 * whisper of "price is too high" used to stop the seller outright. Sale and
 * listing lines go through SaleParser, which also checks the buyer is a real
 * player name.
 */
public final class ChatSignals {
    public enum Kind {
        LISTINGS_FULL, SALE, LISTED_OK, INVALID_PRICE,
        CANNOT_SELL_AIR, COOLDOWN, COMMAND_UNAVAILABLE, NONE
    }

    /** Used when the server says "on cooldown" without saying for how long. */
    public static final long DEFAULT_COOLDOWN_TICKS = 60L;

    private ChatSignals() {}

    public static Kind classify(String line) {
        return classify(line, ServerProfile.active());
    }

    public static Kind classify(String line, ServerProfile profile) {
        if (line == null) return Kind.NONE;
        String clean = SaleParser.strip(line);
        if (clean.isEmpty()) return Kind.NONE;
        if (matches(profile.listingsFull(), clean)) return Kind.LISTINGS_FULL;

        SaleParser.ParsedLine parsed = SaleParser.parse(clean, profile);
        if (parsed != null) {
            return parsed.kind() == SaleParser.Kind.LISTED ? Kind.LISTED_OK : Kind.SALE;
        }

        if (matches(profile.invalidPrice(), clean)) return Kind.INVALID_PRICE;
        if (matches(profile.cannotSellAir(), clean)) return Kind.CANNOT_SELL_AIR;
        if (matches(profile.cooldownSeconds(), clean) || matches(profile.cooldownPlain(), clean)) {
            return Kind.COOLDOWN;
        }
        if (matches(profile.commandUnavailable(), clean)) return Kind.COMMAND_UNAVAILABLE;
        return Kind.NONE;
    }

    /** How long a COOLDOWN line asks the client to wait, rounded up to whole ticks. */
    public static long cooldownTicks(String line) {
        return cooldownTicks(line, ServerProfile.active());
    }

    public static long cooldownTicks(String line, ServerProfile profile) {
        Pattern pattern = profile.cooldownSeconds();
        if (pattern == null) return DEFAULT_COOLDOWN_TICKS;
        Matcher matcher = pattern.matcher(SaleParser.strip(line));
        if (!matcher.matches()) return DEFAULT_COOLDOWN_TICKS;
        try {
            return (long) Math.ceil(Double.parseDouble(matcher.group("seconds")) * 20.0);
        }
        catch (NumberFormatException | NullPointerException e) {
            return DEFAULT_COOLDOWN_TICKS;
        }
    }

    private static boolean matches(Pattern pattern, String line) {
        return pattern != null && pattern.matcher(line).matches();
    }
}
