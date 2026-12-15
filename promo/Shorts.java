import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/**
 * A series of short captions-only Fudoshin ads (1080x1920, 30 fps, no sound), one hook and one feature each.
 * It draws with the code in FudoshinAd.java, which Java 22+ compiles along with this file.
 *
 * <pre>
 *   java -Djava.awt.headless=true promo/Shorts.java promo                  (every ad, promo/out/shorts/*.mp4)
 *   java -Djava.awt.headless=true promo/Shorts.java promo night exam       (only these)
 *   java -Djava.awt.headless=true promo/Shorts.java promo night --sheet    (check frames, promo/build/shorts/*.png)
 * </pre>
 *
 * Each ad is a list of beats (one caption each). A beat stays up long enough to read, and the
 * animation is timed from the beat starts, so editing a caption re-times its ad.
 */
public class Shorts extends FudoshinAd {
    // Reading pace: a caption is up for (characters / CPS + EXTRA) seconds, at least MIN (HOOK_MIN for hooks).
    static final double CPS = 15, EXTRA = 0.45, MIN = 1.4, HOOK_MIN = 1.6, END = 3.6;

    /** HOOK: big text on dark, stacking. TOP: caption above the phone. HEAD, BIG, LOW: the text-only layout. */
    enum Style { HOOK, TOP, HEAD, BIG, LOW }

    record Beat(Style style, String text, double hold) {}

    static Beat hook(String s) { return new Beat(Style.HOOK, s, 0); }

    static Beat top(String s) { return new Beat(Style.TOP, s, 0); }

    static Beat top(String s, double hold) { return new Beat(Style.TOP, s, hold); }

    /** A heading that stays up, so the beats after it start sooner (it is read while they build). */
    static Beat head(String s) { return new Beat(Style.HEAD, s, -1.3); }

    static Beat big(String s) { return new Beat(Style.BIG, s, 0); }

    static Beat low(String s, double hold) { return new Beat(Style.LOW, s, hold); }

    interface Painter { void paint(Graphics2D g, Ad ad, double t); }

    static final class Ad {
        final String name, label;
        final Beat[] beats;
        final double[] at; // at[k] = start of beat k; at[n] = start of the end card
        Painter extra = (g, ad, t) -> { }; // drawn behind the hook text
        Painter screen;                    // the phone screen, in dp
        Painter demo;                      // or a whole frame of its own
        double hookTop = 640;

        Ad(String name, String label, Beat... beats) {
            this.name = name;
            this.label = label;
            this.beats = beats;
            at = new double[beats.length + 1];
            for (int k = 0; k < beats.length; k++) {
                Beat b = beats[k];
                double min = b.style() == Style.HOOK ? HOOK_MIN : MIN;
                at[k + 1] = at[k] + Math.max(min, b.text().length() / CPS + EXTRA) + b.hold();
            }
        }

        double b(int k) { return at[k]; }

        double end() { return at[beats.length]; }

        double total() { return end() + END; }

        /** The paper opens out of the hook 0.3 s before the first caption after it. */
        double demoStart() {
            for (int k = 0; k < beats.length; k++) if (beats[k].style() != Style.HOOK) return at[k] - 0.3;
            return end();
        }
    }

    // ---------------------------------------------------------------- the ads

    static List<Ad> ads() {
        return List.of(uninstall(), night(), hours(), exam(), privacyAd());
    }

    static Ad uninstall() {
        Ad ad = new Ad("01-uninstall", "Uninstall protection",
                hook("Every app blocker has the same weakness."),
                hook("You can just delete it."),
                top("Try to uninstall Fudoshin during a cold turkey…"),
                top("…and this is all you get.", 0.3),
                top("Change the clock to skip ahead? Locked too.", 0.6));
        ad.hookTop = 780;
        ad.extra = (g, a, t) -> {
            double p = easeOut((t - a.b(1) + 0.05) / 0.3);
            if (p <= 0) return;
            Composite o = alpha(g, p);
            AffineTransform tr = g.getTransform();
            double s = 0.6 + 0.4 * backOut(clamp((t - a.b(1)) / 0.45));
            g.translate(540, 1420);
            g.scale(s, s);
            icon(g, "trash", 0, 0, 220, D_INK);
            g.setTransform(tr);
            g.setComposite(o);
        };
        ad.screen = (g, a, t) -> {
            double tapAt = a.b(3) - 0.6;
            appInfo(g, clamp((t - tapAt) / 0.45));
            double b = easeOut((t - tapAt - 0.3) / 0.42);
            if (b > 0) slideUp(g, b, sg -> blockScreen(sg, true, 0));
            statusBar(g, "21:05");
            double x = easeInOut((t - a.b(4) + 0.3) / 0.4); // Date & time slides in from the right
            if (x > 0) {
                AffineTransform o = g.getTransform();
                g.translate((1 - x) * 412, 0);
                double tap2 = a.b(4) + 0.6;
                dateTime(g, clamp((t - tap2) / 0.45));
                double b2 = easeOut((t - tap2 - 0.3) / 0.42);
                if (b2 > 0) slideUp(g, b2, sg -> tamperScreen(sg,
                        "Date and time settings are locked, so countdowns and schedules can't be skipped.",
                        "This lasts until your cold turkey and locked rules end."));
                statusBar(g, "21:05");
                g.setTransform(o);
            }
        };
        return ad;
    }

    static Ad night() {
        Ad ad = new Ad("02-night", "Schedules",
                hook("It's 1:47 a.m."),
                hook("You said “five more minutes” at midnight."),
                top("Set a scheduled block once."),
                top("Every night from 22:00 to 07:00, your apps lock themselves.", 0.3),
                top("Lock the rule, and it can only get stricter.", 0.5));
        ad.hookTop = 560;
        ad.extra = (g, a, t) -> {
            feedAt(g, 160 * t + 60 * t * t, 0.4);
            String time = t < a.b(1) + 0.9 ? "01:47" : "01:48";
            text(g, time, font(MONO_M, 200, -0.02), D_INK, 540, 1480, 0);
        };
        ad.screen = (g, a, t) -> {
            double c2 = a.b(2), c3 = a.b(3), c4 = a.b(4);
            double fill = clamp((t - c2 - 0.5) / 1.3);
            double statusA = clamp((t - c3 + 0.1) / 0.25);
            double lockA = clamp((t - c4 - 0.35) / 0.45);
            double toastA = clamp((t - c4 - 1.1) / 0.25);
            rulesScreen(g, "01:47", gg -> scheduleCard(gg, 118, fill, 1.78, "Blocking now, until 07:00", true,
                    statusA, lockA, lockA > 0.3));
            if (toastA > 0) toast(g, toastA, "You can only make this rule stricter.");
            double blk = easeOut((t - c3 - 1.3) / 0.42) * (1 - easeInOut((t - c4 + 0.15) / 0.35));
            if (blk > 0) slideUp(g, blk, sg -> {
                blockScreenFor(sg, "play", "Blocked until 07:00", "Scheduled block: 22:00 – 07:00.");
                statusBar(sg, "01:47");
            });
        };
        return ad;
    }

    static Ad hours() {
        Ad ad = new Ad("03-182-hours", "Daily limits",
                hook("30 minutes a day on one app"),
                hook("adds up to 182 hours a year."),
                hook("That's more than a week. Every year."),
                top("Give it a daily limit.", 0.5),
                top("When the time's up, it's blocked until midnight.", 0.4));
        ad.hookTop = 520;
        ad.extra = (g, a, t) -> {
            double in = easeOut((t - a.b(1) + 0.05) / 0.25);
            if (in > 0) {
                Composite o = alpha(g, in);
                int n = (int) Math.round(182 * easeInOut((t - a.b(1)) / 1.3));
                text(g, n + " h", font(MONO_B, 220, -0.02), D_INK, 540, 1520, 0);
                g.setComposite(o);
            }
            double q = easeOut((t - a.b(2) + 0.05) / 0.3);
            if (q > 0) {
                Composite o = alpha(g, q);
                text(g, "= 7.6 DAYS", font(MONO_M, 52, 0.12), D_GREY, 540, 1640 + (1 - q) * 16, 0);
                g.setComposite(o);
            }
        };
        ad.screen = (g, a, t) -> {
            double c3 = a.b(3), c4 = a.b(4);
            double used = t < c4 ? 0.45 + (25 / 30.0 - 0.45) * easeInOut((t - c3 - 0.4) / 1.4)
                    : 25 / 30.0 + (5 / 30.0) * easeInOut((t - c4 - 0.05) / 0.5);
            double reached = clamp((t - c4 - 0.55) / 0.2);
            rulesScreen(g, "18:42", gg -> limitCard(gg, 118, used, reached, false));
            double n0 = c3 + 1.5, n1 = c4 + 0.25;
            if (t > n0 && t < n1 + 0.35) {
                double p = Math.min(easeOut((t - n0) / 0.35), 1 - easeIn((t - n1) / 0.35));
                notification(g, 40 - (1 - p) * 140, "5 min left today", "Social & Video is almost out of time for today.");
            }
            double b = easeOut((t - c4 - 1.0) / 0.42);
            if (b > 0) slideUp(g, b, sg -> {
                blockScreen(sg, false, 0);
                statusBar(sg, "18:43");
            });
        };
        return ad;
    }

    static Ad exam() {
        Ad ad = new Ad("04-exam", "Cold turkey",
                hook("Exam in 3 days."),
                hook("And your phone keeps winning."),
                top("Start a cold turkey."),
                top("Block everything except the apps you need."),
                top("Pick how long, then hold to start.", 1.3),
                top("Once it starts, it can't be stopped. Not even by you.", 0.3));
        ad.hookTop = 600;
        ad.extra = (g, a, t) -> {
            feedAt(g, 220 * Math.max(0, t - a.b(1)), 0.4 * easeOut((t - a.b(1) + 0.05) / 0.4));
            long s = (long) Math.ceil(72 * 3600 - t);
            text(g, String.format("%02d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60),
                    font(MONO_M, 150, -0.02), D_INK, 540, 1420, 0);
            text(g, "UNTIL YOUR EXAM", font(MONO_M, 30, 0.16), D_GREY, 540, 1510, 0);
        };
        ad.screen = (g, a, t) -> {
            double c3 = a.b(3), c4 = a.b(4), c5 = a.b(5);
            double mode = easeInOut((t - c3 - 0.5) / 0.3);
            int chip = -1;
            if (t > c4 + 0.15) chip = 0;
            if (t > c4 + 0.5) chip = 2;
            if (t > c4 + 0.85) chip = 4;
            double endsA = clamp((t - c4 - 0.9) / 0.3);
            double h1 = c5 - 0.35, h0 = h1 - 1.3;
            double dlg = easeOut((t - h0 + 0.4) / 0.3);
            double hold = clamp((t - h0) / (h1 - h0));
            double home = easeInOut((t - h1 - 0.05) / 0.3);
            if (home < 1) {
                ctSetup(g, mode, chip, endsA);
                if (dlg > 0) ctConfirm(g, dlg, hold);
                statusBar(g, "21:00");
            }
            if (home > 0) {
                Composite o = alpha(g, home);
                homeColdTurkey(g, 3 * 86400 - Math.max(0, t - h1));
                g.setComposite(o);
            }
        };
        return ad;
    }

    static Ad privacyAd() {
        Ad ad = new Ad("05-privacy", "Privacy",
                hook("Your screen time app knows a lot about you."),
                hook("Every app you open. When. For how long."),
                head("Fudoshin keeps all of it on your phone."),
                big("NO ACCOUNT."),
                big("NO ADS."),
                big("NO INTERNET ACCESS."),
                low("It can't send your data anywhere.", 0.4));
        ad.hookTop = 560;
        ad.extra = (g, a, t) -> {
            String[] glyphs = {"play", "chat", "game"};
            String[][] lab = {{"21:02", "47 MIN"}, {"22:15", "1 H 12"}, {"23:40", "18 MIN"}};
            for (int k = 0; k < 3; k++) {
                double p = easeOut((t - a.b(1) - 0.15 * k) / 0.35);
                if (p <= 0) continue;
                Composite o = alpha(g, p);
                double cx = 540 + (k - 1) * 260, y = 1250 + (1 - p) * 30;
                appIcon(g, glyphs[k], cx - 75, y, 150, false);
                text(g, lab[k][0], font(MONO_M, 34, 0.04), D_INK, cx, y + 210, 0);
                text(g, lab[k][1], font(MONO_M, 30, 0.12), D_GREY, cx, y + 256, 0);
                g.setComposite(o);
            }
        };
        ad.demo = (g, a, t) -> {
            g.setColor(PAPER);
            g.fillRect(0, 0, W, H);
            label(g, a, t);
            double h = easeOut((t - a.b(2) + 0.1) / 0.25);
            if (h > 0) {
                Composite o = alpha(g, h);
                para(g, a.beats[2].text(), font(INTER_SB, 60, -0.01), INK, 540, 384 + (1 - h) * 18, 940, 72, 0);
                g.setComposite(o);
            }
            for (int k = 3; k <= 5; k++) {
                double p = easeOut((t - a.b(k) + 0.05) / 0.3);
                if (p <= 0) continue;
                Composite o = alpha(g, p);
                text(g, a.beats[k].text(), font(MONO_B, 78, -0.01), INK, 540, 800 + 128 * (k - 3) + (1 - p) * 30, 0);
                g.setComposite(o);
            }
            double l = easeOut((t - a.b(6) + 0.05) / 0.35);
            if (l > 0) {
                Composite o = alpha(g, l);
                g.setColor(INK);
                g.fill(new java.awt.geom.Rectangle2D.Double(480, 1160, 120, 3));
                para(g, a.beats[6].text(), font(INTER_SB, 60, -0.01), INK, 540, 1276 + (1 - l) * 24, 900, 72, 0);
                g.setComposite(o);
            }
        };
        return ad;
    }

    // ---------------------------------------------------------------- frames

    static void frame(Graphics2D g, Ad ad, double t) {
        double e = ad.end();
        if (t < e) {
            body(g, ad, t);
        } else if (t < e + 0.7) {
            body(g, ad, e);
            drawInto(FULL, fg -> endShort(fg, t - e));
            revealCircle(g, FULL, 540, 960, easeInOut((t - e) / 0.7) * 1250);
        } else {
            endShort(g, t - e);
        }
    }

    static void body(Graphics2D g, Ad ad, double t) {
        double d = ad.demoStart();
        if (t < d) {
            hookFrame(g, ad, t);
        } else if (t < d + 0.75) {
            hookFrame(g, ad, t);
            drawInto(FULL, fg -> demoFrame(fg, ad, t));
            revealCircle(g, FULL, 540, 960, easeInOut((t - d) / 0.75) * 2300);
        } else {
            demoFrame(g, ad, t);
        }
    }

    static void hookFrame(Graphics2D g, Ad ad, double t) {
        g.setColor(DARK);
        g.fillRect(0, 0, W, H);
        ad.extra.paint(g, ad, t);
        Font f = font(INTER_SB, 84, -0.01);
        double y = ad.hookTop;
        for (int k = 0; k < ad.beats.length && ad.beats[k].style() == Style.HOOK; k++) {
            List<String> lines = balanced(g, ad.beats[k].text(), f, 920);
            double in = k == 0 ? 1 : easeOut((t - ad.at[k] + 0.05) / 0.25);
            if (in > 0) {
                boolean nextHook = k + 1 < ad.beats.length && ad.beats[k + 1].style() == Style.HOOK;
                double dim = nextHook ? easeOut((t - ad.at[k + 1] + 0.05) / 0.3) : 0;
                Color c = mix(D_INK, D_GREY, dim);
                Composite o = alpha(g, in);
                for (int j = 0; j < lines.size(); j++) text(g, lines.get(j), f, c, 540, y + j * 100 + (1 - in) * 24, 0);
                g.setComposite(o);
            }
            y += lines.size() * 100 + 40;
        }
    }

    static void demoFrame(Graphics2D g, Ad ad, double t) {
        if (ad.demo != null) {
            ad.demo.paint(g, ad, t);
            return;
        }
        g.setColor(PAPER);
        g.fillRect(0, 0, W, H);
        label(g, ad, t);
        double y = PY + (1 - easeOut((t - ad.demoStart() - 0.15) / 0.95)) * 1500;
        drawInto(SCR_A, sg -> {
            sg.scale(S, S);
            ad.screen.paint(sg, ad, t);
        });
        phone(g, PX, y, SCR_A, null, 0);
        Font f = font(INTER_SB, 60, -0.01);
        for (int k = 0; k < ad.beats.length; k++) {
            if (ad.beats[k].style() != Style.TOP) continue;
            double a0 = ad.at[k] - 0.1;
            double a1 = k + 1 < ad.beats.length ? ad.at[k + 1] - 0.1 : ad.end() - 0.05;
            if (t < a0 || t > a1) continue;
            double in = easeOut((t - a0) / 0.22), out = clamp((a1 - t) / 0.12);
            Composite o = alpha(g, Math.min(in, out));
            para(g, ad.beats[k].text(), f, INK, 540, 384 + (1 - in) * 18, 940, 72, 0);
            g.setComposite(o);
        }
    }

    static void label(Graphics2D g, Ad ad, double t) {
        Composite o = alpha(g, easeOut((t - ad.demoStart() - 0.2) / 0.4));
        text(g, ad.label.toUpperCase(), font(MONO_M, 28, 0.16), GREY, 540, 300, 0);
        g.setComposite(o);
    }

    static void endShort(Graphics2D g, double t) {
        g.setColor(DARK);
        g.fillRect(0, 0, W, H);
        double ra = easeOut((t - 0.1) / 0.9);
        heldRing(g, 540, 760, 120, 42, 35 * backOut((t - 0.75) / 0.4), 288 * ra, D_INK);
        double a0 = easeOut((t - 0.45) / 0.4);
        Composite o = alpha(g, a0);
        text(g, "FUDOSHIN", font(MONO_B, 104, 0.24), D_INK, 540 + 0.12 * 104, 1050 + (1 - a0) * 22, 0);
        g.setComposite(o);
        double a1 = easeOut((t - 0.95) / 0.4);
        o = alpha(g, a1);
        text(g, "An immovable mind.", font(INTER, 52, -0.01), D_GREY, 540, 1140 + (1 - a1) * 18, 0);
        g.setComposite(o);
        double a2 = easeOut((t - 1.45) / 0.4);
        o = alpha(g, a2);
        Font f = font(MONO_M, 32, 0.16);
        String s = "FREE ON ANDROID";
        double w = adv(g, s, f) + 64;
        g.setColor(D_INK);
        g.setStroke(new BasicStroke(2.4f));
        g.draw(rr(540 - w / 2, 1236, w, 76, 38));
        text(g, s, f, D_INK, 540 + 0.08 * 32, 1286, 0);
        g.setComposite(o);
    }

    // ---------------------------------------------------------------- pieces (screen units are dp)

    static void slideUp(Graphics2D g, double p, Consumer<Graphics2D> screen) {
        AffineTransform o = g.getTransform();
        g.translate(0, (1 - p) * SH);
        screen.accept(g);
        g.setTransform(o);
    }

    static void feedAt(Graphics2D g, double offset, double a) {
        if (a <= 0) return;
        Composite o = alpha(g, a);
        int period = 0;
        for (int h : CARD_H) period += h + 40;
        double y = 140 - (offset % period);
        for (int n = 0; y < H; n++) {
            int h = CARD_H[n % CARD_H.length];
            if (y + h > 0) feedCard(g, 70, y, 940, h, n);
            y += h + 40;
        }
        g.setComposite(o);
    }

    static void toast(Graphics2D g, double a, String s) {
        Composite o = alpha(g, a);
        double y = 560 + (1 - easeOut(a)) * 16;
        Font f = font(INTER_SB, 14, 0);
        double w = adv(g, s, f) + 56;
        g.setColor(INK);
        g.fill(rr(206 - w / 2, y, w, 46, 14));
        icon(g, "lock", 206 - w / 2 + 24, y + 23, 15, WHITE);
        text(g, s, f, WHITE, 206 - w / 2 + 40, y + 28, -1);
        g.setComposite(o);
    }

    /** The block screen for an app, with the app's wording for each kind of block. */
    static void blockScreenFor(Graphics2D g, String glyph, String title, String body) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        g.setColor(WHITE);
        g.fill(rr(162, 104, 88, 88, 24));
        g.setColor(HAIR);
        g.setStroke(new BasicStroke(1f));
        g.draw(rr(162, 104, 88, 88, 24));
        appIcon(g, glyph, 178, 120, 56, true);
        text(g, title, font(MONO_B, 25, -0.01), INK, 206, 250, 0);
        double by = para(g, body, font(INTER, 15.5, 0), GREY, 206, 286, 330, 22, 0);
        goHome(g, Math.max(410, by + 14));
    }

    /** The tamper screen, with the reason for the setting that was opened. */
    static void tamperScreen(Graphics2D g, String body, String why) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        g.setColor(WHITE);
        g.fill(rr(162, 104, 88, 88, 24));
        g.setColor(HAIR);
        g.setStroke(new BasicStroke(1f));
        g.draw(rr(162, 104, 88, 88, 24));
        icon(g, "lock", 206, 148, 40, INK);
        Font title = font(MONO_B, 25, -0.01);
        text(g, "This is protected", title, INK, 206, 246, 0);
        text(g, "right now", title, INK, 206, 278, 0);
        double by = para(g, body, font(INTER, 15.5, 0), GREY, 206, 314, 330, 22, 0);
        by = para(g, why, font(INTER, 15.5, 0), GREY, 206, by + 10, 330, 22, 0);
        goHome(g, Math.max(410, by + 14));
    }

    static void goHome(Graphics2D g, double y) {
        g.setColor(INK);
        g.fill(rr(41, y, 330, 52, 26));
        text(g, "Go home", font(MONO_B, 15, 0.02), WHITE, 206, y + 31, 0);
    }

    /** Android's Date & time settings, with a tap on "Set time automatically". */
    static void dateTime(Graphics2D g, double tapP) {
        g.setColor(rgb(0xFAFAF8));
        g.fillRect(0, 0, 412, (int) SH + 2);
        icon(g, "back", 34, 80, 22, INK);
        text(g, "Date & time", font(INTER, 22, 0), INK, 64, 88, -1);
        String[][] rows = {{"Set time automatically", "Uses the network's time", "on"},
                {"Set time zone automatically", "Uses your location", "on"},
                {"Date", "14 Dec 2026", ""}, {"Time", "21:05", ""}, {"Use 24-hour format", "13:00", "on"}};
        for (int k = 0; k < rows.length; k++) {
            double y = 124 + k * 72;
            text(g, rows[k][0], font(INTER, 16.5, 0), INK, 24, y + 28, -1);
            text(g, rows[k][1], font(INTER, 13.5, 0), GREY, 24, y + 49, -1);
            if (!rows[k][2].isEmpty()) {
                g.setColor(INK);
                g.fill(rr(336, y + 22, 52, 30, 15));
                g.setColor(WHITE);
                g.fill(circle(373, y + 37, 11));
            }
        }
        tap(g, 362, 161, tapP);
    }

    // ---------------------------------------------------------------- main

    public static void main(String[] args) throws Exception {
        dir = Paths.get(args[0]).toAbsolutePath();
        List<String> opts = List.of(args).subList(1, args.length);
        List<String> names = opts.stream().filter(o -> !o.startsWith("--")).toList();
        loadFonts();
        makeShadow();
        for (Ad ad : ads()) {
            if (!names.isEmpty() && names.stream().noneMatch(n -> ad.name.equals(n) || ad.name.endsWith("-" + n))) continue;
            System.out.printf("%s: %.1f s%n", ad.name, ad.total());
            if (opts.contains("--sheet")) sheet(ad);
            else render(ad);
        }
    }

    static void render(Ad ad) throws Exception {
        Path out = dir.resolve("out/shorts/" + ad.name + ".mp4");
        Files.createDirectories(out.getParent());
        int frames = (int) Math.ceil(ad.total() * FPS);
        Process ff = new ProcessBuilder("ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
                "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", W + "x" + H, "-r", String.valueOf(FPS), "-i", "-",
                "-c:v", "libx264", "-preset", "slow", "-crf", "17", "-pix_fmt", "yuv420p", "-profile:v", "high",
                "-movflags", "+faststart", out.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_3BYTE_BGR);
        byte[] data = ((DataBufferByte) img.getRaster().getDataBuffer()).getData();
        try (OutputStream os = new BufferedOutputStream(ff.getOutputStream(), 1 << 23)) {
            for (int f = 0; f < frames; f++) {
                Graphics2D g = img.createGraphics();
                hints(g);
                frame(g, ad, f / (double) FPS);
                g.dispose();
                os.write(data);
            }
        }
        int code = ff.waitFor();
        System.out.println(code == 0 ? "  wrote " + out : "  ffmpeg failed: " + code);
    }

    /** A contact sheet of frames at the middle and end of every caption, and through the end card. */
    static void sheet(Ad ad) throws IOException {
        List<Double> ts = new ArrayList<>(List.of(0.0, ad.demoStart() + 0.4, ad.end() + 0.35, ad.total() - 0.05));
        for (int k = 0; k < ad.beats.length; k++) {
            ts.add((ad.at[k] + ad.at[k + 1]) / 2);
            ts.add(ad.at[k + 1] - 0.12);
        }
        ts.sort(null);
        int cols = 6, tw = 270, th = 480, rows = (ts.size() + cols - 1) / cols;
        BufferedImage sheet = new BufferedImage(cols * (tw + 8), rows * (th + 26), BufferedImage.TYPE_INT_RGB);
        Graphics2D sg = sheet.createGraphics();
        hints(sg);
        sg.setColor(WHITE);
        sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int n = 0; n < ts.size(); n++) {
            double t = ts.get(n);
            Graphics2D g = img.createGraphics();
            hints(g);
            frame(g, ad, t);
            g.dispose();
            int x = (n % cols) * (tw + 8), y = (n / cols) * (th + 26);
            sg.drawImage(img.getScaledInstance(tw, th, Image.SCALE_AREA_AVERAGING), x, y + 22, null);
            text(sg, String.format("%.2fs", t), font(MONO_M, 16, 0), Color.RED, x + 4, y + 17, -1);
        }
        sg.dispose();
        Path out = dir.resolve("build/shorts/" + ad.name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(sheet, "png", out.toFile());
        System.out.println("  wrote " + out);
    }
}
