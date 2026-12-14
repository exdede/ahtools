package dev.exdede.ahtools.tracker;

import dev.exdede.ahtools.seller.ServerProfile;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Classifies one chat line into a money event, using the patterns of a
 * {@link ServerProfile}. The built in profiles were captured verbatim from
 * real server output on 2026-08-16 and are deliberately narrow: an
 * unrecognized line is worth nothing, but a wrongly recognized one puts fake
 * money in the ledger.
 *
 *   "Olrun bought your Map for $9K"          per-listing sale
 *   ".splxy67 bought your Map for $12K"      names may start with a dot
 *   "You earned $23K from auction"           offline aggregate, no item (DonutSMP preset)
 *   "You listed 8 Map for $ 20K"             listing confirmation
 *
 * Note what the sale line does NOT carry: a quantity. One sale line is one
 * listing sold at its listed total, and a listing may hold 1 or 64 items. Only
 * the LISTED line knows the count, which is why the ledger has to remember it.
 *
 * Every pattern is matched against the whole line and the buyer must look like
 * a real player name. Strangers can whisper anything and public chat prefixes
 * the sender, so "Olrun: bought your Map for $1B" must not read as a sale; a
 * loose "\S+" for the buyer would have accepted "Olrun:" as a name.
 */
public final class SaleParser {
    public enum Kind { SALE, AUCTION, LISTED }

    /** quantity is 0 for SALE and AUCTION; itemName is null for AUCTION; tax is only ever set on LISTED (0 when absent). */
    public record ParsedLine(Kind kind, String itemName, int quantity, long money, long tax, String raw) {}

    private static final Pattern COLOR_CODES = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    private SaleParser() {}

    /** Removes color codes and surrounding whitespace. Public so callers can log the clean form. */
    public static String strip(String raw) {
        if (raw == null) return "";
        return COLOR_CODES.matcher(raw).replaceAll("").trim();
    }

    public static ParsedLine parse(String raw) {
        return parse(raw, ServerProfile.active());
    }

    public static ParsedLine parse(String raw, ServerProfile profile) {
        if (raw == null) return null;
        String line = strip(raw);
        if (line.isEmpty()) return null;

        Matcher sale = match(profile.sale(), line);
        if (sale != null) {
            Long money = Money.parseOrNull(sale.group("money"));
            String item = text(sale, "item");
            if (money == null || money <= 0 || item == null) return null;
            return new ParsedLine(Kind.SALE, item, 0, money, 0L, line);
        }

        Matcher auction = match(profile.auction(), line);
        if (auction != null) {
            Long money = Money.parseOrNull(auction.group("money"));
            if (money == null || money <= 0) return null;
            return new ParsedLine(Kind.AUCTION, null, 0, money, 0L, line);
        }

        Matcher listed = match(profile.listed(), line);
        if (listed != null) {
            Long money = Money.parseOrNull(listed.group("money"));
            String item = text(listed, "item");
            if (money == null || money <= 0 || item == null) return null;
            int quantity;
            try {
                quantity = Integer.parseInt(listed.group("qty"));
            }
            catch (NumberFormatException e) {
                return null;
            }
            if (quantity <= 0) return null;
            return new ParsedLine(Kind.LISTED, item, quantity, money, tax(listed), line);
        }

        return null;
    }

    private static Matcher match(Pattern pattern, String line) {
        if (pattern == null) return null;
        Matcher matcher = pattern.matcher(line);
        return matcher.matches() ? matcher : null;
    }

    /** The listing tax, or 0 when the line has none or a custom pattern has no "tax" group. */
    private static long tax(Matcher listed) {
        try {
            Long tax = Money.parseOrNull(listed.group("tax"));
            return tax == null ? 0L : tax;
        }
        catch (IllegalArgumentException e) {
            return 0L;
        }
    }

    private static String text(Matcher matcher, String group) {
        String value = matcher.group(group);
        return value == null ? null : value.trim();
    }
}
