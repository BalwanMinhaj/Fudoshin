import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.DataBufferByte;
import java.awt.image.Kernel;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/**
 * Renders the vertical (1080x1920, 30 fps) Fudoshin ad and pipes the frames into ffmpeg with the narration.
 * With --captions-only it renders the silent cut instead, with captions paced for reading and no audio.
 *
 * <pre>
 *   python -I promo/prepare.py                                   (narration + caption timing)
 *   java -Djava.awt.headless=true promo/FudoshinAd.java promo    (promo/out/fudoshin-ad-vertical.mp4)
 *   java -Djava.awt.headless=true promo/FudoshinAd.java promo --stills 3.2,10.5   (PNGs in promo/build)
 *
 *   python -I promo/prepare.py --captions-only
 *   java -Djava.awt.headless=true promo/FudoshinAd.java promo --captions-only
 *                                                                (promo/out/fudoshin-ad-vertical-captions.mp4)
 * </pre>
 *
 * Everything is drawn here in the app's monochrome style with its own fonts and wording; nothing is downloaded.
 */
public class FudoshinAd {
    static final int W = 1080, H = 1920, FPS = 30;
    static Path dir;

    // The app's mono palette.
    static final Color PAPER = rgb(0xF4F4F2), INK = rgb(0x111111), GREY = rgb(0x555555), OUTLINE = rgb(0x8A8A86),
            HAIR = rgb(0xE2E2DE), TRACK = rgb(0xE6E6E2), WHITE = rgb(0xFFFFFF), CONT = rgb(0xEFEFEC),
            DARK = rgb(0x0E0E0E), D_INK = rgb(0xF2F2F2), D_GREY = rgb(0xA8A8A8);

    static Font MONO_B, MONO_M, MONO_R, INTER, INTER_SB;

    // ---------------------------------------------------------------- timeline

    record Chunk(double start, double end, String text) {}

    static final class Line {
        double start, end;
        final List<Chunk> chunks = new ArrayList<>();
    }

    static final Line[] L = new Line[11];
    static final double[] SS = new double[12]; // scene starts; SS[11] is the end
    static double total;

    static void loadTiming(String file) throws IOException {
        for (String row : Files.readAllLines(dir.resolve(file))) {
            String[] p = row.split("\t");
            switch (p[0]) {
                case "total" -> total = Double.parseDouble(p[1]);
                case "line" -> {
                    Line l = new Line();
                    l.start = Double.parseDouble(p[2]);
                    l.end = Double.parseDouble(p[3]);
                    L[Integer.parseInt(p[1])] = l;
                }
                case "chunk" -> L[Integer.parseInt(p[1])].chunks.add(
                        new Chunk(Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4]));
                default -> { }
            }
        }
        SS[1] = 0;
        for (int i = 2; i <= 10; i++) SS[i] = L[i].start - 0.3;
        SS[11] = total;
    }

    static int sceneAt(double T) {
        for (int i = 10; i >= 1; i--) if (T >= SS[i]) return i;
        return 1;
    }

    static double dur(int i) { return SS[i + 1] - SS[i]; }

    /** Start of caption chunk k of scene i, in the scene's own time. */
    static double cs(int i, int k) { return L[i].chunks.get(k).start() - SS[i]; }

    static double ce(int i, int k) { return L[i].chunks.get(k).end() - SS[i]; }

    // ---------------------------------------------------------------- main

    public static void main(String[] args) throws Exception {
        dir = Paths.get(args[0]).toAbsolutePath();
        List<String> opts = List.of(args).subList(1, args.length);
        boolean silent = opts.contains("--captions-only");
        loadFonts();
        loadTiming(silent ? "build/timing-captions.txt" : "build/timing.txt");
        makeShadow();
        int stills = opts.indexOf("--stills");
        if (stills >= 0) {
            for (String s : opts.get(stills + 1).split(",")) {
                BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                hints(g);
                render(g, Double.parseDouble(s));
                g.dispose();
                ImageIO.write(img, "png", dir.resolve("build/still_" + s + ".png").toFile());
            }
            return;
        }
        Path out = dir.resolve(silent ? "out/fudoshin-ad-vertical-captions.mp4" : "out/fudoshin-ad-vertical.mp4");
        Files.createDirectories(out.getParent());
        int frames = (int) Math.ceil(total * FPS);
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
                "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", W + "x" + H, "-r", String.valueOf(FPS), "-i", "-"));
        if (!silent) {
            cmd.addAll(List.of("-i", dir.resolve("build/narration.wav").toString(), "-map", "0:v", "-map", "1:a",
                    "-af", "loudnorm=I=-16:TP=-1.5:LRA=11", "-ar", "48000", "-ac", "2", "-c:a", "aac", "-b:a", "192k"));
        }
        cmd.addAll(List.of("-c:v", "libx264", "-preset", "slow", "-crf", "17", "-pix_fmt", "yuv420p", "-profile:v", "high",
                "-movflags", "+faststart", "-t", String.format(java.util.Locale.ROOT, "%.3f", frames / (double) FPS), out.toString()));
        Process ff = new ProcessBuilder(cmd)
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_3BYTE_BGR);
        byte[] data = ((DataBufferByte) img.getRaster().getDataBuffer()).getData();
        long t0 = System.currentTimeMillis();
        try (OutputStream os = new BufferedOutputStream(ff.getOutputStream(), 1 << 23)) {
            for (int f = 0; f < frames; f++) {
                Graphics2D g = img.createGraphics();
                hints(g);
                render(g, f / (double) FPS);
                g.dispose();
                os.write(data);
                if (f % 150 == 0) System.out.printf("frame %d/%d (%.0fs)%n", f, frames, (System.currentTimeMillis() - t0) / 1000.0);
            }
        }
        int code = ff.waitFor();
        System.out.println(code == 0 ? "wrote " + out : "ffmpeg failed: " + code);
    }

    static void loadFonts() throws Exception {
        Path f = dir.resolve("../app/src/main/res/font").normalize();
        MONO_B = Font.createFont(Font.TRUETYPE_FONT, f.resolve("jetbrains_mono_bold.ttf").toFile());
        MONO_M = Font.createFont(Font.TRUETYPE_FONT, f.resolve("jetbrains_mono_medium.ttf").toFile());
        MONO_R = Font.createFont(Font.TRUETYPE_FONT, f.resolve("jetbrains_mono_regular.ttf").toFile());
        INTER = Font.createFont(Font.TRUETYPE_FONT, f.resolve("inter_regular.otf").toFile());
        INTER_SB = Font.createFont(Font.TRUETYPE_FONT, f.resolve("inter_semibold.otf").toFile());
    }

    // ---------------------------------------------------------------- frame

    static final BufferedImage FULL = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);

    static void render(Graphics2D g, double T) {
        int i = sceneAt(T);
        double t = T - SS[i];
        if (i == 3 && t < 0.8) {
            // Paper opens out of the logo.
            logo(g, dur(2));
            drawInto(FULL, fg -> phoneScene(fg, 3, t));
            revealCircle(g, FULL, 540, 860, easeInOut(t / 0.8) * 2300);
            return;
        }
        if (i == 10 && t < 0.7) {
            privacy(g, dur(9));
            drawInto(FULL, fg -> endCard(fg, t));
            revealCircle(g, FULL, 540, 960, easeInOut(t / 0.7) * 1250);
            return;
        }
        switch (i) {
            case 1 -> hook(g, t);
            case 2 -> logo(g, t);
            case 9 -> privacy(g, t);
            case 10 -> endCard(g, t);
            default -> phoneScene(g, i, t);
        }
    }

    // ---------------------------------------------------------------- 1: the hook

    static final int[] CARD_H = {640, 820, 560, 900, 700, 780, 600, 860};

    static double feedOffset(double T) {
        double t1 = dur(1);
        if (T <= t1) return 240 * T + 380 * T * T;
        double v = 240 + 760 * t1, u = T - t1, k = 1.8;
        return 240 * t1 + 380 * t1 * t1 + v * (1 - Math.exp(-k * u)) / k;
    }

    static void feed(Graphics2D g, double T, double a) {
        if (a <= 0) return;
        Composite o = alpha(g, a);
        int period = 0;
        for (int h : CARD_H) period += h + 40;
        double y = 140 - (feedOffset(T) % period);
        for (int n = 0; y < H; n++) {
            int h = CARD_H[n % CARD_H.length];
            if (y + h > 0) feedCard(g, 70, y, 940, h, n);
            y += h + 40;
        }
        g.setComposite(o);
    }

    static void feedCard(Graphics2D g, double x, double y, double w, double h, int k) {
        g.setColor(rgb(0x1B1B1B));
        g.fill(rr(x, y, w, h, 40));
        g.setColor(rgb(0x2E2E2E));
        g.fill(new Ellipse2D.Double(x + 32, y + 30, 64, 64));
        g.setColor(rgb(0x2A2A2A));
        g.fill(rr(x + 116, y + 42, 300 - (k % 3) * 50, 18, 9));
        g.setColor(rgb(0x232323));
        g.fill(rr(x + 116, y + 72, 180, 14, 7));
        g.setColor(rgb(0x242424));
        g.fill(rr(x + 32, y + 122, w - 64, h - 224, 28));
        if (k % 2 == 0) icon(g, "play", x + w / 2, y + 122 + (h - 224) / 2, 96, rgb(0x383838));
        g.setColor(rgb(0x2A2A2A));
        for (int j = 0; j < 3; j++) g.fill(new Ellipse2D.Double(x + 32 + j * 84, y + h - 78, 46, 46));
    }

    static double hourProgress(double t) {
        double a = cs(1, 1) - 0.1, b = ce(1, 1) + 0.35;
        return 0.02 * clamp(t / Math.max(a, 0.1)) + 0.98 * easeInOut((t - a) / (b - a));
    }

    static void hook(Graphics2D g, double t) {
        double T = t;
        g.setColor(DARK);
        g.fillRect(0, 0, W, H);
        feed(g, T, 0.42);
        g.setPaint(new GradientPaint(0, 240, new Color(14, 14, 14, 235), 0, 720, new Color(14, 14, 14, 0)));
        g.fillRect(0, 0, W, 720);
        double p = hourProgress(t);
        g.setStroke(new BasicStroke(12f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.setColor(new Color(242, 242, 242, 36));
        g.draw(circle(540, 1080, 250));
        heldRing(g, 540, 1080, 250, 12, 0, 360 * p, D_INK);
        clock(g, p, 1);
        caption(g, 1, t, 380, D_INK, 60);
    }

    static void clock(Graphics2D g, double p, double a) {
        if (a <= 0) return;
        int mins = (int) Math.round(p * 61);
        int clock = 21 * 60 + 2 + mins;
        Composite o = alpha(g, a);
        text(g, String.format("%02d:%02d", clock / 60, clock % 60), font(MONO_M, 150, -0.02), D_INK, 540, 1126, 0);
        text(g, String.format("SCREEN TIME %d:%02d", mins / 60, mins % 60), font(MONO_M, 28, 0.16), D_GREY, 540, 1206, 0);
        g.setComposite(o);
    }

    // ---------------------------------------------------------------- 2: the logo

    static void logo(Graphics2D g, double t) {
        double T = SS[2] + t;
        g.setColor(DARK);
        g.fillRect(0, 0, W, H);
        feed(g, T, 0.42 * (1 - clamp(t / 0.7)));
        double m = easeInOut(t / 1.0);
        double cy = lerp(1080, 860, m), r = lerp(250, 150, m), sw = lerp(12, 53, m), sweep = lerp(360, 288, m);
        g.setStroke(new BasicStroke((float) sw, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.setColor(new Color(242, 242, 242, (int) (36 * (1 - m))));
        g.draw(circle(540, cy, r));
        heldRing(g, 540, cy, r, sw, 44 * backOut((t - 0.6) / 0.45), sweep, D_INK);
        clock(g, 1, 1 - clamp(t / 0.3));
        double a = easeOut((t - 0.8) / 0.5);
        Composite o = alpha(g, a);
        text(g, "FUDOSHIN", font(MONO_B, 96, 0.24), D_INK, 540 + 0.12 * 96, 1150 + (1 - a) * 24, 0);
        g.setComposite(o);
        caption(g, 2, t, 1290, D_GREY, 54);
    }

    // ---------------------------------------------------------------- 3-8: the phone

    static final double PX = 140, PY = 624, POW = 800, POH = 1700, BEZ = 16, PR = 104;
    static final int SPW = 768, SPH = 1668;
    static final double S = SPW / 412.0, SH = SPH / S;
    static final BufferedImage SCR_A = new BufferedImage(SPW, SPH, BufferedImage.TYPE_INT_ARGB);
    static final BufferedImage SCR_B = new BufferedImage(SPW, SPH, BufferedImage.TYPE_INT_ARGB);
    static final String[] LABEL = {"", "", "", "01 — DAILY LIMITS", "02 — SCHEDULES", "03 — COLD TURKEY",
            "04 — ADULT FILTER", "05 — PROTECTION", "06 — EMERGENCY EXITS", "07 — PRIVACY"};

    static void phoneScene(Graphics2D g, int i, double t) {
        g.setColor(PAPER);
        g.fillRect(0, 0, W, H);
        topLabel(g, i, t);
        double y = PY;
        if (i == 3) y += (1 - easeOut((t - 0.15) / 0.95)) * 1500;
        drawInto(SCR_A, sg -> { sg.scale(S, S); screen(sg, i, t); });
        double fade = 0.35;
        if (i > 3 && t < fade) {
            drawInto(SCR_B, sg -> { sg.scale(S, S); screen(sg, i - 1, dur(i - 1)); });
            phone(g, PX, y, SCR_B, SCR_A, easeInOut(t / fade));
        } else {
            phone(g, PX, y, SCR_A, null, 0);
        }
        caption(g, i, t, 384, INK, 60);
    }

    static void topLabel(Graphics2D g, int i, double t) {
        Font f = font(MONO_M, 28, 0.16);
        double a = easeOut(t / 0.35);
        if (i > 3 && a < 1) {
            Composite o = alpha(g, 1 - a);
            text(g, LABEL[i - 1], f, GREY, 540, 300, 0);
            g.setComposite(o);
        }
        Composite o = alpha(g, a);
        text(g, LABEL[i], f, GREY, 540, 300, 0);
        g.setComposite(o);
    }

    static BufferedImage SHADOW;
    static final int SHPAD = 110;

    static void makeShadow() {
        int w = (int) POW + 2 * SHPAD, h = (int) POH + 2 * SHPAD;
        BufferedImage s = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = s.createGraphics();
        hints(g);
        g.setColor(new Color(0, 0, 0, 64));
        g.fill(rr(SHPAD, SHPAD, POW, POH, PR));
        g.dispose();
        SHADOW = blur(blur(s, 26, true), 26, false);
    }

    static BufferedImage blur(BufferedImage src, int r, boolean horizontal) {
        int n = 2 * r + 1;
        float[] k = new float[n];
        double sigma = r / 2.5, sum = 0;
        for (int j = 0; j < n; j++) sum += k[j] = (float) Math.exp(-((j - r) * (j - r)) / (2 * sigma * sigma));
        for (int j = 0; j < n; j++) k[j] /= (float) sum;
        Kernel kernel = horizontal ? new Kernel(n, 1, k) : new Kernel(1, n, k);
        return new ConvolveOp(kernel, ConvolveOp.EDGE_NO_OP, null).filter(src, null);
    }

    static void phone(Graphics2D g, double x, double y, BufferedImage base, BufferedImage over, double overA) {
        x = Math.round(x);
        y = Math.round(y);
        g.drawImage(SHADOW, (int) x - SHPAD, (int) y - SHPAD + 28, null);
        g.setColor(INK);
        g.fill(rr(x, y, POW, POH, PR));
        g.setColor(rgb(0x3A3A3A));
        g.setStroke(new BasicStroke(2f));
        g.draw(rr(x + 1, y + 1, POW - 2, POH - 2, PR - 1));
        g.setColor(rgb(0x1E1E1E));
        g.fill(rr(x + POW - 2, y + 380, 8, 150, 4));
        g.fill(rr(x + POW - 2, y + 580, 8, 96, 4));
        double sx = x + BEZ, sy = y + BEZ;
        Shape scr = rr(sx, sy, SPW, SPH, PR - BEZ);
        fillImage(g, base, sx, sy, scr, 1);
        if (over != null) fillImage(g, over, sx, sy, scr, overA);
    }

    static void screen(Graphics2D g, int i, double t) {
        switch (i) {
            case 3 -> scrLimits(g, t);
            case 4 -> scrSchedule(g, t);
            case 5 -> scrColdTurkey(g, t);
            case 6 -> scrFilter(g, t);
            case 7 -> scrTamper(g, t);
            case 8 -> scrExit(g, t);
            default -> { }
        }
    }

    // ---- 3: daily limits

    static void scrLimits(Graphics2D g, double t) {
        double c1 = cs(3, 1);
        double used = t < c1 ? 0.70 + (25 / 30.0 - 0.70) * easeInOut(t / (c1 - 0.6))
                : 25 / 30.0 + (5 / 30.0) * easeInOut((t - c1 - 0.05) / 0.5);
        double reached = clamp((t - c1 - 0.55) / 0.2);
        rulesScreen(g, "18:42", gg -> {
            limitCard(gg, 118, used, reached, false);
            scheduleCard(gg, 270, 1, 18.7, "Allowed now. Blocks at 22:00.", false, 1, 0, false);
        });
        // The 5-minute warning.
        double n0 = c1 - 1.15, n1 = c1 + 0.25;
        if (t > n0 && t < n1 + 0.35) {
            double p = Math.min(easeOut((t - n0) / 0.35), 1 - easeIn((t - n1) / 0.35));
            notification(g, 40 - (1 - p) * 140, "5 min left today", "Social & Video is almost out of time for today.");
        }
        double b = easeOut((t - c1 - 1.0) / 0.42);
        if (b > 0) {
            AffineTransform o = g.getTransform();
            g.translate(0, (1 - b) * SH);
            blockScreen(g, false, 0);
            statusBar(g, "18:43");
            g.setTransform(o);
        }
    }

    static void rulesScreen(Graphics2D g, String time, Consumer<Graphics2D> cards) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        text(g, "Rules", font(MONO_B, 26, 0), INK, 24, 96, -1);
        cards.accept(g);
        g.setColor(INK);
        g.fill(rr(326, SH - 164, 64, 64, 18));
        icon(g, "plus", 358, SH - 132, 26, WHITE);
        navBar(g, 1);
        statusBar(g, time);
    }

    static void limitCard(Graphics2D g, double y, double used, double reached, boolean emph) {
        card(g, 16, y, 380, 136, emph);
        tile(g, "hourglass", 32, y + 16);
        eyebrow(g, "Daily limit", 88, y + 34, GREY, -1);
        text(g, "30 min a day", font(INTER_SB, 17, 0), INK, 88, y + 56, -1);
        appIcon(g, "play", 352, y + 18, 28, false);
        appIcon(g, "chat", 328, y + 18, 28, false);
        int usedMin = (int) Math.round(used * 30);
        if (reached < 1) {
            Composite o = alpha(g, 1 - reached);
            text(g, (30 - usedMin) + " min left today", font(INTER_SB, 14, 0), INK, 32, y + 96, -1);
            text(g, usedMin + " min used of 30 min", font(INTER, 13, 0), GREY, 380, y + 96, 1);
            monoBar(g, 32, y + 110, 348, 6, used);
            g.setComposite(o);
        }
        if (reached > 0) {
            Composite o = alpha(g, reached);
            chip(g, "Limit reached. Blocked until 00:00.", 32, y + 86, true);
            g.setComposite(o);
        }
    }

    static void scheduleCard(Graphics2D g, double y, double fill, double nowH, String status, boolean inverse,
                             double statusA, double lockA, boolean emph) {
        double h = 164 + 46 * easeOut(lockA);
        card(g, 16, y, 380, h, emph);
        tile(g, "moon", 32, y + 16);
        eyebrow(g, "Scheduled block", 88, y + 34, GREY, -1);
        text(g, "22:00 – 07:00", font(INTER_SB, 17, 0), INK, 88, y + 56, -1);
        text(g, "Every day", font(INTER, 13, 0), GREY, 380, y + 56, 1);
        appIcon(g, "game", 352, y + 18, 28, false);
        // 24-hour strip
        double x0 = 32, w = 348, sy = y + 78;
        g.setColor(TRACK);
        g.fill(rr(x0, sy, w, 10, 5));
        double f1 = easeInOut(fill / 0.45), f2 = easeInOut((fill - 0.35) / 0.65);
        g.setColor(INK);
        if (f1 > 0) g.fill(rr(x0 + w * 22 / 24.0, sy, w * 2 / 24.0 * f1, 10, 5));
        if (f2 > 0) g.fill(rr(x0, sy, w * 7 / 24.0 * f2, 10, 5));
        String[] lab = {"00", "06", "12", "18", "24"};
        for (int k = 0; k < 5; k++) text(g, lab[k], font(MONO_R, 10, 0), GREY, x0 + w * k / 4.0, sy + 28, k == 0 ? -1 : k == 4 ? 1 : 0);
        double nx = x0 + w * nowH / 24.0;
        g.setColor(WHITE);
        g.fill(new Rectangle2D.Double(nx - 3, sy - 5, 6, 20));
        g.setColor(INK);
        g.fill(new Rectangle2D.Double(nx - 1, sy - 3, 2, 16));
        if (statusA > 0) {
            Composite o = alpha(g, statusA);
            chip(g, status, 32, y + 120, inverse);
            g.setComposite(o);
        }
        if (lockA > 0) {
            double s = 0.85 + 0.15 * backOut(lockA);
            Composite o = alpha(g, clamp(lockA * 2));
            AffineTransform tr = g.getTransform();
            g.translate(32, y + 162);
            g.scale(s, s);
            lockBadge(g, "Locked · 6 d left · until 21 Dec, 22:30");
            g.setTransform(tr);
            g.setComposite(o);
        }
    }

    static void lockBadge(Graphics2D g, String s) {
        Font f = font(MONO_M, 11.5, 0.02);
        double w = adv(g, s, f) + 40;
        g.setColor(INK);
        g.fill(rr(0, 0, w, 30, 8));
        icon(g, "lock", 17, 15, 14, WHITE);
        text(g, s, f, WHITE, 30, 19.5, -1);
    }

    static void notification(Graphics2D g, double y, String title, String body) {
        Composite o = alpha(g, 0.10);
        g.setColor(INK);
        g.fill(rr(14, y + 4, 384, 84, 22));
        g.setComposite(o);
        g.setColor(WHITE);
        g.fill(rr(12, y, 388, 84, 22));
        g.setColor(INK);
        g.fill(circle(42, y + 30, 13));
        heldRing(g, 42, y + 30, 5.2, 1.9, 1.5, 288, WHITE);
        text(g, "Fudoshin · now", font(INTER, 12, 0), GREY, 64, y + 26, -1);
        text(g, title, font(INTER_SB, 15, 0), INK, 64, y + 48, -1);
        text(g, body, font(INTER, 13, 0), GREY, 64, y + 68, -1);
    }

    /** The block screen: a daily limit (with the exit button), or tamper protection. */
    static void blockScreen(Graphics2D g, boolean tamper, double exitPress) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        g.setColor(WHITE);
        g.fill(rr(162, 104, 88, 88, 24));
        g.setColor(HAIR);
        g.setStroke(new BasicStroke(1f));
        g.draw(rr(162, 104, 88, 88, 24));
        if (tamper) icon(g, "lock", 206, 148, 40, INK);
        else appIcon(g, "chat", 178, 120, 56, true);
        Font title = font(MONO_B, 25, -0.01);
        double by;
        if (tamper) {
            text(g, "This is protected", title, INK, 206, 246, 0);
            text(g, "right now", title, INK, 206, 278, 0);
            by = para(g, "Fudoshin's settings, turning it off and uninstalling it are locked.", font(INTER, 15.5, 0), GREY, 206, 314, 330, 22, 0);
            para(g, "This lasts until your cold turkey and locked rules end.", font(INTER, 15.5, 0), GREY, 206, by + 10, 330, 22, 0);
        } else {
            text(g, "Daily limit reached", title, INK, 206, 250, 0);
            para(g, "You've used today's time for Social & Video. It opens again at 00:00.", font(INTER, 15.5, 0), GREY, 206, 286, 330, 22, 0);
        }
        g.setColor(INK);
        g.fill(rr(41, 410, 330, 52, 26));
        text(g, "Go home", font(MONO_B, 15, 0.02), WHITE, 206, 441, 0);
        if (!tamper) {
            text(g, "Use emergency exit (2 left)", font(MONO_M, 14, 0), INK, 206, 500, 0);
            tap(g, 206, 495, exitPress);
        }
    }

    // ---- 4: schedules and locks

    static void scrSchedule(Graphics2D g, double t) {
        double c1 = cs(4, 1), c2 = cs(4, 2);
        double fill = clamp((t - c1 + 0.1) / 1.3);
        double statusA = clamp((t - c1 - 1.2) / 0.25);
        double lockA = clamp((t - c2 - 0.15) / 0.45);
        double toastA = Math.min(clamp((t - c2 - 1.0) / 0.25), 1);
        rulesScreen(g, "22:30", gg -> {
            scheduleCard(gg, 118, fill, 22.5, "Blocking now, until 07:00", true, statusA, lockA, lockA > 0.3);
            limitCard(gg, 118 + 164 + 46 * easeOut(lockA) + 16, 1, 1, false);
        });
        if (toastA > 0) {
            Composite o = alpha(g, toastA);
            double y = 560 + (1 - easeOut(toastA)) * 16;
            Font f = font(INTER_SB, 14, 0);
            String s = "You can only make this rule stricter.";
            double w = adv(g, s, f) + 56;
            g.setColor(INK);
            g.fill(rr(206 - w / 2, y, w, 46, 14));
            icon(g, "lock", 206 - w / 2 + 24, y + 23, 15, WHITE);
            text(g, s, f, WHITE, 206 - w / 2 + 40, y + 28, -1);
            g.setComposite(o);
        }
    }

    // ---- 5: cold turkey

    static final String[] CT_CHIPS = {"30 min", "1 h", "8 h", "1 day", "3 days", "Custom"};

    static void scrColdTurkey(Graphics2D g, double t) {
        double c1 = cs(5, 1), c2 = cs(5, 2), c3 = cs(5, 3);
        double mode = easeInOut((t - (c1 + 0.55 * (c2 - c1))) / 0.3);
        int chip = -1;
        double span = c3 - c2;
        if (t > c2 + 0.05) chip = 0;
        if (t > c2 + 0.38 * span) chip = 2;
        if (t > c2 + 0.72 * span) chip = 4;
        double endsA = clamp((t - (c2 + 0.75 * span)) / 0.3);
        double dlg = easeOut((t - c3 + 0.05) / 0.3);
        double left = dur(5) - c3;
        double h0 = c3 + Math.min(0.45, 0.15 * left), h1 = h0 + Math.min(1.3, 0.4 * left);
        double hold = clamp((t - h0) / (h1 - h0));
        double home = easeInOut((t - h1 - 0.05) / 0.3);
        if (home < 1) {
            ctSetup(g, mode, chip, endsA);
            if (dlg > 0) ctConfirm(g, dlg, hold);
            statusBar(g, "21:00");
        }
        if (home > 0) {
            Composite o = alpha(g, home);
            double since = Math.max(0, t - h1);
            homeColdTurkey(g, 3 * 86400 - since);
            g.setComposite(o);
        }
    }

    static void ctSetup(Graphics2D g, double mode, int chip, double endsA) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        icon(g, "close", 34, 80, 22, INK);
        text(g, "Start cold turkey", font(MONO_B, 20, 0), INK, 62, 87, -1);
        text(g, "What do you want to block?", font(INTER_SB, 17, 0), INK, 24, 136, -1);
        option(g, 150, "Selected apps", "Pick the apps to block. Everything else works as usual.", 1 - mode);
        option(g, 254, "Everything except", "Every app is blocked except the ones you keep. Good for deep focus.", mode);
        text(g, "How long?", font(INTER_SB, 17, 0), INK, 24, 384, -1);
        double x = 24, y = 398;
        Font f = font(INTER_SB, 14, 0);
        for (int k = 0; k < CT_CHIPS.length; k++) {
            double w = adv(g, CT_CHIPS[k], f) + 32;
            if (x + w > 390) { x = 24; y += 48; }
            boolean sel = k == chip;
            g.setColor(sel ? INK : WHITE);
            g.fill(rr(x, y, w, 38, 10));
            if (!sel) {
                g.setColor(HAIR);
                g.setStroke(new BasicStroke(1f));
                g.draw(rr(x, y, w, 38, 10));
            }
            text(g, CT_CHIPS[k], f, sel ? WHITE : INK, x + w / 2, y + 24, 0);
            x += w + 8;
        }
        if (endsA > 0) {
            Composite o = alpha(g, endsA);
            text(g, "Ends 17 Dec, 21:00", font(INTER, 14, 0), GREY, 24, 516, -1);
            g.setComposite(o);
        }
        g.setColor(INK);
        g.fill(rr(24, 540, 364, 52, 26));
        text(g, "Start", font(MONO_B, 15, 0.02), WHITE, 206, 571, 0);
    }

    static void option(Graphics2D g, double y, String title, String body, double sel) {
        g.setColor(WHITE);
        g.fill(rr(16, y, 380, 92, 16));
        g.setColor(mix(HAIR, INK, sel));
        g.setStroke(new BasicStroke((float) (1 + 0.6 * sel)));
        g.draw(rr(16, y, 380, 92, 16));
        g.setColor(mix(OUTLINE, INK, sel));
        g.setStroke(new BasicStroke(1.8f));
        g.draw(circle(44, y + 30, 10));
        if (sel > 0.01) {
            g.setColor(INK);
            g.fill(circle(44, y + 30, 5.5 * sel));
        }
        text(g, title, font(INTER_SB, 16, 0), INK, 68, y + 35, -1);
        para(g, body, font(INTER, 13, 0), GREY, 68, y + 57, 310, 18, -1);
    }

    static void ctConfirm(Graphics2D g, double a, double hold) {
        Composite o = alpha(g, a);
        g.setColor(new Color(0, 0, 0, 115));
        g.fillRect(0, 0, 412, (int) SH + 2);
        AffineTransform tr = g.getTransform();
        double s = 0.94 + 0.06 * a;
        g.translate(206, 330);
        g.scale(s, s);
        g.translate(-206, -330);
        g.setColor(WHITE);
        g.fill(rr(24, 176, 364, 300, 28));
        text(g, "Start cold turkey?", font(MONO_B, 22, 0), INK, 48, 222, -1);
        double y = para(g, "You won't be able to stop this until 17 Dec, 21:00.", font(INTER, 15.5, 0), INK, 48, 256, 316, 22, -1);
        para(g, "Emergency exits don't work on a cold turkey.", font(INTER, 13.5, 0), GREY, 48, y + 6, 316, 19, -1);
        double bx = 48, by = 380, bw = 316, bh = 56;
        g.setColor(INK);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(rr(bx, by, bw, bh, 28));
        String label = hold <= 0 ? "Hold for 5 seconds to start"
                : hold >= 1 ? "Starting…" : "Keep holding… " + (5 - (int) Math.floor(hold * 5));
        Font f = font(MONO_B, 14, 0.02);
        text(g, label, f, INK, bx + bw / 2, by + 34, 0);
        if (hold > 0) {
            Shape old = g.getClip();
            Shape fillShape = new Area(rr(bx, by, bw, bh, 28));
            ((Area) fillShape).intersect(new Area(new Rectangle2D.Double(bx, by, bw * hold, bh)));
            g.setColor(INK);
            g.fill(fillShape);
            g.clip(fillShape);
            text(g, label, f, WHITE, bx + bw / 2, by + 34, 0);
            g.setClip(old);
        }
        g.setTransform(tr);
        g.setComposite(o);
    }

    static void homeColdTurkey(Graphics2D g, double secsLeft) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        topBarHome(g);
        eyebrow(g, "Cold turkey active", 206, 136, GREY, 0);
        double p = 1 - secsLeft / (3 * 86400.0);
        ring(g, 206, 268, 112, 10, Math.max(p, 0.004));
        eyebrow(g, "Left", 206, 238, GREY, 0);
        text(g, countdown(secsLeft), font(MONO_M, 27, -0.02), INK, 206, 278, 0);
        text(g, (int) Math.floor(p * 100) + "% done", font(MONO_M, 12, 0), GREY, 206, 306, 0);
        para(g, "Blocking everything except 2 apps you kept", font(INTER_SB, 15.5, 0), INK, 206, 418, 330, 21, 0);
        para(g, "Ends 17 Dec, 21:00. It can't be stopped early.", font(INTER, 14, 0), GREY, 206, 442, 330, 20, 0);
        g.setColor(INK);
        g.setStroke(new BasicStroke(1.3f));
        g.draw(rr(76, 472, 260, 48, 24));
        text(g, "Extend cold turkey", font(MONO_B, 14, 0.02), INK, 206, 501, 0);
        card(g, 16, 548, 380, 118, false);
        eyebrow(g, "Today", 32, 576, GREY, -1);
        text(g, "1 h 12 min used", font(INTER_SB, 15, 0), INK, 32, 600, -1);
        monoBar(g, 32, 618, 348, 6, 0.8);
        text(g, "Back tomorrow", font(INTER, 13, 0), GREY, 380, 646, 1);
        navBar(g, 0);
        statusBar(g, "21:00");
    }

    static void topBarHome(Graphics2D g) {
        heldRing(g, 34, 79, 8.5, 3, 2.5, 288, INK);
        text(g, "FUDOSHIN", font(MONO_B, 16, 0.24), INK, 52, 85, -1);
        Font f = font(MONO_M, 11, 0.12);
        String s = "PROTECTED";
        double w = adv(g, s, f) + 34, x = 396 - w;
        g.setColor(INK);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(rr(x, 65, w, 28, 14));
        g.fill(circle(x + 15, 79, 3));
        text(g, s, f, INK, x + 24, 83, -1);
    }

    // ---- 6: adult filter

    static void scrFilter(Graphics2D g, double t) {
        double c0 = cs(6, 0), c1 = cs(6, 1);
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        icon(g, "back", 34, 80, 22, INK);
        text(g, "Adult filter", font(MONO_B, 22, 0), INK, 62, 88, -1);
        card(g, 16, 112, 380, 92, true);
        g.setColor(INK);
        g.fill(circle(52, 158, 19));
        double ck = easeOut((t - 0.15) / 0.45);
        if (ck > 0) checkMark(g, 52, 158, 22, ck, WHITE);
        text(g, "Adult filter is on", font(INTER_SB, 17, 0), INK, 84, 152, -1);
        text(g, "family-filter-dns.cleanbrowsing.org", font(MONO_R, 11.5, 0), GREY, 84, 176, -1);
        String[][] rows = {{"Adult sites", "Every browser and app", "BLOCKED"},
                {"Google & Bing", "Search results", "SAFESEARCH"},
                {"YouTube", "Videos", "RESTRICTED"}};
        double[] at = {c0 + 1.3, c1 + 0.05, c1 + 0.5};
        card(g, 16, 220, 380, 210, false);
        for (int k = 0; k < 3; k++) {
            double y = 220 + k * 70;
            if (k > 0) {
                g.setColor(HAIR);
                g.fill(new Rectangle2D.Double(32, y, 348, 1));
            }
            double a = easeOut((t - at[k]) / 0.35);
            Composite base = alpha(g, 0.35 + 0.65 * a);
            text(g, rows[k][0], font(INTER_SB, 16, 0), INK, 32, y + 32, -1);
            text(g, rows[k][1], font(INTER, 13, 0), GREY, 32, y + 52, -1);
            g.setComposite(base);
            if (a > 0) {
                Composite o = alpha(g, a);
                AffineTransform tr = g.getTransform();
                g.translate((1 - a) * 14, 0);
                tag(g, rows[k][2], 380, y + 35);
                g.setTransform(tr);
                g.setComposite(o);
            }
        }
        double na = easeOut((t - c1 - 1.1) / 0.4);
        if (na > 0) {
            Composite o = alpha(g, na);
            para(g, "While the filter is on, turning it off or uninstalling Fudoshin takes 24 hours.",
                    font(INTER, 13.5, 0), GREY, 24, 462, 364, 19, -1);
            g.setComposite(o);
        }
        statusBar(g, "21:01");
    }

    // ---- 7: tamper protection

    static void scrTamper(Graphics2D g, double t) {
        double tapAt = cs(7, 0) + 1.15;
        appInfo(g, clamp((t - tapAt) / 0.45));
        double b = easeOut((t - tapAt - 0.3) / 0.42);
        if (b > 0) {
            AffineTransform o = g.getTransform();
            g.translate(0, (1 - b) * SH);
            blockScreen(g, true, 0);
            g.setTransform(o);
        }
        statusBar(g, "21:05");
    }

    static void appInfo(Graphics2D g, double tapP) {
        g.setColor(rgb(0xFAFAF8));
        g.fillRect(0, 0, 412, (int) SH + 2);
        icon(g, "back", 34, 80, 22, INK);
        text(g, "App info", font(INTER, 22, 0), INK, 64, 88, -1);
        g.setColor(INK);
        g.fill(circle(206, 168, 40));
        heldRing(g, 206, 168, 18.9, 6.7, 5.6, 288, WHITE);
        text(g, "Fudoshin", font(INTER_SB, 22, 0), INK, 206, 238, 0);
        String[] labels = {"Open", "Uninstall", "Force stop"};
        String[] icons = {"open", "trash", "stop"};
        for (int k = 0; k < 3; k++) {
            double x = 22 + k * 128;
            g.setColor(WHITE);
            g.fill(rr(x, 270, 112, 78, 18));
            g.setColor(HAIR);
            g.setStroke(new BasicStroke(1f));
            g.draw(rr(x, 270, 112, 78, 18));
            icon(g, icons[k], x + 56, 298, 22, INK);
            text(g, labels[k], font(INTER, 13.5, 0), INK, x + 56, 334, 0);
        }
        tap(g, 206, 309, tapP);
        String[][] rows = {{"Notifications", "On"}, {"Permissions", "Accessibility, usage access"},
                {"Storage & cache", "4.6 MB used"}, {"Battery", "Unrestricted"}};
        for (int k = 0; k < rows.length; k++) {
            double y = 372 + k * 64;
            text(g, rows[k][0], font(INTER, 16.5, 0), INK, 24, y + 26, -1);
            text(g, rows[k][1], font(INTER, 13.5, 0), GREY, 24, y + 47, -1);
        }
    }

    // ---- 8: emergency exits

    static void scrExit(Graphics2D g, double t) {
        double c1 = cs(8, 1);
        double press = clamp((t - 0.45) / 0.45);
        double dlg = easeOut((t - 0.75) / 0.25) * (1 - easeIn((t - c1 - 0.5) / 0.2));
        double wait = clamp((t - 1.0) / Math.max(0.5, c1 - 1.15));
        int left = wait >= 1 ? 0 : 10 - (int) Math.floor(wait * 10);
        double useTap = clamp((t - c1 - 0.15) / 0.4);
        double home = easeInOut((t - c1 - 0.6) / 0.3);
        if (home < 1) {
            blockScreen(g, false, press);
            if (dlg > 0) exitDialog(g, dlg, left, useTap);
            statusBar(g, "14:00");
        }
        if (home > 0) {
            Composite o = alpha(g, home);
            homePaused(g, 15 * 60 - Math.max(0, t - c1 - 0.6));
            g.setComposite(o);
        }
    }

    static void exitDialog(Graphics2D g, double a, int waitLeft, double tapP) {
        Composite o = alpha(g, a);
        g.setColor(new Color(0, 0, 0, 115));
        g.fillRect(0, 0, 412, (int) SH + 2);
        g.setColor(WHITE);
        g.fill(rr(24, 150, 364, 290, 28));
        text(g, "Use an emergency exit?", font(MONO_B, 20, 0), INK, 48, 196, -1);
        text(g, "You have 2 exits left this month.", font(INTER_SB, 15, 0), INK, 48, 230, -1);
        para(g, "All time rules pause for 15 minutes, then everything starts again by itself. A cold turkey and the adult filter keep working.",
                font(INTER, 14, 0), GREY, 48, 262, 316, 20, -1);
        Font f = font(MONO_B, 14, 0.02);
        text(g, "Not now", font(MONO_M, 14, 0), INK, 118, 403, 0);
        double bx = 196, by = 376, bw = 168;
        if (waitLeft > 0) {
            g.setColor(CONT);
            g.fill(rr(bx, by, bw, 44, 22));
            text(g, "Wait " + waitLeft + (waitLeft == 1 ? " second" : " seconds"), f, OUTLINE, bx + bw / 2, by + 27, 0);
        } else {
            g.setColor(INK);
            g.fill(rr(bx, by, bw, 44, 22));
            text(g, "Use exit", f, WHITE, bx + bw / 2, by + 27, 0);
            tap(g, bx + bw / 2, by + 22, tapP);
        }
        g.setComposite(o);
    }

    static void homePaused(Graphics2D g, double secsLeft) {
        g.setColor(PAPER);
        g.fillRect(0, 0, 412, (int) SH + 2);
        topBarHome(g);
        g.setColor(INK);
        g.fill(rr(16, 112, 380, 70, 16));
        eyebrow(g, "Emergency exit", 32, 138, D_GREY, -1);
        text(g, "Time rules paused until 14:15", font(INTER_SB, 15, 0), WHITE, 32, 163, -1);
        long s = (long) Math.ceil(secsLeft);
        text(g, String.format("%02d:%02d", s / 60, s % 60), font(MONO_M, 22, 0), WHITE, 380, 156, 1);
        eyebrow(g, "Today · 2 daily limits", 206, 222, GREY, 0);
        ring(g, 206, 340, 104, 10, 0.87);
        eyebrow(g, "Left today", 206, 316, GREY, 0);
        text(g, "12 min", font(MONO_M, 32, -0.02), INK, 206, 356, 0);
        text(g, "of 1 h 30 min", font(INTER, 13, 0), GREY, 206, 380, 0);
        g.setColor(INK);
        g.fill(rr(66, 474, 280, 52, 26));
        icon(g, "lock", 108, 500, 16, WHITE);
        text(g, "Start cold turkey", font(MONO_B, 15, 0.02), WHITE, 218, 505, 0);
        para(g, "Block apps for a set time. Once it starts, it can't be stopped.", font(INTER, 13.5, 0), GREY, 206, 552, 320, 19, 0);
        navBar(g, 0);
        statusBar(g, "14:00");
    }

    // ---------------------------------------------------------------- 9: privacy

    static void privacy(Graphics2D g, double t) {
        g.setColor(PAPER);
        g.fillRect(0, 0, W, H);
        if (t < 0.75) {
            drawInto(SCR_A, sg -> { sg.scale(S, S); screen(sg, 8, dur(8)); });
            phone(g, PX, PY + easeIn(t / 0.75) * 1500, SCR_A, null, 0);
        }
        topLabel(g, 9, t);
        String[] big = {"NO ACCOUNT.", "NO ADS.", "NO INTERNET ACCESS."};
        for (int k = 0; k < 3; k++) {
            double a = easeOut((t - cs(9, k) + 0.05) / 0.3);
            if (a <= 0) continue;
            Composite o = alpha(g, a);
            text(g, big[k], font(MONO_B, 78, -0.01), INK, 540, 760 + 128 * k + (1 - a) * 30, 0);
            g.setComposite(o);
        }
        double a = easeOut((t - cs(9, 3) + 0.05) / 0.35);
        if (a > 0) {
            Composite o = alpha(g, a);
            g.setColor(INK);
            g.fill(new Rectangle2D.Double(480, 1120, 120, 3));
            text(g, "Everything stays", font(INTER_SB, 60, -0.01), INK, 540, 1236 + (1 - a) * 24, 0);
            text(g, "on your phone.", font(INTER_SB, 60, -0.01), INK, 540, 1308 + (1 - a) * 24, 0);
            g.setComposite(o);
        }
    }

    // ---------------------------------------------------------------- 10: end card

    static void endCard(Graphics2D g, double t) {
        g.setColor(DARK);
        g.fillRect(0, 0, W, H);
        double ra = easeOut((t - 0.1) / 0.9);
        heldRing(g, 540, 760, 120, 42, 35 * backOut((t - 0.75) / 0.4), 288 * ra, D_INK);
        double a0 = easeOut((t - cs(10, 0) + 0.1) / 0.4);
        Composite o = alpha(g, a0);
        text(g, "FUDOSHIN", font(MONO_B, 104, 0.24), D_INK, 540 + 0.12 * 104, 1050 + (1 - a0) * 22, 0);
        g.setComposite(o);
        double a1 = easeOut((t - cs(10, 1) + 0.05) / 0.4);
        o = alpha(g, a1);
        text(g, "An immovable mind.", font(INTER, 52, -0.01), D_GREY, 540, 1140 + (1 - a1) * 18, 0);
        g.setComposite(o);
        double a2 = easeOut((t - cs(10, 2) + 0.05) / 0.4);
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

    // ---------------------------------------------------------------- captions

    static void caption(Graphics2D g, int i, double t, double top, Color c, double size) {
        List<Chunk> ch = L[i].chunks;
        Font f = font(INTER_SB, size, -0.01);
        for (int k = 0; k < ch.size(); k++) {
            double a0 = ch.get(k).start() - SS[i] - 0.1;
            double a1 = k + 1 < ch.size() ? ch.get(k + 1).start() - SS[i] - 0.1 : dur(i) - 0.05;
            if (t < a0 || t > a1) continue;
            double in = easeOut((t - a0) / 0.22), out = clamp((a1 - t) / 0.12);
            Composite o = alpha(g, Math.min(in, out));
            para(g, ch.get(k).text(), f, c, 540, top + (1 - in) * 18, 940, size * 1.2, 0);
            g.setComposite(o);
        }
    }

    // ---------------------------------------------------------------- shared pieces (screen units are dp)

    static void statusBar(Graphics2D g, String time) {
        text(g, time, font(MONO_M, 14, 0), INK, 28, 28, -1);
        g.setColor(INK);
        g.fill(circle(206, 21, 6.5));
        icon(g, "wifi", 352, 22, 17, INK);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(rr(366, 16, 22, 12, 3.5));
        g.fill(rr(368.5, 18.5, 14, 7, 1.5));
        g.fill(rr(389, 19.5, 2.2, 5, 1));
    }

    static void navBar(Graphics2D g, int sel) {
        double y = SH - 82;
        g.setColor(WHITE);
        g.fill(new Rectangle2D.Double(0, y, 412, 84));
        g.setColor(HAIR);
        g.fill(new Rectangle2D.Double(0, y, 412, 1));
        String[] names = {"Home", "Rules", "Settings"};
        String[] icons = {"home", "list", "gear"};
        for (int k = 0; k < 3; k++) {
            double cx = 412 * (k + 0.5) / 3;
            if (k == sel) {
                g.setColor(INK);
                g.fill(rr(cx - 30, y + 12, 60, 32, 16));
            }
            icon(g, icons[k], cx, y + 28, 22, k == sel ? WHITE : GREY);
            text(g, names[k], font(k == sel ? INTER_SB : INTER, 12, 0), k == sel ? INK : GREY, cx, y + 62, 0);
        }
    }

    static void card(Graphics2D g, double x, double y, double w, double h, boolean emph) {
        Shape s = rr(x, y, w, h, 16);
        g.setColor(WHITE);
        g.fill(s);
        g.setStroke(new BasicStroke(emph ? 1.6f : 1f));
        g.setColor(emph ? INK : HAIR);
        g.draw(s);
    }

    static void tile(Graphics2D g, String glyph, double x, double y) {
        g.setColor(CONT);
        g.fill(rr(x, y, 44, 44, 12));
        icon(g, glyph, x + 22, y + 22, 22, INK);
    }

    static void chip(Graphics2D g, String s, double x, double y, boolean inverse) {
        Font f = font(INTER_SB, 13, 0);
        double w = adv(g, s, f) + 24;
        g.setColor(inverse ? INK : CONT);
        g.fill(rr(x, y, w, 30, 8));
        text(g, s, f, inverse ? WHITE : INK, x + 12, y + 20, -1);
    }

    static void tag(Graphics2D g, String s, double right, double cy) {
        Font f = font(MONO_M, 11, 0.12);
        double w = adv(g, s, f) + 20;
        g.setColor(INK);
        g.fill(rr(right - w, cy - 13, w, 26, 7));
        text(g, s, f, WHITE, right - w + 10, cy + 4, -1);
    }

    static void eyebrow(Graphics2D g, String s, double x, double y, Color c, int align) {
        text(g, s.toUpperCase(), font(MONO_M, 11, 0.16), c, x, y, align);
    }

    static void monoBar(Graphics2D g, double x, double y, double w, double h, double f) {
        g.setColor(TRACK);
        g.fill(rr(x, y, w, h, h / 2));
        if (f > 0) {
            g.setColor(INK);
            g.fill(rr(x, y, Math.max(h, w * clamp(f)), h, h / 2));
        }
    }

    static void ring(Graphics2D g, double cx, double cy, double r, double sw, double p) {
        g.setStroke(new BasicStroke((float) sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(TRACK);
        g.draw(circle(cx, cy, r));
        g.setColor(INK);
        g.draw(new Arc2D.Double(cx - r, cy - r, 2 * r, 2 * r, 90, -360 * clamp(p), Arc2D.OPEN));
    }

    /** The held ring: [sweep] degrees clockwise from 12 o'clock, with a dot in the middle. */
    static void heldRing(Graphics2D g, double cx, double cy, double r, double sw, double dot, double sweep, Color c) {
        g.setColor(c);
        if (sweep > 0.05) {
            g.setStroke(new BasicStroke((float) sw, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.draw(new Arc2D.Double(cx - r, cy - r, 2 * r, 2 * r, 90, -sweep, Arc2D.OPEN));
        }
        if (dot > 0.05) g.fill(circle(cx, cy, dot));
    }

    /** Placeholder apps: a grey tile with a simple glyph (no real brands). */
    static void appIcon(Graphics2D g, String glyph, double x, double y, double size, boolean faded) {
        Color bg = switch (glyph) {
            case "play" -> rgb(0x1F1F1F);
            case "chat" -> rgb(0x3C3C3C);
            default -> rgb(0x6A6A6A);
        };
        if (faded) bg = rgb(0xA6A6A2);
        g.setColor(WHITE);
        g.fill(rr(x - 1.5, y - 1.5, size + 3, size + 3, size * 0.28 + 1.5));
        g.setColor(bg);
        g.fill(rr(x, y, size, size, size * 0.28));
        icon(g, glyph, x + size / 2, y + size / 2, size * 0.56, WHITE);
    }

    static void tap(Graphics2D g, double cx, double cy, double p) {
        if (p <= 0 || p >= 1) return;
        double r = 16 + 30 * easeOut(p);
        Composite o = alpha(g, 0.22 * (1 - p));
        g.setColor(INK);
        g.fill(circle(cx, cy, r));
        g.setComposite(o);
        o = alpha(g, 0.35 * (1 - p));
        g.fill(circle(cx, cy, 16));
        g.setComposite(o);
    }

    static void checkMark(Graphics2D g, double cx, double cy, double size, double p, Color c) {
        Path2D path = new Path2D.Double();
        double s = size / 24.0, x = cx - size / 2, y = cy - size / 2;
        double[][] pts = {{5, 12.5}, {10, 17}, {19, 7.5}};
        double l1 = Math.hypot(5, 4.5), l2 = Math.hypot(9, 9.5), want = (l1 + l2) * clamp(p);
        path.moveTo(x + pts[0][0] * s, y + pts[0][1] * s);
        if (want <= l1) {
            double f = want / l1;
            path.lineTo(x + (5 + 5 * f) * s, y + (12.5 + 4.5 * f) * s);
        } else {
            double f = (want - l1) / l2;
            path.lineTo(x + 10 * s, y + 17 * s);
            path.lineTo(x + (10 + 9 * f) * s, y + (17 - 9.5 * f) * s);
        }
        g.setColor(c);
        g.setStroke(new BasicStroke((float) (2.6 * s), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    /** Simple line icons drawn in a 24-unit box. */
    static void icon(Graphics2D g, String name, double cx, double cy, double size, Color c) {
        AffineTransform o = g.getTransform();
        g.translate(cx - size / 2, cy - size / 2);
        g.scale(size / 24.0, size / 24.0);
        g.setColor(c);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (name) {
            case "play" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(8, 5.5);
                p.lineTo(19, 12);
                p.lineTo(8, 18.5);
                p.closePath();
                g.fill(p);
            }
            case "chat" -> {
                Area a = new Area(rr(3, 4, 18, 13, 4.5));
                Path2D p = new Path2D.Double();
                p.moveTo(6.5, 15);
                p.lineTo(6, 21);
                p.lineTo(12, 16);
                p.closePath();
                a.add(new Area(p));
                g.fill(a);
            }
            case "game" -> {
                Area a = new Area(rr(2, 7, 20, 11, 5.5));
                a.subtract(new Area(new Rectangle2D.Double(5.5, 11.5, 6, 2)));
                a.subtract(new Area(new Rectangle2D.Double(7.5, 9.5, 2, 6)));
                a.subtract(new Area(circle(16, 11, 1.3)));
                a.subtract(new Area(circle(18.3, 13.8, 1.3)));
                g.fill(a);
            }
            case "hourglass" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(6.5, 3.5);
                p.lineTo(17.5, 3.5);
                p.lineTo(12, 12);
                p.lineTo(17.5, 20.5);
                p.lineTo(6.5, 20.5);
                p.lineTo(12, 12);
                p.closePath();
                g.draw(p);
                Path2D sand = new Path2D.Double();
                sand.moveTo(8.5, 19.5);
                sand.lineTo(15.5, 19.5);
                sand.lineTo(12, 15.5);
                sand.closePath();
                g.fill(sand);
            }
            case "moon" -> {
                Area a = new Area(circle(12, 12, 8.5));
                a.subtract(new Area(circle(16.5, 8, 7)));
                g.fill(a);
            }
            case "lock" -> {
                g.fill(rr(5, 10.5, 14, 10.5, 2.5));
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                g.draw(new Arc2D.Double(8, 4, 8, 12, 0, 180, Arc2D.OPEN));
                g.draw(new Line2D.Double(8, 10, 8, 11));
                g.draw(new Line2D.Double(16, 10, 16, 11));
            }
            case "home" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(4, 11);
                p.lineTo(12, 4);
                p.lineTo(20, 11);
                p.moveTo(6.5, 9.5);
                p.lineTo(6.5, 20);
                p.lineTo(17.5, 20);
                p.lineTo(17.5, 9.5);
                g.draw(p);
            }
            case "list" -> {
                for (int k = 0; k < 3; k++) {
                    g.draw(new Line2D.Double(9, 6 + 6 * k, 20, 6 + 6 * k));
                    g.fill(circle(5, 6 + 6 * k, 1.5));
                }
            }
            case "gear" -> {
                Area a = new Area(circle(12, 12, 6.5));
                for (int k = 0; k < 8; k++) {
                    Shape tooth = AffineTransform.getRotateInstance(Math.PI / 4 * k, 12, 12)
                            .createTransformedShape(rr(10.3, 2.5, 3.4, 5, 1));
                    a.add(new Area(tooth));
                }
                a.subtract(new Area(circle(12, 12, 2.8)));
                g.fill(a);
            }
            case "plus" -> {
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(12, 5, 12, 19));
                g.draw(new Line2D.Double(5, 12, 19, 12));
            }
            case "close" -> {
                g.draw(new Line2D.Double(6, 6, 18, 18));
                g.draw(new Line2D.Double(18, 6, 6, 18));
            }
            case "back" -> {
                g.draw(new Line2D.Double(20, 12, 5, 12));
                Path2D p = new Path2D.Double();
                p.moveTo(11, 6);
                p.lineTo(5, 12);
                p.lineTo(11, 18);
                g.draw(p);
            }
            case "trash" -> {
                g.draw(new Line2D.Double(4, 6.5, 20, 6.5));
                Path2D p = new Path2D.Double();
                p.moveTo(9, 6.5);
                p.lineTo(9, 3.5);
                p.lineTo(15, 3.5);
                p.lineTo(15, 6.5);
                p.moveTo(6.5, 6.5);
                p.lineTo(7.5, 20.5);
                p.lineTo(16.5, 20.5);
                p.lineTo(17.5, 6.5);
                g.draw(p);
            }
            case "open" -> {
                Path2D p = new Path2D.Double();
                p.moveTo(12, 4.5);
                p.lineTo(4.5, 4.5);
                p.lineTo(4.5, 19.5);
                p.lineTo(19.5, 19.5);
                p.lineTo(19.5, 12);
                p.moveTo(11, 13);
                p.lineTo(19.5, 4.5);
                p.moveTo(14, 4.5);
                p.lineTo(19.5, 4.5);
                p.lineTo(19.5, 10);
                g.draw(p);
            }
            case "stop" -> {
                g.draw(circle(12, 12, 8.5));
                g.draw(new Line2D.Double(6, 6, 18, 18));
            }
            case "wifi" -> {
                g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int k = 1; k <= 3; k++) {
                    double r = 4.2 * k;
                    g.draw(new Arc2D.Double(12 - r, 19 - r, 2 * r, 2 * r, 50, 80, Arc2D.OPEN));
                }
                g.fill(circle(12, 19, 1.6));
            }
            default -> { }
        }
        g.setTransform(o);
    }

    // ---------------------------------------------------------------- text

    static final Map<String, Font> FONTS = new HashMap<>();

    static Font font(Font base, double size, double tracking) {
        return FONTS.computeIfAbsent(base.getFontName() + size + "/" + tracking, k -> {
            Map<TextAttribute, Object> m = new HashMap<>();
            m.put(TextAttribute.SIZE, (float) size);
            if (tracking != 0) m.put(TextAttribute.TRACKING, (float) tracking);
            return base.deriveFont(m);
        });
    }

    static double adv(Graphics2D g, String s, Font f) {
        return s.isEmpty() ? 0 : new TextLayout(s, f, g.getFontRenderContext()).getAdvance();
    }

    /** Draws [s] with its baseline at [y]; align -1 left, 0 centre, 1 right. */
    static double text(Graphics2D g, String s, Font f, Color c, double x, double y, int align) {
        if (s.isEmpty()) return 0;
        TextLayout tl = new TextLayout(s, f, g.getFontRenderContext());
        double w = tl.getAdvance();
        double xx = align < 0 ? x : align == 0 ? x - w / 2 : x - w;
        g.setColor(c);
        tl.draw(g, (float) xx, (float) y);
        return w;
    }

    static List<String> wrap(Graphics2D g, String s, Font f, double maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && adv(g, next, f) > maxW) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** Wraps into as few lines as [maxW] allows, with the lines as even as possible. */
    static List<String> balanced(Graphics2D g, String s, Font f, double maxW) {
        List<String> best = wrap(g, s, f, maxW);
        int n = best.size();
        if (n < 2) return best;
        double lo = maxW * 0.4, hi = maxW;
        for (int k = 0; k < 14; k++) {
            double mid = (lo + hi) / 2;
            List<String> w = wrap(g, s, f, mid);
            if (w.size() <= n) { hi = mid; best = w; } else lo = mid;
        }
        return best;
    }

    /** Wrapped paragraph; returns the baseline after the last line. */
    static double para(Graphics2D g, String s, Font f, Color c, double x, double y, double maxW, double lh, int align) {
        List<String> lines = align == 0 ? balanced(g, s, f, maxW) : wrap(g, s, f, maxW);
        for (int k = 0; k < lines.size(); k++) text(g, lines.get(k), f, c, x, y + k * lh, align);
        return y + lines.size() * lh;
    }

    // ---------------------------------------------------------------- drawing helpers

    static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    static void drawInto(BufferedImage b, Consumer<Graphics2D> fn) {
        Graphics2D g = b.createGraphics();
        g.setComposite(AlphaComposite.Clear);
        g.fillRect(0, 0, b.getWidth(), b.getHeight());
        g.setComposite(AlphaComposite.SrcOver);
        hints(g);
        fn.accept(g);
        g.dispose();
    }

    static void fillImage(Graphics2D g, BufferedImage img, double x, double y, Shape clip, double a) {
        if (a <= 0) return;
        Composite o = alpha(g, a);
        g.setPaint(new TexturePaint(img, new Rectangle2D.Double(x, y, img.getWidth(), img.getHeight())));
        g.fill(clip);
        g.setComposite(o);
    }

    static void revealCircle(Graphics2D g, BufferedImage b, double cx, double cy, double r) {
        if (r <= 0) return;
        g.setPaint(new TexturePaint(b, new Rectangle2D.Double(0, 0, W, H)));
        g.fill(circle(cx, cy, r));
    }

    static Composite alpha(Graphics2D g, double a) {
        Composite old = g.getComposite();
        float base = old instanceof AlphaComposite ac ? ac.getAlpha() : 1f;
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) clamp(a) * base));
        return old;
    }

    static Shape rr(double x, double y, double w, double h, double r) {
        return new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r);
    }

    static Ellipse2D circle(double cx, double cy, double r) {
        return new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);
    }

    static String countdown(double secs) {
        long s = (long) Math.ceil(Math.max(0, secs));
        long d = s / 86400;
        String clock = String.format("%02d:%02d:%02d", s % 86400 / 3600, s % 3600 / 60, s % 60);
        return d > 0 ? d + " d " + clock : clock;
    }

    static Color rgb(int v) { return new Color(v); }

    static Color mix(Color a, Color b, double t) {
        t = clamp(t);
        return new Color((int) lerp(a.getRed(), b.getRed(), t), (int) lerp(a.getGreen(), b.getGreen(), t),
                (int) lerp(a.getBlue(), b.getBlue(), t));
    }

    static double clamp(double x) { return x < 0 ? 0 : x > 1 ? 1 : x; }

    static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    static double easeOut(double x) { x = clamp(x); return 1 - Math.pow(1 - x, 3); }

    static double easeIn(double x) { x = clamp(x); return x * x * x; }

    static double easeInOut(double x) {
        x = clamp(x);
        return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
    }

    static double backOut(double x) {
        x = clamp(x);
        double c1 = 1.70158, c3 = c1 + 1;
        return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
    }
}
