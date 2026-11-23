package com.paperwallah;
import com.paperwallah.model.*;
import com.paperwallah.service.DurationParser;
import com.paperwallah.service.StorageService;
import com.paperwallah.service.TimeEstimator;
import java.io.File;
import java.util.*;
import java.util.regex.Pattern;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.*;

/**
 * Builds the printable documents (question paper, answer key, blueprint) as plain layout nodes: text, boxes, grids and images only.
 * No form controls are used, so the same nodes look identical in the preview and on paper. A node flagged "keep" stays on the same page as the node after it.
 */
public final class PrintLayout {
    public record Options(int fontSize, boolean rollLine) {}
    private static final Pattern OPTION = Pattern.compile("^\\s*\\(?[A-Da-d][).:]\\s+.*");
    private static BorderStroke stroke(double t, double r, double b, double l) { return new BorderStroke(Color.BLACK, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(t, r, b, l)); }
    private static final Border CELL = new Border(stroke(0.8, 0, 0, 0.8)), GRID = new Border(stroke(0, 0.8, 0.8, 0)), BOX = new Border(stroke(0.8, 0.8, 0.8, 0.8)), RULE = new Border(stroke(1.3, 0, 1.3, 0));
    private static final Background GREY = new Background(new BackgroundFill(Color.web("#e4e4e4"), CornerRadii.EMPTY, Insets.EMPTY)), LIGHT = new Background(new BackgroundFill(Color.web("#f2f2f2"), CornerRadii.EMPTY, Insets.EMPTY));
    private final StorageService st; private final Options o; private final double w;
    private static final Pos L = Pos.CENTER_LEFT, C = Pos.CENTER;

    public PrintLayout(StorageService st, Options o, double width) { this.st = st; this.o = o; this.w = width; }

    /** kind is "Question Paper", "Answer Key" or "Blueprint". The analysis is only used by the blueprint (syllabus coverage) and may be null. */
    public List<Node> build(Paper p, String kind, PaperAnalysis a) { return switch (kind) { case "Answer Key" -> answerKey(p); case "Blueprint" -> blueprint(p, a); default -> paper(p); }; }

    /* ---------- small helpers ---------- */
    private Font f(boolean bold) { return Font.font("Serif", bold ? FontWeight.BOLD : FontWeight.NORMAL, o.fontSize()); }
    private Font fs(boolean bold, double size) { return Font.font("Serif", bold ? FontWeight.BOLD : FontWeight.NORMAL, size); }
    private Font mono() { return Font.font("Monospaced", Math.max(8, o.fontSize() - 1)); }
    private Text text(String s, double width, Font font) { Text t = new Text(s); t.setFont(font); t.setWrappingWidth(Math.max(20, width)); return t; }
    private Text centered(String s, Font font) { Text t = text(s, w, font); t.setTextAlignment(TextAlignment.CENTER); return t; }
    private Region gap(double h) { Region r = new Region(); r.setMinHeight(h); r.setPrefHeight(h); r.setMaxHeight(h); return r; }
    private Region grow() { Region r = new Region(); HBox.setHgrow(r, Priority.ALWAYS); return r; }
    private <T extends Node> T keep(T n) { n.setUserData("keep"); return n; }
    private void fixWidth(Region r, double width) { r.setMinWidth(width); r.setPrefWidth(width); r.setMaxWidth(width); }
    private static String cap(String s) { return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(); }
    private List<String> sections(Paper p) { List<String> out = new ArrayList<>(); for (String s : p.getSections()) if (p.getQuestions().stream().anyMatch(q -> q.getSectionName().equals(s))) out.add(s); return out; }
    private List<PaperQuestion> in(Paper p, String sec) { List<PaperQuestion> l = new ArrayList<>(); for (PaperQuestion q : p.getQuestions()) if (q.getSectionName().equals(sec)) l.add(q); return l; }
    private static boolean codeLike(String line) { String t = line.stripTrailing(); return line.startsWith("\t") || line.startsWith("    ") || t.endsWith(";") || t.endsWith("{") || t.endsWith("}"); }
    private static boolean looksLikeCode(String s) { int n = 0, c = 0; for (String l : s.split("\n")) { if (l.isBlank()) continue; n++; if (codeLike(l)) c++; } return n > 1 && c * 2 >= n; }

    private List<Node> header(Paper p) {
        List<Node> out = new ArrayList<>();
        if (!p.getCollege().isBlank()) out.add(centered(p.getCollege().toUpperCase(), fs(true, o.fontSize() + 7)));
        out.add(centered(p.getTitle(), fs(true, o.fontSize() + 4)));
        if (!p.getSubject().isBlank()) out.add(centered(p.getSubject(), fs(false, o.fontSize() + 2)));
        return out;
    }
    private Node infoBar(Paper p) {
        Text l = text(p.getDuration().isBlank() ? "Time: ________" : "Time: " + p.getDuration(), w / 2 - 12, fs(true, o.fontSize())), r = text("Maximum Marks: " + p.getTotalMarks(), w / 2 - 12, fs(true, o.fontSize())); r.setTextAlignment(TextAlignment.RIGHT);
        HBox row = new HBox(l, grow(), r); row.setAlignment(L); row.setPadding(new Insets(5, 4, 5, 4)); row.setBorder(RULE); fixWidth(row, w); return row;
    }
    private Node rollLine() {
        HBox row = new HBox(text("Name: ______________________________", w * 0.58, f(false)), grow(), text("Roll No.: ______________", w * 0.34, f(false))); row.setAlignment(L); fixWidth(row, w); return row;
    }
    private Node instructions(Paper p) {
        if (p.getInstructions().isBlank()) return null;
        VBox b = new VBox(3, text("Instructions", w - 24, fs(true, o.fontSize())), text(p.getInstructions(), w - 24, fs(false, o.fontSize() - 1))); b.setPadding(new Insets(6, 10, 6, 10)); b.setBorder(BOX); fixWidth(b, w); return b;
    }
    private Node sectionBar(String name, List<PaperQuestion> qs) {
        int total = qs.stream().mapToInt(PaperQuestion::getMarks).sum(); boolean same = qs.stream().allMatch(q -> q.getMarks() == qs.get(0).getMarks());
        Text l = text(name, w * 0.62, fs(true, o.fontSize())), r = text(same ? qs.size() + " x " + qs.get(0).getMarks() + " = " + total + " marks" : total + " marks", w * 0.3, fs(true, o.fontSize() - 1)); r.setTextAlignment(TextAlignment.RIGHT);
        HBox bar = new HBox(l, grow(), r); bar.setAlignment(L); bar.setPadding(new Insets(4, 8, 4, 8)); bar.setBackground(GREY); bar.setBorder(BOX); fixWidth(bar, w); return keep(bar);
    }
    private Node image(String path, double bw) {
        if (!st.imageExists(path)) return text("[Image missing: " + path + "]", bw, f(false));
        Image im = new Image(new File(path).toURI().toString()); if (im.isError()) return text("[Image unreadable: " + path + "]", bw, f(false));
        ImageView v = new ImageView(im); v.setPreserveRatio(true); v.setFitWidth(Math.min(bw, 340)); v.setFitHeight(190); return v;
    }

    /* ---------- question text: prose, MCQ options and code blocks ---------- */
    private List<Node> body(String text, double bw) {
        List<Node> out = new ArrayList<>(); StringBuilder prose = new StringBuilder(), code = new StringBuilder(); List<String> opts = new ArrayList<>();
        for (String line : text.replace("\r", "").replace("\t", "    ").split("\n", -1)) {
            if (OPTION.matcher(line).matches()) { flushProse(out, prose, bw); flushCode(out, code, bw); opts.add(line.trim()); }
            else if (codeLike(line)) { flushProse(out, prose, bw); flushOptions(out, opts, bw); code.append(line).append('\n'); }
            else if (line.isBlank() && code.length() > 0) code.append('\n');
            else { flushCode(out, code, bw); flushOptions(out, opts, bw); prose.append(line).append('\n'); }
        }
        flushProse(out, prose, bw); flushCode(out, code, bw); flushOptions(out, opts, bw); return out;
    }
    private void flushProse(List<Node> out, StringBuilder sb, double bw) { String s = sb.toString().stripTrailing(); if (!s.isEmpty()) out.add(text(s, bw, f(false))); sb.setLength(0); }
    private void flushCode(List<Node> out, StringBuilder sb, double bw) {
        String s = sb.toString().stripTrailing(); sb.setLength(0); if (s.isEmpty()) return;
        StackPane sp = new StackPane(text(s, bw - 18, mono())); sp.setAlignment(Pos.TOP_LEFT); sp.setPadding(new Insets(5, 8, 5, 8)); sp.setBackground(LIGHT); sp.setBorder(BOX); fixWidth(sp, bw); out.add(sp);
    }
    private void flushOptions(List<Node> out, List<String> opts, double bw) {
        if (opts.isEmpty()) return; boolean compact = opts.size() <= 4 && opts.stream().allMatch(x -> x.length() <= 30);
        GridPane g = new GridPane(); g.setHgap(12); g.setVgap(2); g.setPadding(new Insets(2, 0, 0, 14));
        if (compact) { double cw = (bw - 14 - 12) / 2; g.getColumnConstraints().addAll(new ColumnConstraints(cw), new ColumnConstraints(cw)); for (int i = 0; i < opts.size(); i++) g.add(text(opts.get(i), cw, f(false)), i % 2, i / 2); }
        else for (int i = 0; i < opts.size(); i++) g.add(text(opts.get(i), bw - 20, f(false)), 0, i);
        out.add(g); opts.clear();
    }

    /* ---------- question paper ---------- */
    private List<Node> paper(Paper p) {
        List<Node> out = header(p); out.add(gap(6)); out.add(infoBar(p));
        if (o.rollLine()) { out.add(gap(8)); out.add(rollLine()); }
        Node ins = instructions(p); if (ins != null) { out.add(gap(8)); out.add(ins); }
        int n = 0;
        for (String sec : sections(p)) { List<PaperQuestion> qs = in(p, sec); out.add(gap(10)); out.add(sectionBar(sec, qs)); for (PaperQuestion q : qs) out.add(questionRow(++n, q)); }
        out.add(gap(8)); out.add(centered("*** End of Question Paper ***", fs(false, o.fontSize() - 1))); return out;
    }
    private Node questionRow(int no, PaperQuestion q) {
        double numW = 32, markW = 54, bodyW = w - numW - markW - 6;
        VBox body = new VBox(4); body.getChildren().addAll(body(q.getQuestionContent(), bodyW)); for (String path : q.getImagePaths()) body.getChildren().add(image(path, bodyW));
        Text num = text(no + ".", numW - 4, fs(true, o.fontSize())), mk = text("[" + q.getMarks() + "]", markW - 4, fs(true, o.fontSize())); mk.setTextAlignment(TextAlignment.RIGHT);
        GridPane g = new GridPane(); g.getColumnConstraints().addAll(new ColumnConstraints(numW), new ColumnConstraints(bodyW), new ColumnConstraints(markW)); g.setPadding(new Insets(7, 0, 3, 0));
        g.add(num, 0, 0); g.add(body, 1, 0); g.add(mk, 2, 0); for (Node x : List.of(num, body, mk)) GridPane.setValignment(x, VPos.TOP); fixWidth(g, w); return g;
    }

    /* ---------- tables ---------- */
    private Node cell(Node content, boolean header, Pos align) {
        StackPane sp = new StackPane(content); sp.setAlignment(align); sp.setPadding(new Insets(4, 6, 4, 6)); sp.setBorder(CELL); if (header) sp.setBackground(GREY); return sp;
    }
    /** Rows hold Strings or Nodes. Rows listed in boldRows are printed bold (for totals). */
    private Node table(double[] weights, String[] heads, List<Object[]> rows, Set<Integer> boldRows, Pos[] align) {
        double sum = Arrays.stream(weights).sum(); double[] cw = new double[weights.length]; GridPane g = new GridPane(); g.setBorder(GRID); fixWidth(g, w);
        for (int i = 0; i < weights.length; i++) { cw[i] = w * weights[i] / sum; g.getColumnConstraints().add(new ColumnConstraints(cw[i])); }
        for (int c = 0; c < heads.length; c++) g.add(cell(text(heads[c], cw[c] - 14, fs(true, o.fontSize() - 1)), true, align[c]), c, 0);
        for (int r = 0; r < rows.size(); r++) for (int c = 0; c < weights.length; c++) {
            Object v = rows.get(r)[c]; Node content;
            if (v instanceof Node n) content = n; else { String s = String.valueOf(v); content = text(s, cw[c] - 14, looksLikeCode(s) ? mono() : fs(boldRows.contains(r), o.fontSize() - 1)); }
            g.add(cell(content, false, align[c]), c, r + 1);
        }
        return g;
    }
    private Node bar(double pct) {
        Region fill = new Region(); double fw = Math.max(1, 68 * Math.min(100, pct) / 100); fill.setMinSize(fw, 8); fill.setPrefSize(fw, 8); fill.setMaxSize(fw, 8); fill.setBackground(new Background(new BackgroundFill(Color.web("#555555"), CornerRadii.EMPTY, Insets.EMPTY)));
        StackPane track = new StackPane(fill); track.setAlignment(L); track.setMinSize(72, 12); track.setPrefSize(72, 12); track.setMaxSize(72, 12); track.setPadding(new Insets(0, 0, 0, 2)); track.setBorder(BOX); return track;
    }
    private Text tableTitle(String s) { return keep(text(s, w, fs(true, o.fontSize() + 1))); }

    /* ---------- answer key ---------- */
    private List<Node> answerKey(Paper p) {
        List<Node> out = header(p); out.add(gap(4)); out.add(centered("ANSWER KEY", fs(true, o.fontSize() + 3))); int n = 0;
        for (String sec : sections(p)) {
            List<PaperQuestion> qs = in(p, sec); out.add(gap(10)); out.add(sectionBar(sec, qs)); List<Object[]> rows = new ArrayList<>();
            for (PaperQuestion q : qs) { String a = q.getAnswerContent() == null || q.getAnswerContent().isBlank() ? "(no answer recorded)" : q.getAnswerContent().replace("\t", "    "); rows.add(new Object[]{++n + ".", a, String.valueOf(q.getMarks())}); if (rows.size() == 10) { out.add(answerTable(rows)); rows = new ArrayList<>(); } }
            if (!rows.isEmpty()) out.add(answerTable(rows));
        }
        out.add(gap(8)); out.add(centered("Total marks: " + p.getTotalMarks(), fs(true, o.fontSize()))); return out;
    }
    private Node answerTable(List<Object[]> rows) { return table(new double[]{9, 79, 12}, new String[]{"Q.No.", "Answer / marking points", "Marks"}, rows, Set.of(), new Pos[]{C, L, C}); }

    /* ---------- blueprint ---------- */
    private List<Node> blueprint(Paper p, PaperAnalysis a) {
        List<Node> out = header(p); out.add(gap(4)); out.add(centered("BLUEPRINT", fs(true, o.fontSize() + 3))); out.add(gap(8));
        List<PaperQuestion> all = p.getQuestions(); int total = p.getTotalMarks(); double minutes = 0; for (PaperQuestion q : all) minutes += TimeEstimator.effective(q.getMarks(), q.getDifficulty(), q.getEstimatedMinutes());
        Integer avail = DurationParser.minutes(p.getDuration()); List<String> secs = sections(p);
        out.add(table(new double[]{14, 14, 14, 30, 28}, new String[]{"Total marks", "Questions", "Sections", "Syllabus coverage", "Estimated time"},
            List.<Object[]>of(new Object[]{String.valueOf(total), String.valueOf(all.size()), String.valueOf(secs.size()), a == null ? "-" : Math.round(a.coveragePercent()) + "% (" + a.coveredCount() + " of " + a.syllabusSize() + " topics)", Math.round(minutes) + " min" + (avail != null ? " of " + avail : "")}), Set.of(), new Pos[]{C, C, C, C, C}));
        out.add(gap(12)); out.add(tableTitle("1.  Section-wise structure")); List<Object[]> rows = new ArrayList<>(); int cnt = 0;
        for (String sec : secs) {
            Map<Integer, List<PaperQuestion>> byMarks = new TreeMap<>(); for (PaperQuestion q : in(p, sec)) byMarks.computeIfAbsent(q.getMarks(), k -> new ArrayList<>()).add(q);
            for (Map.Entry<Integer, List<PaperQuestion>> e : byMarks.entrySet()) {
                List<PaperQuestion> l = e.getValue(); LinkedHashSet<String> tp = new LinkedHashSet<>(), df = new LinkedHashSet<>(), bl = new LinkedHashSet<>();
                for (PaperQuestion q : l) { tp.add(q.getTopic()); df.add(cap(q.getDifficulty().name())); if (q.getBloom() != Bloom.UNKNOWN) bl.add(q.getBloom().label()); }
                rows.add(new Object[]{sec, String.join(", ", tp), String.join(", ", df), bl.isEmpty() ? "-" : String.join(", ", bl), String.valueOf(l.size()), String.valueOf(e.getKey()), String.valueOf(l.size() * e.getKey())}); cnt += l.size();
            }
        }
        rows.add(new Object[]{"Total", "", "", "", String.valueOf(cnt), "", String.valueOf(total)});
        out.add(table(new double[]{19, 28, 13, 13, 8, 8, 11}, new String[]{"Section", "Topics", "Difficulty", "Bloom level", "Questions", "Marks each", "Total marks"}, rows, Set.of(rows.size() - 1), new Pos[]{L, L, L, L, C, C, C}));
        Map<String, int[]> topics = new LinkedHashMap<>(); for (PaperQuestion q : all) { int[] v = topics.computeIfAbsent(q.getTopic(), k -> new int[2]); v[0]++; v[1] += q.getMarks(); }
        rows = new ArrayList<>(); for (Map.Entry<String, int[]> e : topics.entrySet()) rows.add(new Object[]{e.getKey(), String.valueOf(e.getValue()[0]), String.valueOf(e.getValue()[1]), pct(e.getValue()[1], total), bar(total == 0 ? 0 : e.getValue()[1] * 100.0 / total)});
        out.add(gap(12)); out.add(tableTitle("2.  Topic-wise distribution")); out.add(table(new double[]{44, 11, 10, 11, 24}, new String[]{"Topic", "Questions", "Marks", "% of marks", "Share"}, rows, Set.of(), new Pos[]{L, C, C, C, L}));
        int[][] d = new int[3][2]; for (PaperQuestion q : all) { d[q.getDifficulty().ordinal()][0]++; d[q.getDifficulty().ordinal()][1] += q.getMarks(); }
        rows = new ArrayList<>(); for (Difficulty x : Difficulty.values()) rows.add(new Object[]{cap(x.name()), String.valueOf(d[x.ordinal()][0]), String.valueOf(d[x.ordinal()][1]), pct(d[x.ordinal()][1], total), bar(total == 0 ? 0 : d[x.ordinal()][1] * 100.0 / total)});
        out.add(gap(12)); out.add(tableTitle("3.  Difficulty distribution")); out.add(table(new double[]{44, 11, 10, 11, 24}, new String[]{"Level", "Questions", "Marks", "% of marks", "Share"}, rows, Set.of(), new Pos[]{L, C, C, C, L}));
        Map<Bloom, int[]> bm = new EnumMap<>(Bloom.class); for (PaperQuestion q : all) { int[] v = bm.computeIfAbsent(q.getBloom(), k -> new int[2]); v[0]++; v[1] += q.getMarks(); }
        rows = new ArrayList<>(); for (Bloom b : Bloom.values()) { int[] v = bm.get(b); if (v != null) rows.add(new Object[]{b.label(), String.valueOf(v[0]), String.valueOf(v[1]), pct(v[1], total), bar(total == 0 ? 0 : v[1] * 100.0 / total)}); }
        out.add(gap(12)); out.add(tableTitle("4.  Bloom's taxonomy levels")); out.add(table(new double[]{44, 11, 10, 11, 24}, new String[]{"Level", "Questions", "Marks", "% of marks", "Share"}, rows, Set.of(), new Pos[]{L, C, C, C, L}));
        rows = new ArrayList<>(); double sumMin = 0; for (String sec : secs) { double m = 0; int mk = 0; List<PaperQuestion> l = in(p, sec); for (PaperQuestion q : l) { m += TimeEstimator.effective(q.getMarks(), q.getDifficulty(), q.getEstimatedMinutes()); mk += q.getMarks(); } sumMin += m; rows.add(new Object[]{sec, String.valueOf(l.size()), String.valueOf(mk), Math.round(m) + " min"}); }
        rows.add(new Object[]{"Total", String.valueOf(all.size()), String.valueOf(total), Math.round(sumMin) + " min"});
        out.add(gap(12)); out.add(tableTitle("5.  Estimated time")); out.add(table(new double[]{46, 16, 16, 22}, new String[]{"Section", "Questions", "Marks", "Estimated time"}, rows, Set.of(rows.size() - 1), new Pos[]{L, C, C, C}));
        out.add(gap(8)); Text note = text("Estimated times are rule-of-thumb values (1.5 minutes per mark, adjusted for difficulty) unless a time was entered for the question.", w, Font.font("Serif", FontPosture.ITALIC, o.fontSize() - 2)); out.add(note); return out;
    }
    private static String pct(int part, int whole) { return whole == 0 ? "0%" : Math.round(part * 100.0 / whole) + "%"; }
}
