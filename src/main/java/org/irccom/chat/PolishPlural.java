package org.irccom.chat;

/**
 * Polish plural forms: 1 osoba, 2–4 osoby (except 12–14), 5+ osób.
 */
public final class PolishPlural {

    private PolishPlural() {
    }

    public static String choose(long count, String one, String few, String many) {
        long n = Math.abs(count);
        if (n == 1) {
            return one;
        }
        long lastDigit = n % 10;
        long lastTwo = n % 100;
        if (lastDigit >= 2 && lastDigit <= 4 && (lastTwo < 12 || lastTwo > 14)) {
            return few;
        }
        return many;
    }

    /** E.g. "3 osoby, 1 op" for the user list header. */
    public static String peopleHeader(int people, int ops) {
        return people + " " + choose(people, "osoba", "osoby", "osób") + ", " + ops + " op";
    }
}
