package com.paperwallah;
import com.paperwallah.config.DatabaseManager;
import com.paperwallah.model.*;
import com.paperwallah.service.*;
import com.paperwallah.strategy.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;
import javafx.animation.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.beans.property.*;
import javafx.collections.*;
import javafx.collections.transformation.FilteredList;
import javafx.event.ActionEvent;
import javafx.geometry.*;
import javafx.print.PrinterJob;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import javafx.stage.*;
import javafx.util.Duration;

public class Main extends Application {
    private StorageService st;
    private DatabaseManager db;
    private QuestionService questionSvc; private TopicService topicSvc; private PaperService paperSvc;
    private String firstReport;
    private TextArea dbInfo;
    private TaggingService tagSvc;
    private RelatedQuestionService relatedSvc;
    private PaperIntelligenceService intelSvc; private UsageService usageSvc; private PaperVersionService versionSvc; private BankHealthService healthSvc;
    private CheckBox nrCheck; private Spinner<Integer> nrDays, verSpin; private int excludedByCooldown;
    private VBox healthBody; private Label healthStatus;
    private ListView<Tag> tagList; private TableView<TagRule> ruleTable; private Map<Integer, Integer> tagCounts = new HashMap<>();
    private final ObservableList<Question> bank = FXCollections.observableArrayList();
    private final ObservableList<String> topics = FXCollections.observableArrayList();
    private final ObservableList<Paper> papers = FXCollections.observableArrayList();
    private final QuestionEditService editSvc = new QuestionEditService(bank);
    private final String css = Main.class.getResource("/style.css").toExternalForm();
    private Paper current, printPaper;
    private Stage stage;
    private TabPane tabs;
    private int dragIndex = -1; private double dragSceneY; private Timeline autoScroll; private ScrollPane editorScroll;
    private final Label endZone = new Label("Drop here to move to the end of the paper");
    private final VBox editorBox = new VBox(8), pv = new VBox(6), bpRows = new VBox(6);
    private final List<VBox> cards = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final Label totalLbl = new Label(), sQ = new Label(), sT = new Label(), sP = new Label(), bpStatus = new Label();
    private final TextField bpTarget = new TextField("50");
    private final ChoiceBox<String> printKind = new ChoiceBox<>(FXCollections.observableArrayList("Question Paper", "Answer Key", "Blueprint"));
    private static final Border BLACK = new Border(new BorderStroke(Color.BLACK, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(1.5)));
    private static final ObservableList<Integer> MARKS = FXCollections.observableArrayList(1, 2, 3, 4, 5, 6);

    static class Draft { Bloom bloom = Bloom.UNKNOWN; Double minutes; int id; boolean tagsEnabled; Set<String> manualTags = new LinkedHashSet<>(), excludedTags = new LinkedHashSet<>(); String q = "", a = "", topic = "", section = "Section A"; int marks = 1; Difficulty d = Difficulty.MEDIUM; List<String> imgs = new ArrayList<>(); }

    /** One editable blueprint section (Mode B). */
    private class Row {
        final TextField name = new TextField(); final Spinner<Integer> n = new Spinner<>(1, 60, 5);
        final ComboBox<Integer> m = new ComboBox<>(MARKS); final Set<String> tp = new LinkedHashSet<>(); final Button tb = new Button("All topics");
        final ComboBox<String> df = new ComboBox<>(FXCollections.observableArrayList("Any", "EASY", "MEDIUM", "HARD")); final HBox box;
        Row(String nm, int cnt, int mk) {
            name.setText(nm); name.setPrefWidth(150); n.getValueFactory().setValue(cnt); n.setEditable(true); n.setPrefWidth(85);
            m.setValue(mk); df.setValue("Any"); tb.setPrefWidth(190); tb.getStyleClass().add("ghost");
            Button rm = new Button("Remove"); rm.getStyleClass().add("danger");
            box = new HBox(8, name, n, m, tb, df, rm); box.setAlignment(Pos.CENTER);
            n.valueProperty().addListener((o, a, b) -> bpUpdate()); m.valueProperty().addListener((o, a, b) -> bpUpdate());
            tb.setOnAction(e -> { pickTopics(tp); tb.setText(topicsLabel(tp)); });
            rm.setOnAction(e -> { rows.remove(this); bpRows.getChildren().remove(box); bpUpdate(); });
        }
    }

    @Override public void start(Stage s) {
        stage = s;
        Task<Void> init = new Task<>() { @Override protected Void call() throws Exception { initData(); return null; } };
        ProgressBar pb = new ProgressBar(-1); pb.setPrefWidth(380); Label title = new Label("PaperWallah"); title.getStyleClass().add("h1");
        VBox sbox = new VBox(14, title, new Label("Opening your data. The first start after an upgrade can take a moment."), pb); sbox.setPadding(new Insets(26)); sbox.setAlignment(Pos.CENTER);
        Stage splash = new Stage(); splash.setTitle("PaperWallah"); Scene ss = new Scene(sbox); ss.getStylesheets().add(css); splash.setScene(ss); splash.show();
        init.setOnSucceeded(ev -> { splash.close(); buildUi(s); });
        init.setOnFailed(ev -> {
            splash.close(); Alert a = new Alert(Alert.AlertType.ERROR, "PaperWallah could not open its database.\n\n" + init.getException().getMessage() + "\n\nThe database was not changed or recreated. Location: " + DatabaseManager.defaultDataDir());
            a.showAndWait(); Platform.exit();
        });
        Thread t = new Thread(init, "startup"); t.setDaemon(true); t.start();
    }
    private void buildUi(Stage s) {
        tabs = new TabPane(tab("Dashboard", dashTab()), tab("Question Bank", bankTab()), tab("Generate", genTab()),
            tab("Paper Editor", editorTab()), tab("Saved Papers", savedTab()), tab("Print Preview", printTab()), tab("Analysis", analysisTab()), tab("Bank Health", healthTab()), tab("Tags", tagTab()), tab("Database", dbTab()));
        tabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> { refreshDash(); refreshAnalysis(); if (b != null && "Bank Health".equals(b.getText())) refreshHealth(); });
        refreshDash();
        Scene sc = new Scene(tabs, 1120, 740); sc.getStylesheets().add(css);
        s.setScene(sc); s.setTitle("PaperWallah"); s.show();
        if (firstReport != null) { Alert a = new Alert(Alert.AlertType.INFORMATION); style(a); a.setTitle("Data migration"); a.setHeaderText("Your data was moved to the new SQLite database");
            TextArea ta = area(firstReport, 16); ta.setEditable(false); ta.setPrefWidth(640); a.getDialogPane().setContent(ta); a.showAndWait(); }
    }

    /* ---------- helpers ---------- */
    private Tab tab(String n, javafx.scene.Node c) { Tab t = new Tab(n, c); t.setClosable(false); return t; }
    private void style(Dialog<?> d) { d.getDialogPane().getStylesheets().add(css); }
    private void alert(String m) { Alert a = new Alert(Alert.AlertType.WARNING, m); style(a); a.showAndWait(); }
    private boolean confirm(String m) { Alert a = new Alert(Alert.AlertType.CONFIRMATION, m); style(a); return a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK; }
    private void initData() throws Exception {
        Path dir = DatabaseManager.defaultDataDir();
        db = new DatabaseManager(dir.resolve("PaperWallah.db")); db.open();
        st = new StorageService(dir.resolve("images"));
        initServices();
        firstReport = new LegacyMigrator(db, Paths.get("PaperWallah", "data"), dir).runIfNeeded();
        reloadAll();
        if (tagSvc.seedStarterIfNeeded()) tagSvc.retag(new ArrayList<>(bank), null);
    }
    private void initServices() {
        topicSvc = new TopicService(db); questionSvc = new QuestionService(db); paperSvc = new PaperService(db); tagSvc = new TaggingService(db);
        relatedSvc = new RelatedQuestionService(db, tagSvc); intelSvc = new PaperIntelligenceService(db); usageSvc = new UsageService(db); versionSvc = new PaperVersionService(db); healthSvc = new BankHealthService(db, intelSvc);
    }
    private void info(String m) { Alert a = new Alert(Alert.AlertType.INFORMATION, m); style(a); a.showAndWait(); }
    @FunctionalInterface private interface DbWork { void run() throws Exception; }
    /** Runs database work on a background thread behind a progress window; on failure everything is rolled back and the lists are reloaded from the database. */
    private void runDbTask(String msg, DbWork work, Runnable onDone) {
        Task<Void> task = new Task<>() { @Override protected Void call() throws Exception { work.run(); return null; } };
        Stage ps = progressStage(msg, task);
        task.setOnSucceeded(ev -> { ps.close(); invalidateRelated(); onDone.run(); });
        task.setOnFailed(ev -> { ps.close(); alert("The operation failed and was rolled back: " + task.getException().getMessage()); try { reloadAll(); } catch (SQLException e) { alert("Could not reload the data: " + e.getMessage()); } invalidateRelated(); refreshDash(); });
        Thread th = new Thread(task, "db-task"); th.setDaemon(true); th.start(); ps.show();
    }
    private Stage progressStage(String msg, Task<?> task) {
        ProgressBar pb = new ProgressBar(0); pb.setPrefWidth(360); pb.progressProperty().bind(task.progressProperty());
        Stage ps = new Stage(); ps.initOwner(stage); ps.initModality(Modality.APPLICATION_MODAL); ps.setTitle("Working"); ps.setOnCloseRequest(ev -> ev.consume());
        VBox box = new VBox(12, new Label(msg), pb); box.setPadding(new Insets(20)); box.setAlignment(Pos.CENTER); Scene sc = new Scene(box); sc.getStylesheets().add(css); ps.setScene(sc); return ps;
    }
    private void reloadAll() throws SQLException { topics.setAll(topicSvc.load()); bank.setAll(questionSvc.loadAll()); papers.setAll(paperSvc.loadAll()); }
    /** On a failed save the in-memory lists are reloaded from the database so screen and data never disagree. */
    private void failed(String what, SQLException e) { alert("Could not save " + what + ": " + e.getMessage()); try { reloadAll(); } catch (SQLException ex) { alert("Could not reload data: " + ex.getMessage()); } }
    private void invalidateRelated() { if (relatedSvc != null) relatedSvc.invalidate(); }
    private void saveBank() { invalidateRelated(); try { questionSvc.sync(bank); } catch (SQLException e) { failed("questions", e); } }
    private void saveTopics() { try { topicSvc.sync(topics); } catch (SQLException e) { failed("topics", e); } }
    private void savePapers() { try { paperSvc.sync(papers); } catch (SQLException e) { failed("papers", e); } }
    private void refreshDash() { sQ.setText("" + bank.size()); sT.setText("" + topics.size()); sP.setText("" + papers.size()); refreshDb(); }
    private Paper deepCopy(Paper p) {
        try (ByteArrayOutputStream b = new ByteArrayOutputStream(); ObjectOutputStream o = new ObjectOutputStream(b)) {
            o.writeObject(p); o.flush();
            try (ObjectInputStream i = new ObjectInputStream(new ByteArrayInputStream(b.toByteArray()))) { return (Paper) i.readObject(); }
        } catch (IOException | ClassNotFoundException e) { throw new IllegalStateException(e); }
    }
    private TextArea area(String text, int rows) { TextArea a = new TextArea(text); a.setPrefRowCount(rows); a.setFont(Font.font("Monospaced", 13)); return a; }
    private VBox page(javafx.scene.Node... n) {
        VBox v = new VBox(10, n); v.setPadding(new Insets(14));
        for (javafx.scene.Node x : n) if (x instanceof HBox hb) hb.setAlignment(Pos.CENTER);
        return v;
    }
    private VBox titled(String t, javafx.scene.Node... n) {
        Label h = new Label(t); h.getStyleClass().add("h1"); h.setMaxWidth(Double.MAX_VALUE); h.setAlignment(Pos.CENTER);
        VBox v = page(n); v.getChildren().add(0, h); return v;
    }
    private Label chip(String t, String extra) { Label l = new Label(t); l.getStyleClass().add("chip"); if (extra != null) l.getStyleClass().add(extra); return l; }
    private Label diffChip(Difficulty d) { String n = d.name(); return chip(n.charAt(0) + n.substring(1).toLowerCase(), "chip-" + n.toLowerCase()); }
    private String shorten(String s, int n) { return s.length() > n ? s.substring(0, n) + "..." : s; }
    private String topicsLabel(Set<String> s) { return s.isEmpty() ? "All topics" : s.size() == 1 ? shorten(s.iterator().next(), 26) : s.size() + " topics selected"; }
    private javafx.scene.Node thumb(String path, double h) {
        if (!st.imageExists(path)) return new Label("[image missing]");
        Image im = new Image(new File(path).toURI().toString(), 0, h, true, true);
        if (im.isError()) return new Label("[image unreadable]");
        ImageView v = new ImageView(im); v.setFitHeight(h); v.setPreserveRatio(true); return v;
    }
    private javafx.scene.Node bigImg(String path, double w) {
        if (!st.imageExists(path)) return new Label("[image missing: " + path + "]");
        Image im = new Image(new File(path).toURI().toString(), w, 0, true, true);
        if (im.isError()) return new Label("[image unreadable: " + path + "]");
        return new ImageView(im);
    }

    /* ---------- Dashboard ---------- */
    private VBox statCard(Label num, String cap) { num.getStyleClass().add("stat-num"); VBox c = new VBox(2, num, new Label(cap)); c.getStyleClass().add("card"); c.setMinWidth(180); return c; }
    private VBox navCard(String title, String sub, int tabIndex) {
        Label t = new Label(title); t.getStyleClass().add("navtitle"); Label d = new Label(sub); d.setWrapText(true); d.setMaxWidth(190); d.setTextAlignment(TextAlignment.CENTER);
        VBox c = new VBox(6, t, d); c.getStyleClass().add("navcard"); c.setMinWidth(220); c.setOnMouseClicked(e -> tabs.getSelectionModel().select(tabIndex)); return c;
    }
    private javafx.scene.Node dashTab() {
        Label hero = new Label("PaperWallah"); hero.getStyleClass().add("hero");
        Label sub = new Label("Smart question paper generator  -  works fully offline"); sub.getStyleClass().add("sub");
        HBox stats = new HBox(20, statCard(sQ, "Questions"), statCard(sT, "Topics"), statCard(sP, "Saved papers")); stats.setAlignment(Pos.CENTER);
        HBox nav = new HBox(20, navCard("Question Bank", "Add, edit and organise questions", 1), navCard("Generate Paper", "By total marks or by blueprint", 2), navCard("Saved Papers", "Reopen and print earlier papers", 4));
        nav.setAlignment(Pos.CENTER);
        VBox v = new VBox(28, hero, sub, stats, nav); v.setAlignment(Pos.CENTER); return v;
    }

    /* ---------- topic dialogs ---------- */
    private void pickTopics(Set<String> sel) {
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Choose topics"); style(d);
        Map<String, BooleanProperty> m = new LinkedHashMap<>(); topics.forEach(t -> m.put(t, new SimpleBooleanProperty(sel.contains(t))));
        ListView<String> lv = new ListView<>(topics); lv.setCellFactory(CheckBoxListCell.forListView(m::get)); lv.setPrefSize(660, 420);
        Button none = new Button("Select none (= all topics)"); none.getStyleClass().add("ghost"); none.setOnAction(e -> m.values().forEach(p -> p.set(false)));
        d.getDialogPane().setContent(new VBox(8, new Label("Tick one or more topics. Nothing ticked means every topic."), lv, none));
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (d.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) { sel.clear(); m.forEach((k, v) -> { if (v.get()) sel.add(k); }); }
    }
    private void manageTopics() {
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Manage topics"); style(d);
        ListView<String> lv = new ListView<>(topics); lv.setPrefSize(660, 380);
        TextField nt = new TextField(); nt.setPromptText("New topic name"); nt.setPrefWidth(500);
        Button add = new Button("Add topic"), del = new Button("Remove selected"); del.getStyleClass().add("danger");
        add.setOnAction(e -> {
            String t = nt.getText().trim(); if (t.isEmpty()) return;
            if (topics.stream().anyMatch(x -> x.equalsIgnoreCase(t))) { alert("That topic already exists."); return; }
            topics.add(t); saveTopics(); nt.clear(); refreshDash(); lv.scrollTo(t);
        });
        del.setOnAction(e -> {
            String t = lv.getSelectionModel().getSelectedItem(); if (t == null) return;
            long n = bank.stream().filter(q -> q.getTopic().equals(t)).count();
            if (n > 0) { alert(n + " question(s) use this topic. Delete them or move them to another topic first."); return; }
            if (confirm("Remove topic \"" + t + "\"?")) { topics.remove(t); saveTopics(); refreshDash(); }
        });
        HBox r = new HBox(8, nt, add); r.setAlignment(Pos.CENTER);
        d.getDialogPane().setContent(new VBox(10, lv, r, del)); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait();
    }

    /* ---------- question form (with live image previews) ---------- */
    private boolean form(String title, Draft d, List<String> sections) {
        Dialog<ButtonType> dlg = new Dialog<>(); dlg.setTitle(title); style(dlg); dlg.setResizable(true);
        TextArea q = area(d.q, 6), a = area(d.a, 3);
        ComboBox<Integer> m = new ComboBox<>(MARKS); m.setValue(d.marks >= 1 && d.marks <= 6 ? d.marks : 1);
        ComboBox<Difficulty> df = new ComboBox<>(FXCollections.observableArrayList(Difficulty.values())); df.setValue(d.d);
        ComboBox<Bloom> bl = new ComboBox<>(FXCollections.observableArrayList(Bloom.values())); bl.setValue(d.bloom);
        Button bs = new Button("Suggest level"); bs.getStyleClass().add("ghost");
        bs.setOnAction(e -> {
            BloomSuggester.Suggestion sg = BloomSuggester.suggest(q.getText());
            if (sg == null) { alert("No rule matched. Please choose a level yourself, or leave it unclassified."); return; }
            if (confirm("Rule-based suggestion: " + sg.level().label() + " (the question uses the action word \"" + sg.verb() + "\").\nThis is only a hint and can be wrong. Use it?")) bl.setValue(sg.level());
        });
        TextField mn = new TextField(d.minutes == null ? "" : TimeEstimator.fmt(d.minutes)); mn.setPromptText("blank = estimate"); mn.setPrefWidth(120);
        Label sug = new Label(); Runnable upd = () -> sug.setText("(estimate if blank: " + TimeEstimator.fmt(TimeEstimator.suggest(m.getValue() == null ? 1 : m.getValue(), df.getValue() == null ? Difficulty.MEDIUM : df.getValue())) + " min - a rule of thumb)");
        m.valueProperty().addListener((o, x, y) -> upd.run()); df.valueProperty().addListener((o, x, y) -> upd.run()); upd.run();
        ComboBox<String> t = new ComboBox<>(topics); t.setPromptText("Select topic"); t.setMaxWidth(Double.MAX_VALUE); if (topics.contains(d.topic)) t.setValue(d.topic);
        ComboBox<String> sec = null;
        if (sections != null) { sec = new ComboBox<>(FXCollections.observableArrayList(sections)); sec.setEditable(true); sec.setValue(d.section); }
        final ComboBox<String> secF = sec;
        List<String> added = new ArrayList<>(); FlowPane thumbs = new FlowPane(10, 10); thumbs.setPrefWrapLength(600);
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            thumbs.getChildren().clear();
            for (String p : new ArrayList<>(d.imgs)) {
                Button x = new Button("Remove"); x.getStyleClass().add("danger");
                x.setOnAction(e -> { d.imgs.remove(p); if (added.remove(p)) st.deleteImage(p); refresh[0].run(); });
                VBox cell = new VBox(3, thumb(p, 110), x); cell.setAlignment(Pos.CENTER); thumbs.getChildren().add(cell);
            }
            if (d.imgs.isEmpty()) thumbs.getChildren().add(new Label("No images attached"));
        };
        refresh[0].run();
        Button att = new Button("Attach image");
        att.setOnAction(e -> {
            FileChooser fc = new FileChooser(); fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
            File f = fc.showOpenDialog(stage); if (f == null) return;
            try { String p = st.importImage(f); d.imgs.add(p); added.add(p); refresh[0].run(); } catch (IOException ex) { alert("Could not add image: " + ex.getMessage()); }
        });
        VBox box = new VBox(8, new Label("Question (code: indentation is kept; MCQ: write A) B) C) D) lines)"), q, new Label("Answer / correct option"), a,
            new HBox(10, new Label("Marks"), m, new Label("Difficulty"), df), new HBox(10, new Label("Bloom level"), bl, bs), new HBox(10, new Label("Estimated minutes"), mn, sug), new Label("Topic"), t);
        if (secF != null) box.getChildren().addAll(new Label("Section (pick one or type a new name)"), secF);
        if (d.tagsEnabled) {
            box.getChildren().add(tagPanel(d, q, a));
            Button rel = new Button("Show related questions"); rel.getStyleClass().add("ghost");
            rel.setOnAction(e -> {
                if (q.getText().isBlank()) { alert("Write the question first."); return; }
                try { showRelated("Related to this question", relatedSvc.forText(d.id, q.getText(), a.getText(), t.getValue(), m.getValue(), df.getValue(), d.manualTags, d.excludedTags, bl.getValue()), d.id == 0 ? Set.of() : Set.of(d.id), null, null); }
                catch (SQLException ex) { alert("Could not find related questions: " + ex.getMessage()); }
            });
            box.getChildren().add(rel);
        }
        box.getChildren().addAll(att, thumbs);
        ScrollPane sp = new ScrollPane(box); sp.setFitToWidth(true); sp.setPrefSize(680, 600); box.setPadding(new Insets(8));
        dlg.getDialogPane().setContent(sp); dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dlg.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, ev -> {
            String err = q.getText().isBlank() ? "Question text is required." : a.getText().isBlank() ? "Answer is required." : t.getValue() == null ? "Please select a topic." : badMinutes(mn.getText()) ? "Estimated minutes must be a positive number, or left blank." : null;
            if (err != null) { alert(err); ev.consume(); }
        });
        if (dlg.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) { added.forEach(st::deleteImage); return false; }
        d.q = q.getText(); d.a = a.getText(); d.topic = t.getValue(); d.marks = m.getValue(); d.d = df.getValue(); d.bloom = bl.getValue(); d.minutes = mn.getText().isBlank() ? null : Double.valueOf(mn.getText().trim());
        if (secF != null) { String s = secF.getEditor().getText().trim(); d.section = s.isEmpty() ? "Section A" : s; }
        return true;
    }

    /* ---------- Question Bank ---------- */
    private javafx.scene.Node bankCard(Question q) {
        HBox chips = new HBox(6, chip("#" + q.getQuestionId(), null), chip(q.getMarks() + (q.getMarks() == 1 ? " mark" : " marks"), "chip-marks"), diffChip(q.getDifficulty()), chip(shorten(q.getTopic(), 34), null));
        Label body = new Label(shorten(q.getQuestionContent().strip(), 170)); body.setWrapText(true); body.setMaxWidth(470);
        VBox c = new VBox(8, chips, body); c.getStyleClass().add("qcard"); return c;
    }
    private void showDetail(VBox box, Question q) {
        box.getChildren().clear();
        if (q == null) { Label l = new Label("Select a question to see it here."); l.getStyleClass().add("sub"); box.getChildren().add(l); return; }
        Label qh = new Label("QUESTION"), ah = new Label("ANSWER"); qh.getStyleClass().add("summary"); ah.getStyleClass().add("summary");
        Text qt = new Text(q.getQuestionContent()), at = new Text(q.getAnswerContent());
        for (Text t : List.of(qt, at)) { t.setFont(Font.font("Monospaced", 13)); t.setWrappingWidth(420); }
        box.getChildren().addAll(new HBox(6, chip("#" + q.getQuestionId(), null), chip(q.getMarks() + " marks", "chip-marks"), diffChip(q.getDifficulty()), chip("Bloom: " + q.getBloom().label(), null), chip(TimeEstimator.fmt(TimeEstimator.effective(q.getMarks(), q.getDifficulty(), q.getEstimatedMinutes())) + " min" + (q.getEstimatedMinutes() == null ? " (est.)" : ""), null)), chip(q.getTopic(), null), qh, qt);
        for (String p : q.getImagePaths()) box.getChildren().add(bigImg(p, 420));
        box.getChildren().addAll(new Separator(), ah, at, tagRow(q), usagePanel(q), relatedPreview(q));
    }
    private javafx.scene.Node bankTab() {
        FilteredList<Question> shown = new FilteredList<>(bank, x -> true);
        TextField search = new TextField(); search.setPromptText("Search text or topic");
        ComboBox<Integer> mf = new ComboBox<>(MARKS); mf.setPromptText("Marks");
        ComboBox<Difficulty> df = new ComboBox<>(FXCollections.observableArrayList(Difficulty.values())); df.setPromptText("Difficulty");
        ComboBox<String> tf = new ComboBox<>(topics); tf.setPromptText("Topic"); tf.setMaxWidth(230);
        ComboBox<Bloom> bf = new ComboBox<>(FXCollections.observableArrayList(Bloom.values())); bf.setPromptText("Bloom");
        Button dupBtn = new Button("Find duplicates"); dupBtn.getStyleClass().add("ghost"); dupBtn.setOnAction(e -> duplicateCheckDialog());
        Button clear = new Button("Clear filters"), manage = new Button("Manage topics"); clear.getStyleClass().add("ghost");
        Runnable filt = () -> shown.setPredicate(x -> (search.getText().isBlank() || (x.getQuestionContent() + x.getTopic()).toLowerCase().contains(search.getText().toLowerCase()))
            && (mf.getValue() == null || x.getMarks() == mf.getValue()) && (df.getValue() == null || x.getDifficulty() == df.getValue()) && (tf.getValue() == null || tf.getValue().equals(x.getTopic())) && (bf.getValue() == null || x.getBloom() == bf.getValue()));
        search.textProperty().addListener((o, a, b) -> filt.run()); mf.setOnAction(e -> filt.run()); df.setOnAction(e -> filt.run()); tf.setOnAction(e -> filt.run()); bf.setOnAction(e -> filt.run());
        clear.setOnAction(e -> { search.clear(); mf.setValue(null); df.setValue(null); tf.setValue(null); bf.setValue(null); });
        manage.setOnAction(e -> manageTopics());
        ListView<Question> lv = new ListView<>(shown); lv.getStyleClass().add("q-list"); lv.setPrefWidth(520);
        lv.setCellFactory(l -> new ListCell<>() { @Override protected void updateItem(Question q, boolean e) { super.updateItem(q, e); setText(null); setGraphic(e || q == null ? null : bankCard(q)); } });
        VBox detail = new VBox(10); detail.getStyleClass().add("detail"); detail.setPadding(new Insets(16)); showDetail(detail, null);
        ScrollPane ds = new ScrollPane(detail); ds.setFitToWidth(true); ds.setPrefWidth(480);
        lv.getSelectionModel().selectedItemProperty().addListener((o, a, q) -> showDetail(detail, q));
        Button add = new Button("Add question"), edit = new Button("Edit"), del = new Button("Delete"); del.getStyleClass().add("danger");
        add.setOnAction(e -> { Draft d = new Draft(); d.tagsEnabled = true; if (form("Add question", d, null)) { Question q = new Question(editSvc.nextId(), d.q, d.a, d.marks, d.d, d.topic); q.getImagePaths().addAll(d.imgs); q.setBloom(d.bloom); q.setEstimatedMinutes(d.minutes); bank.add(q); saveBank(); applyTags(q, d); refreshDash(); lv.getSelectionModel().select(q); lv.scrollTo(q); } });
        edit.setOnAction(e -> {
            Question q = lv.getSelectionModel().getSelectedItem(); if (q == null) { alert("Select a question first."); return; }
            Draft d = new Draft(); d.tagsEnabled = true; d.id = q.getQuestionId(); d.bloom = q.getBloom(); d.minutes = q.getEstimatedMinutes(); loadUserTags(q, d); d.q = q.getQuestionContent(); d.a = q.getAnswerContent(); d.topic = q.getTopic(); d.marks = q.getMarks(); d.d = q.getDifficulty(); d.imgs = new ArrayList<>(q.getImagePaths());
            if (form("Edit question #" + q.getQuestionId(), d, null)) {
                q.setQuestionContent(d.q); q.setAnswerContent(d.a); q.setTopic(d.topic); q.setMarks(d.marks); q.setDifficulty(d.d); q.setBloom(d.bloom); q.setEstimatedMinutes(d.minutes);
                q.getImagePaths().clear(); q.getImagePaths().addAll(d.imgs); saveBank(); applyTags(q, d); lv.refresh(); showDetail(detail, q);
            }
        });
        del.setOnAction(e -> { Question q = lv.getSelectionModel().getSelectedItem(); if (q != null && confirm("Delete question #" + q.getQuestionId() + "?")) { bank.remove(q); saveBank(); refreshDash(); } });
        HBox body = new HBox(14, lv, ds); HBox.setHgrow(lv, Priority.ALWAYS); VBox.setVgrow(body, Priority.ALWAYS);
        return titled("Question Bank", new HBox(8, search, mf, df, bf, tf, clear, manage, dupBtn), body, new HBox(12, add, edit, del));
    }

    /* ---------- Generate ---------- */
    private void bpUpdate() {
        int sum = rows.stream().mapToInt(r -> r.n.getValue() * r.m.getValue()).sum(); String t = bpTarget.getText().trim();
        boolean ok = t.matches("\\d+") && Integer.parseInt(t) == sum;
        bpStatus.setText("Sections total: " + sum + " marks - " + (ok ? "matches the target" : "does not match the target (" + (t.isEmpty() ? "empty" : t) + ")"));
        bpStatus.setStyle("-fx-font-weight:bold;-fx-text-fill:" + (ok ? "#2e7d32" : "#c62828"));
    }
    private void addRow(String name, int n, int m) { Row r = new Row(name, n, m); rows.add(r); bpRows.getChildren().add(r.box); bpUpdate(); }
    private javafx.scene.Node genTab() {
        TextField college = new TextField(), title = new TextField("Examination"), subject = new TextField(); college.setPromptText("College / institution");
        HBox hdr = new HBox(8, new Label("College"), college, new Label("Title"), title, new Label("Subject"), subject);
        nrCheck = new CheckBox("Never repeat: skip questions used in the last"); nrDays = new Spinner<>(1, 3650, 180); nrDays.setEditable(true); nrDays.setPrefWidth(90);
        verSpin = new Spinner<>(1, 6, 1); verSpin.setPrefWidth(70);
        HBox optsRow = new HBox(10, nrCheck, nrDays, new Label("days"), new Label("      Versions"), verSpin, new Label("(2 or more builds equivalent Paper A, B, C...)"));
        // Mode A
        TextField total = new TextField("50"); total.setPrefWidth(80);
        HBox mk = new HBox(14); mk.setAlignment(Pos.CENTER); List<CheckBox> cbs = new ArrayList<>();
        for (int m = 1; m <= 6; m++) { CheckBox c = new CheckBox(m + (m == 1 ? " mark" : " marks")); c.setSelected(m == 1 || m == 3 || m == 5); c.setUserData(m); cbs.add(c); mk.getChildren().add(c); }
        Set<String> aTopics = new LinkedHashSet<>(); Button tbA = new Button("All topics"); tbA.getStyleClass().add("ghost"); tbA.setPrefWidth(220);
        tbA.setOnAction(e -> { pickTopics(aTopics); tbA.setText(topicsLabel(aTopics)); });
        Button gA = new Button("Generate paper");
        gA.setOnAction(e -> {
            try {
                int[] al = cbs.stream().filter(CheckBox::isSelected).mapToInt(c -> (Integer) c.getUserData()).toArray();
                run(new MarksBasedStrategy(Integer.parseInt(total.getText().trim()), al, new LinkedHashSet<>(aTopics)), title.getText(), subject.getText(), college.getText());
            } catch (NumberFormatException ex) { alert("Total marks must be a whole number."); }
        });
        HBox r1 = new HBox(8, new Label("Total marks"), total), r2 = new HBox(8, new Label("Topics"), tbA);
        VBox card = new VBox(14, r1, new Label("Allowed question marks"), mk, r2, gA); card.getStyleClass().add("detail"); card.setAlignment(Pos.CENTER); card.setMaxWidth(640); card.setPadding(new Insets(20));
        VBox a = new VBox(card); a.setAlignment(Pos.TOP_CENTER); a.setPadding(new Insets(16));
        // Mode B
        if (rows.isEmpty()) { addRow("Section A", 10, 1); addRow("Section B", 5, 3); addRow("Section C", 5, 5); }
        HBox head = new HBox(8); head.setAlignment(Pos.CENTER);
        for (String[] c : new String[][]{{"Section name", "150"}, {"Questions", "85"}, {"Marks each", "95"}, {"Topics", "190"}, {"Difficulty", "110"}}) { Label l = new Label(c[0]); l.setPrefWidth(Double.parseDouble(c[1])); l.getStyleClass().add("summary"); head.getChildren().add(l); }
        head.getChildren().add(new Label("                "));
        Button addSec = new Button("+ Add section"); addSec.getStyleClass().add("ghost"); addSec.setOnAction(e -> addRow("Section " + (char) ('A' + rows.size() % 26), 2, 2));
        bpTarget.textProperty().addListener((o, x, y) -> bpUpdate()); bpUpdate();
        Button gB = new Button("Generate paper");
        gB.setOnAction(e -> {
            if (rows.isEmpty()) { alert("Add at least one section."); return; }
            try {
                rows.forEach(r -> r.n.increment(0));
                List<BlueprintBasedStrategy.Section> secs = rows.stream().map(r -> new BlueprintBasedStrategy.Section(r.name.getText().isBlank() ? "Section" : r.name.getText().trim(), r.n.getValue(), r.m.getValue(), new LinkedHashSet<>(r.tp), r.df.getValue().equals("Any") ? null : Difficulty.valueOf(r.df.getValue()))).collect(Collectors.toList());
                run(new BlueprintBasedStrategy(secs, Integer.parseInt(bpTarget.getText().trim())), title.getText(), subject.getText(), college.getText());
            } catch (NumberFormatException ex) { alert("Target total must be a whole number."); }
        });
        bpTarget.setPrefWidth(80); HBox tr = new HBox(10, addSec, new Label("Target total marks"), bpTarget, bpStatus);
        VBox b = new VBox(12, head, bpRows, tr, gB); b.setAlignment(Pos.TOP_CENTER); b.setPadding(new Insets(16));
        ScrollPane bs = new ScrollPane(b); bs.setFitToWidth(true); tr.setAlignment(Pos.CENTER);
        TabPane modes = new TabPane(tab("By total marks", a), tab("By blueprint", bs)); VBox.setVgrow(modes, Priority.ALWAYS);
        return titled("Generate Paper", hdr, optsRow, modes);
    }
    /** The bank without recently used questions when Never Repeat is ticked. */
    private List<Question> generationPool() {
        List<Question> pool = new ArrayList<>(bank); excludedByCooldown = 0;
        if (nrCheck != null && nrCheck.isSelected()) {
            nrDays.increment(0);
            try { Set<Integer> recent = usageSvc.recentlyUsed(nrDays.getValue(), java.time.LocalDate.now()); int before = pool.size(); pool.removeIf(q -> recent.contains(q.getQuestionId())); excludedByCooldown = before - pool.size(); }
            catch (SQLException e) { alert("Could not read the usage history, so Never Repeat was not applied: " + e.getMessage()); }
        }
        return pool;
    }
    private String cooldownHint() { return excludedByCooldown > 0 ? "\n\nNever repeat left out " + excludedByCooldown + " recently used question(s). Untick it or reduce the number of days." : ""; }
    private void run(PaperGenerationStrategy s, String title, String subject, String college) {
        List<Question> pool = generationPool(); verSpin.increment(0); int versions = verSpin.getValue();
        try {
            if (versions <= 1) { current = new Paper(0, title, subject, s.modeName(), s.generate(pool)); current.setCollege(college); refreshEditor(); tabs.getSelectionModel().select(3); }
            else runVersions(s, pool, versions, title, subject, college);
        } catch (GenerationException ex) { alert(ex.getMessage() + cooldownHint()); }
    }
    private void runVersions(PaperGenerationStrategy s, List<Question> pool, int versions, String title, String subject, String college) {
        Task<EquivalentVersionGenerator.Result> task = new Task<>() { @Override protected EquivalentVersionGenerator.Result call() throws Exception { return EquivalentVersionGenerator.generate(s, pool, versions, 150, title, subject, college, p -> updateProgress(p, 1.0)); } };
        Stage ps = progressStage("Building " + versions + " equivalent versions...", task);
        task.setOnSucceeded(ev -> { ps.close(); showVersions(task.getValue()); });
        task.setOnFailed(ev -> { ps.close(); Throwable t = task.getException(); alert((t instanceof GenerationException ? t.getMessage() : "Could not build the versions: " + t) + cooldownHint()); });
        Thread th = new Thread(task, "versions"); th.setDaemon(true); th.start(); ps.show();
    }
    private void showVersions(EquivalentVersionGenerator.Result r) {
        List<Paper> ps = r.papers(); StringBuilder sb = new StringBuilder("Built " + ps.size() + " equivalent papers from one blueprint.\n\n"); r.notes().forEach(n -> sb.append("* ").append(n).append("\n"));
        try {
            for (Paper p : ps) { PaperAnalysis a = intelSvc.analyze(p); sb.append("\n").append(p.getTitle()).append(": ").append(a.totalMarks()).append(" marks, ").append(a.questionCount()).append(" questions, est. ").append(Math.round(a.estimatedMinutes())).append(" min, warnings: ").append(a.warnings().size()).append("\n"); for (String w : a.warnings()) sb.append("    ! ").append(w).append("\n"); }
            for (int i = 1; i < ps.size(); i++) sb.append("\n======== Paper A compared with Paper ").append((char) ('A' + i)).append(" ========\n").append(intelSvc.compare(ps.get(0), ps.get(i)).toText());
        } catch (SQLException e) { sb.append("\n(Analysis unavailable: ").append(e.getMessage()).append(")"); }
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Equivalent versions"); style(d); d.setResizable(true); TextArea ta = area(sb.toString(), 24); ta.setEditable(false); ta.setPrefWidth(780);
        ChoiceBox<String> pick = new ChoiceBox<>(FXCollections.observableArrayList(ps.stream().map(Paper::getTitle).collect(Collectors.toList()))); pick.setValue(pick.getItems().get(0));
        ButtonType saveAll = new ButtonType("Save all as separate papers"), open = new ButtonType("Open selected in editor");
        d.getDialogPane().setContent(new VBox(8, ta, new HBox(8, new Label("Selected paper:"), pick))); d.getDialogPane().getButtonTypes().addAll(saveAll, open, ButtonType.CLOSE);
        ButtonType res = d.showAndWait().orElse(ButtonType.CLOSE);
        if (res == open) { current = ps.get(pick.getItems().indexOf(pick.getValue())); refreshEditor(); tabs.getSelectionModel().select(3); }
        else if (res == saveAll) {
            List<Paper> saved = new ArrayList<>();
            for (Paper p : ps) { p.setPaperId(papers.stream().mapToInt(Paper::getPaperId).max().orElse(0) + 1); Paper snap = deepCopy(p); papers.add(snap); saved.add(snap); }
            savePapers(); refreshDash(); try { for (Paper snap : saved) versionSvc.recordIfChanged(snap); } catch (SQLException e) { alert("Papers saved, but version history failed: " + e.getMessage()); }
            current = ps.get(0); refreshEditor(); tabs.getSelectionModel().select(3); info(ps.size() + " papers saved. Open them from Saved Papers.");
        }
    }

    /* ---------- Paper editor (cards + move animation) ---------- */
    private javafx.scene.Node editorTab() {
        editorBox.setPadding(new Insets(6)); ScrollPane sp = new ScrollPane(editorBox); sp.setFitToWidth(true);
        editorScroll = sp; sp.addEventFilter(DragEvent.DRAG_OVER, ev -> dragSceneY = ev.getSceneY());
        endZone.setMaxWidth(Double.MAX_VALUE); endZone.setAlignment(Pos.CENTER); endZone.setPrefHeight(44); endZone.setOpacity(0); endZone.setStyle("-fx-border-color:#5c6bc0;-fx-border-style:dashed;-fx-border-radius:8;-fx-text-fill:#3f51b5;");
        endZone.setOnDragOver(ev -> { if (dragIndex >= 0) { ev.acceptTransferModes(TransferMode.MOVE); ev.consume(); } });
        endZone.setOnDragDropped(ev -> { if (dragIndex < 0 || current == null || current.getQuestions().isEmpty()) return; List<PaperQuestion> l = current.getQuestions(); moveDragged(l.size() - 1, false, l.get(l.size() - 1).getSectionName()); ev.setDropCompleted(true); ev.consume(); }); VBox.setVgrow(sp, Priority.ALWAYS);
        Button hdr = new Button("Edit header"), secs = new Button("Manage sections"), man = new Button("Add manual question"), save = new Button("Save paper"), used = new Button("Mark as used"), hist = new Button("Version history"), prt = new Button("Print preview");
        hdr.setOnAction(e -> editHeader()); secs.setOnAction(e -> manageSections()); used.setOnAction(e -> markPaperUsed()); hist.setOnAction(e -> { if (current != null) versionHistory(current.getPaperId()); else alert("Open or generate a paper first."); });
        man.setOnAction(e -> {
            if (current == null) return; Draft d = new Draft(); List<PaperQuestion> l = current.getQuestions(); if (!l.isEmpty()) d.section = l.get(l.size() - 1).getSectionName();
            if (form("Manual question", d, sectionNames())) {
                PaperQuestion pq = new PaperQuestion(d.q, d.a, d.marks, d.topic, d.d, d.section); pq.getImagePaths().addAll(d.imgs); pq.setBloom(d.bloom); pq.setEstimatedMinutes(d.minutes); l.add(pq);
                if (confirm("Also add this question to the question bank?")) { editSvc.addAsNew(pq); saveBank(); refreshDash(); retagById(pq.getOriginalQuestionId()); }
                refreshEditor();
            }
        });
        save.setOnAction(e -> {
            if (current == null) return;
            if (current.getPaperId() == 0) current.setPaperId(papers.stream().mapToInt(Paper::getPaperId).max().orElse(0) + 1);
            Paper snap = deepCopy(current); papers.removeIf(p -> p.getPaperId() == snap.getPaperId()); papers.add(snap); savePapers(); refreshDash();
            String vmsg; try { vmsg = versionSvc.recordIfChanged(snap); } catch (SQLException ex) { vmsg = "(Version history unavailable: " + ex.getMessage() + ")"; }
            Alert a = new Alert(Alert.AlertType.INFORMATION, "Paper saved (" + snap.getTotalMarks() + " marks).\n\n" + vmsg); style(a); a.showAndWait();
        });
        prt.setOnAction(e -> { printPaper = current; tabs.getSelectionModel().select(5); updatePreview(); });
        totalLbl.setMaxWidth(Double.MAX_VALUE); totalLbl.setAlignment(Pos.CENTER); totalLbl.getStyleClass().add("summary");
        refreshEditor();
        return titled("Paper Editor", totalLbl, sp, new HBox(10, hdr, secs, man, save, used, hist, prt));
    }
    private List<String> sectionNames() { return new ArrayList<>(current.getSections()); }
    private void refreshEditor() {
        editorBox.getChildren().clear(); cards.clear();
        if (current == null) { totalLbl.setText("No paper open. Generate one or open a saved paper."); return; }
        current.normalizeSections();
        totalLbl.setText(current.getTitle() + "   |   Total marks: " + current.getTotalMarks() + "   |   Questions: " + current.getQuestions().size() + paperStatus());
        List<PaperQuestion> qs = current.getQuestions(); int idx = 0;
        for (String sn : current.getSections()) {
            final int first = idx; int marks = 0, count = 0; for (PaperQuestion q : qs) if (q.getSectionName().equals(sn)) { marks += q.getMarks(); count++; }
            Label h = new Label(sn + "   (" + count + (count == 1 ? " question, " : " questions, ") + marks + " marks)"); h.getStyleClass().add("sec-head"); h.setMaxWidth(Double.MAX_VALUE);
            h.setOnDragOver(e -> { if (dragIndex >= 0) { e.acceptTransferModes(TransferMode.MOVE); e.consume(); } });
            h.setOnDragDropped(e -> { if (dragIndex < 0) return; moveDragged(first, true, sn); e.setDropCompleted(true); e.consume(); });
            editorBox.getChildren().add(h);
            if (count == 0) { Label empty = new Label("Empty section. Drag a question onto the heading above, or delete it with Manage sections."); empty.getStyleClass().add("sub"); editorBox.getChildren().add(empty); }
            for (int k = 0; k < count; k++) { VBox c = qCard(idx, qs.get(idx)); cards.add(c); editorBox.getChildren().add(c); idx++; }
        }
        if (!qs.isEmpty()) editorBox.getChildren().add(endZone);
    }
    private VBox qCard(int i, PaperQuestion q) {
        Label grip = new Label("≡  Drag"); grip.getStyleClass().add("grip"); grip.setCursor(Cursor.OPEN_HAND);
        Tooltip.install(grip, new Tooltip("Drag to reorder. Drop onto another section to move the question into it."));
        HBox chips = new HBox(6, grip, chip("Q" + (i + 1), null), chip(q.getMarks() + (q.getMarks() == 1 ? " mark" : " marks"), "chip-marks"), diffChip(q.getDifficulty()), chip(shorten(q.getTopic(), 40), null)); chips.setAlignment(Pos.CENTER_LEFT);
        Label body = new Label(shorten(q.getQuestionContent().strip(), 320)); body.setWrapText(true); body.setFont(Font.font("Monospaced", 13));
        HBox imgs = new HBox(6); for (String p : q.getImagePaths()) imgs.getChildren().add(thumb(p, 48));
        Button ed = new Button("Edit"), rp = new Button("Replace"), rl = new Button("Related"), rm = new Button("Remove"); rm.getStyleClass().add("danger");
        ed.setOnAction(e -> editQuestion(i)); rp.setOnAction(e -> replaceQuestion(i)); rl.setOnAction(e -> relatedForPaperQuestion(i));
        rm.setOnAction(e -> { if (confirm("Remove this question from the paper?")) { current.getQuestions().remove(i); refreshEditor(); } });
        HBox bt = new HBox(8, ed, rp, rl, rm); bt.setAlignment(Pos.CENTER_RIGHT);
        VBox c = new VBox(8, chips, body); if (!imgs.getChildren().isEmpty()) c.getChildren().add(imgs); c.getChildren().add(bt); c.getStyleClass().add("qcard");
        grip.setOnDragDetected(e -> {
            Dragboard db2 = c.startDragAndDrop(TransferMode.MOVE); ClipboardContent cc = new ClipboardContent(); cc.putString("question " + i); db2.setContent(cc);
            SnapshotParameters sp2 = new SnapshotParameters(); sp2.setFill(Color.TRANSPARENT); db2.setDragView(c.snapshot(sp2, null), 24, 16);
            dragIndex = i; c.setOpacity(0.35); endZone.setOpacity(1); startAutoScroll(); e.consume();
        });
        c.setOnDragDone(e -> { c.setOpacity(1); dragIndex = -1; endZone.setOpacity(0); stopAutoScroll(); });
        c.setOnDragOver(e -> {
            if (dragIndex < 0) return; e.acceptTransferModes(TransferMode.MOVE); boolean before = e.getY() < c.getHeight() / 2;
            c.setStyle(before ? "-fx-border-color:#e53935 #d6daf0 #d6daf0 #d6daf0;-fx-border-width:5 1 1 1;" : "-fx-border-color:#d6daf0 #d6daf0 #e53935 #d6daf0;-fx-border-width:1 1 5 1;"); e.consume();
        });
        c.setOnDragExited(e -> c.setStyle(null));
        c.setOnDragDropped(e -> { if (dragIndex < 0) return; boolean before = e.getY() < c.getHeight() / 2; c.setStyle(null); moveDragged(i, before, q.getSectionName()); e.setDropCompleted(true); e.consume(); });
        return c;
    }
    /** Moves the dragged question next to the target card (or to the start of a section). Dropping into another section also moves the question into that section. */
    private void moveDragged(int target, boolean before, String section) {
        int from = dragIndex; dragIndex = -1; endZone.setOpacity(0); stopAutoScroll();
        if (current == null) return; List<PaperQuestion> l = current.getQuestions(); if (from < 0 || from >= l.size()) return;
        PaperQuestion moving = l.get(from);
        if (!section.equals(moving.getSectionName())) {
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile("\\((\\d+) marks? each\\)").matcher(section);
            if (mm.find() && Integer.parseInt(mm.group(1)) != moving.getMarks() && !confirm("The section \"" + section + "\" is labelled " + mm.group(1) + " mark(s) each, but this question is worth " + moving.getMarks() + " mark(s).\nMove it there anyway?")) { refreshEditor(); return; }
        }
        PaperQuestion item = l.remove(from); int pos = before ? target : target + 1; if (from < pos) pos--; pos = Math.max(0, Math.min(l.size(), pos)); l.add(pos, item);
        item.setSectionName(section); refreshEditor();
        if (pos < cards.size()) { FadeTransition ft = new FadeTransition(Duration.millis(500), cards.get(pos)); ft.setFromValue(0.25); ft.setToValue(1.0); ft.play(); }
    }
    /** While dragging near the top or bottom edge of the list, scroll it. */
    private void startAutoScroll() {
        stopAutoScroll();
        autoScroll = new Timeline(new KeyFrame(Duration.millis(30), e -> {
            if (editorScroll == null) return; Bounds b = editorScroll.localToScene(editorScroll.getBoundsInLocal()); double d = 0;
            if (dragSceneY < b.getMinY() + 50) d = -0.015; else if (dragSceneY > b.getMaxY() - 50) d = 0.015;
            if (d != 0) editorScroll.setVvalue(Math.max(0, Math.min(1, editorScroll.getVvalue() + d)));
        }));
        autoScroll.setCycleCount(Animation.INDEFINITE); autoScroll.play();
    }
    private void stopAutoScroll() { if (autoScroll != null) { autoScroll.stop(); autoScroll = null; } }
    private void editQuestion(int i) {
        PaperQuestion pq = current.getQuestions().get(i);
        Draft d = new Draft(); d.q = pq.getQuestionContent(); d.a = pq.getAnswerContent(); d.topic = pq.getTopic(); d.marks = pq.getMarks(); d.d = pq.getDifficulty(); d.section = pq.getSectionName(); d.bloom = pq.getBloom(); d.minutes = pq.getEstimatedMinutes(); d.imgs = new ArrayList<>(pq.getImagePaths());
        if (!form("Edit question " + (i + 1), d, sectionNames())) return;
        boolean changed = !d.q.equals(pq.getQuestionContent()) || !d.a.equals(pq.getAnswerContent()) || d.bloom != pq.getBloom() || !Objects.equals(d.minutes, pq.getEstimatedMinutes()) || !Objects.equals(d.topic, pq.getTopic()) || d.d != pq.getDifficulty();
        pq.setQuestionContent(d.q); pq.setAnswerContent(d.a); pq.setMarks(d.marks); pq.setSectionName(d.section); pq.setBloom(d.bloom); pq.setEstimatedMinutes(d.minutes); pq.setTopic(d.topic); pq.setDifficulty(d.d);
        pq.getImagePaths().clear(); pq.getImagePaths().addAll(d.imgs);
        if (changed && pq.getOriginalQuestionId() != null) {
            List<String> opts = List.of("Correct the existing question", "Create a new question from this", "Keep changes only in this paper");
            ChoiceDialog<String> cd = new ChoiceDialog<>(opts.get(2), opts); style(cd); cd.setTitle("Save edit"); cd.setHeaderText("How should this edit be saved?");
            QuestionEditService.Choice c = QuestionEditService.Choice.values()[cd.showAndWait().map(opts::indexOf).orElse(2)];
            editSvc.apply(pq, c); if (c != QuestionEditService.Choice.PAPER_ONLY) { saveBank(); refreshDash(); retagById(pq.getOriginalQuestionId()); }
        } else if (changed && confirm("Also add this manual question to the question bank?")) { editSvc.addAsNew(pq); saveBank(); refreshDash(); retagById(pq.getOriginalQuestionId()); }
        refreshEditor();
    }
    private Set<Integer> idsInPaper() { return current.getQuestions().stream().map(PaperQuestion::getOriginalQuestionId).filter(Objects::nonNull).collect(Collectors.toSet()); }
    private void applyReplacement(int i, Question q) { PaperQuestion old = current.getQuestions().get(i); current.getQuestions().set(i, new PaperQuestion(q, old.getSectionName())); refreshEditor(); }
    /** Used by the Related panel: checks the saved replacement rules before replacing. */
    private void tryReplace(int i, Question q) {
        PaperQuestion old = current.getQuestions().get(i); ReplacementService.Constraints k = ReplacementService.load(db);
        if (idsInPaper().contains(q.getQuestionId())) { alert("That question is already in the paper."); return; }
        List<String> u = ReplacementService.unmet(old, q, k);
        if (!u.isEmpty()) {
            if (k.strict()) { alert("Strict replacement rules do not allow this: " + String.join("; ", u) + ".\n(Change the rules with the Replace button.)"); return; }
            if (!confirm("This replacement breaks: " + String.join("; ", u) + ".\nReplace anyway?")) return;
        }
        applyReplacement(i, q);
    }
    private void replaceQuestion(int i) {
        PaperQuestion old = current.getQuestions().get(i); Set<Integer> inPaper = idsInPaper(); ReplacementService.Constraints sv = ReplacementService.load(db);
        CheckBox cm = new CheckBox("Same marks (" + old.getMarks() + ")"), ct = new CheckBox("Same topic"), cd = new CheckBox("Same difficulty (" + old.getDifficulty() + ")"), cb = new CheckBox("Same Bloom level");
        cm.setSelected(sv.keepMarks()); ct.setSelected(sv.keepTopic()); cd.setSelected(sv.keepDifficulty()); cb.setSelected(sv.keepBloom());
        ChoiceBox<String> mode = new ChoiceBox<>(FXCollections.observableArrayList("Strict - every ticked rule must hold", "Flexible - show all, flag broken rules")); mode.setValue(sv.strict() ? mode.getItems().get(0) : mode.getItems().get(1));
        ListView<ReplacementService.Candidate> lv = new ListView<>(); lv.setPrefSize(720, 340); Label count = new Label();
        lv.setCellFactory(l -> new ListCell<>() { @Override protected void updateItem(ReplacementService.Candidate c, boolean e) { super.updateItem(c, e);
            setText(e || c == null ? null : "#" + c.question().getQuestionId() + "  [" + c.question().getMarks() + "m, " + c.question().getDifficulty() + ", " + shorten(c.question().getTopic(), 25) + "]  " + shorten(c.question().getQuestionContent().replace("\n", " "), 70) + (c.unmet().isEmpty() ? "" : "   !! " + String.join("; ", c.unmet()))); } });
        java.util.function.Supplier<ReplacementService.Constraints> cur = () -> new ReplacementService.Constraints(cm.isSelected(), ct.isSelected(), cd.isSelected(), cb.isSelected(), mode.getValue().startsWith("Strict"));
        Runnable load = () -> { List<ReplacementService.Candidate> cs = ReplacementService.candidates(old, bank, inPaper, cur.get()); lv.getItems().setAll(cs); count.setText(cs.size() + " candidate(s). Questions already in the paper are never offered."); };
        for (CheckBox c : List.of(cm, ct, cd, cb)) c.setOnAction(e -> load.run()); mode.setOnAction(e -> load.run()); load.run();
        Dialog<ButtonType> dlg = new Dialog<>(); dlg.setTitle("Replace question"); style(dlg); dlg.setResizable(true);
        dlg.getDialogPane().setContent(new VBox(8, new Label("Replacement rules"), new HBox(14, cm, ct, cd, cb), mode, count, lv)); dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dlg.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, ev -> { if (lv.getSelectionModel().getSelectedItem() == null) { alert("Select a replacement first."); ev.consume(); } });
        if (dlg.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try { ReplacementService.save(db, cur.get()); } catch (SQLException ex) { alert("Could not save the rules: " + ex.getMessage()); }
        applyReplacement(i, lv.getSelectionModel().getSelectedItem().question());
    }
    private void editHeader() {
        if (current == null) { alert("Open or generate a paper first."); return; }
        Dialog<ButtonType> dlg = new Dialog<>(); dlg.setTitle("Edit paper header"); style(dlg);
        TextField col = new TextField(current.getCollege()), ti = new TextField(current.getTitle()), su = new TextField(current.getSubject()), du = new TextField(current.getDuration());
        du.setPromptText("e.g. 3 Hours"); TextArea in = area(current.getInstructions(), 4); in.setWrapText(true);
        GridPane g = new GridPane(); g.setHgap(10); g.setVgap(8); g.setPadding(new Insets(12));
        String[] names = {"College / institution", "Exam title", "Subject", "Duration", "Instructions"}; javafx.scene.Node[] f = {col, ti, su, du, in};
        for (int k = 0; k < f.length; k++) { g.add(new Label(names[k]), 0, k); g.add(f[k], 1, k); ((Region) f[k]).setPrefWidth(430); }
        dlg.getDialogPane().setContent(g); dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (dlg.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            current.setCollege(col.getText().trim()); current.setTitle(ti.getText().trim()); current.setSubject(su.getText().trim());
            current.setDuration(du.getText().trim()); current.setInstructions(in.getText().trim()); refreshEditor();
        }
    }
    /** Friendly section manager: add, rename, merge, reorder and delete sections. Cancel undoes everything done in the window. */
    private void manageSections() {
        if (current == null) { alert("Open or generate a paper first."); return; }
        Paper backup = deepCopy(current); Dialog<ButtonType> dlg = new Dialog<>(); dlg.setTitle("Manage sections"); style(dlg); dlg.setResizable(true);
        VBox rows = new VBox(8); rows.setPadding(new Insets(6)); ScrollPane sp = new ScrollPane(rows); sp.setFitToWidth(true); sp.setPrefSize(700, 360);
        TextField newName = new TextField(); newName.setPromptText("Name of the new section, for example Section D"); newName.setPrefWidth(340); Button add = new Button("+ Add section");
        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            rows.getChildren().clear(); List<String> secs = current.getSections();
            for (int i = 0; i < secs.size(); i++) {
                final int idx = i; final String name = secs.get(i); int cnt = 0, marks = 0; for (PaperQuestion q : current.getQuestions()) if (q.getSectionName().equals(name)) { cnt++; marks += q.getMarks(); }
                TextField tf = new TextField(name); tf.setPrefWidth(230);
                Runnable commit = () -> {
                    String nn = tf.getText().trim(); if (nn.isEmpty() || nn.equals(name)) { tf.setText(name); return; }
                    if (secs.contains(nn) && !confirm("A section called \"" + nn + "\" already exists. Merge \"" + name + "\" into it?")) { tf.setText(name); return; }
                    current.renameSection(name, nn); rebuild[0].run();
                };
                tf.setOnAction(e -> commit.run()); Button ren = new Button("Rename"); ren.getStyleClass().add("ghost"); ren.setOnAction(e -> commit.run());
                Button up = new Button("▲"), dn = new Button("▼"), del = new Button("Delete"); del.getStyleClass().add("danger"); up.getStyleClass().add("ghost"); dn.getStyleClass().add("ghost");
                up.setDisable(i == 0); dn.setDisable(i == secs.size() - 1);
                up.setOnAction(e -> { Collections.swap(secs, idx, idx - 1); current.normalizeSections(); rebuild[0].run(); });
                dn.setOnAction(e -> { Collections.swap(secs, idx, idx + 1); current.normalizeSections(); rebuild[0].run(); });
                del.setOnAction(e -> { if (deleteSection(name)) rebuild[0].run(); });
                Label inf = new Label(cnt + (cnt == 1 ? " question, " : " questions, ") + marks + " marks"); inf.setPrefWidth(150);
                HBox row = new HBox(8, up, dn, tf, ren, inf, del); row.setAlignment(Pos.CENTER_LEFT); rows.getChildren().add(row);
            }
            if (secs.isEmpty()) rows.getChildren().add(new Label("This paper has no sections yet. Add one below."));
        };
        add.setOnAction(e -> {
            String nn = newName.getText().trim(); if (nn.isEmpty()) { alert("Type a name for the new section first."); return; }
            if (current.getSections().stream().anyMatch(x -> x.equalsIgnoreCase(nn))) { alert("A section with that name already exists."); return; }
            current.getSections().add(nn); newName.clear(); rebuild[0].run();
        });
        newName.setOnAction(e -> add.fire()); rebuild[0].run();
        Label hint = new Label("Rename a section by editing its name and pressing Enter. Use the arrows to change the order. Questions are moved between sections by dragging them in the editor."); hint.setWrapText(true); hint.setMaxWidth(680);
        HBox addRow = new HBox(8, newName, add); addRow.setAlignment(Pos.CENTER_LEFT);
        ButtonType done = new ButtonType("Done", ButtonBar.ButtonData.OK_DONE), cancel = new ButtonType("Cancel - undo my changes", ButtonBar.ButtonData.CANCEL_CLOSE);
        dlg.getDialogPane().setContent(new VBox(10, hint, sp, addRow)); dlg.getDialogPane().getButtonTypes().addAll(done, cancel);
        if (dlg.showAndWait().orElse(cancel) != done) { current.getQuestions().clear(); current.getQuestions().addAll(backup.getQuestions()); current.setSections(backup.getSections()); }
        refreshEditor();
    }
    /** Returns true if the section was removed. A section that still has questions asks what to do with them. */
    private boolean deleteSection(String name) {
        List<PaperQuestion> in = current.getQuestions().stream().filter(q -> q.getSectionName().equals(name)).collect(Collectors.toList());
        List<String> others = current.getSections().stream().filter(x -> !x.equals(name)).collect(Collectors.toList());
        if (in.isEmpty()) { current.getSections().remove(name); return true; }
        ButtonType move = new ButtonType("Move them to another section"), del = new ButtonType("Delete the questions too");
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "\"" + name + "\" contains " + in.size() + " question(s). What should happen to them?", others.isEmpty() ? new ButtonType[]{del, ButtonType.CANCEL} : new ButtonType[]{move, del, ButtonType.CANCEL}); style(a);
        ButtonType r = a.showAndWait().orElse(ButtonType.CANCEL);
        if (r == move) {
            ChoiceDialog<String> cd = new ChoiceDialog<>(others.get(0), others); style(cd); cd.setHeaderText("Move the questions to which section?"); Optional<String> t = cd.showAndWait(); if (t.isEmpty()) return false;
            in.forEach(q -> q.setSectionName(t.get())); current.getSections().remove(name); current.normalizeSections(); return true;
        }
        if (r == del) { current.getQuestions().removeAll(in); current.getSections().remove(name); return true; }
        return false;
    }
    private void markPaperUsed() {
        if (current == null) { alert("Open or generate a paper first."); return; }
        if (current.getPaperId() == 0) { alert("Save the paper first (Save paper), then mark it as used."); return; }
        if (!confirm("Record this paper as USED today?\n\nIts questions will count as used for the Never Repeat option and appear in each question's usage history.\nPreviewing, printing or saving a draft does not record anything; only this button does.\n(You can undo it from Saved Papers > Unmark as used.)")) return;
        try { int n = usageSvc.markUsed(current, java.time.LocalDate.now()); info("Recorded: " + n + " bank question(s) are now marked as used today."); if (tabs.getSelectionModel().getSelectedIndex() == 1) refreshDash(); }
        catch (SQLException e) { alert("Could not record usage: " + e.getMessage()); }
    }
    /** Version list with compare and restore. Restoring creates a NEW version; old snapshots are never changed. */
    private void versionHistory(int paperId) {
        if (paperId == 0) { alert("This paper has not been saved yet, so it has no versions. Use Save paper first."); return; }
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Version history"); style(d); d.setResizable(true);
        ListView<PaperVersionInfo> lv = new ListView<>(); lv.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE); lv.setPrefSize(720, 340);
        lv.setCellFactory(l -> new ListCell<>() { @Override protected void updateItem(PaperVersionInfo v, boolean e) { super.updateItem(v, e); setText(e || v == null ? null : "Version " + v.versionNo() + "   " + v.createdAt().replace('T', ' ') + "   |   " + v.questions() + " questions, " + Math.round(v.totalMarks()) + " marks\n      " + v.summary()); } });
        Runnable load = () -> { try { lv.getItems().setAll(versionSvc.versions(paperId)); } catch (SQLException e) { alert("Could not load versions: " + e.getMessage()); } }; load.run();
        Button cmp = new Button("Compare"), rst = new Button("Restore as new version"); rst.getStyleClass().add("danger");
        cmp.setOnAction(e -> {
            List<PaperVersionInfo> sel = new ArrayList<>(lv.getSelectionModel().getSelectedItems()); if (sel.isEmpty()) { alert("Select one version (compared with the latest) or two versions (Ctrl+click)."); return; }
            if (sel.size() == 1) sel.add(lv.getItems().get(0)); if (sel.size() != 2) { alert("Select at most two versions."); return; }
            sel.sort(Comparator.comparingInt(PaperVersionInfo::versionNo)); PaperVersionInfo a = sel.get(0), b = sel.get(1); if (a.id() == b.id()) { alert("That is the latest version. Select an older one too."); return; }
            try { String text = "Version " + a.versionNo() + " -> version " + b.versionNo() + "\nChanges: " + versionSvc.changes(a.id(), b.id()) + "\n\n" + intelSvc.compare(versionSvc.load(a.id()), versionSvc.load(b.id())).toText();
                Dialog<ButtonType> cd = new Dialog<>(); cd.setTitle("Compare versions"); style(cd); cd.setResizable(true); TextArea ta = area(text, 24); ta.setEditable(false); ta.setPrefWidth(760); cd.getDialogPane().setContent(ta); cd.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); cd.showAndWait(); }
            catch (SQLException ex) { alert("Could not compare: " + ex.getMessage()); }
        });
        rst.setOnAction(e -> {
            PaperVersionInfo v = lv.getSelectionModel().getSelectedItem(); if (v == null) { alert("Select the version to restore."); return; }
            if (!confirm("Restore version " + v.versionNo() + "?\n\nThe saved paper will be replaced by that version's content, and the result is saved as a NEW version. Nothing in the history is lost.")) return;
            try { Paper r = versionSvc.restore(paperId, v.id()); papers.setAll(paperSvc.loadAll()); if (current != null && current.getPaperId() == paperId) { current = deepCopy(r); refreshEditor(); } refreshDash(); load.run(); info("Restored. A new version was created."); }
            catch (SQLException ex) { alert("Could not restore: " + ex.getMessage()); }
        });
        d.getDialogPane().setContent(new VBox(8, new Label("Every Save that changes the paper creates a version. Select a version to compare or restore."), lv, new HBox(8, cmp, rst))); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait();
    }

    /* ---------- Saved papers ---------- */
    private javafx.scene.Node savedTab() {
        ListView<Paper> lv = new ListView<>(papers); lv.getStyleClass().add("q-list");
        lv.setCellFactory(l -> new ListCell<>() { @Override protected void updateItem(Paper p, boolean e) { super.updateItem(p, e); setText(null);
            if (e || p == null) { setGraphic(null); return; }
            Label t = new Label(p.getTitle() + " - " + p.getSubject()); t.getStyleClass().add("summary");
            VBox c = new VBox(6, t, new HBox(6, chip("#" + p.getPaperId(), null), chip(p.getTotalMarks() + " marks", "chip-marks"), chip(p.getQuestions().size() + " questions", null), chip(p.getGenerationMode(), null), chip("" + p.getCreationDate(), null)));
            c.getStyleClass().add("qcard"); setGraphic(c); } });
        Button open = new Button("Open / edit"), prt = new Button("Print preview"), hist = new Button("Version history"), unmark = new Button("Unmark as used"), del = new Button("Delete"); del.getStyleClass().add("danger");
        hist.setOnAction(e -> { Paper p = lv.getSelectionModel().getSelectedItem(); if (p != null) versionHistory(p.getPaperId()); });
        unmark.setOnAction(e -> { Paper p = lv.getSelectionModel().getSelectedItem(); if (p == null) return; try { if (!usageSvc.isMarked(p.getPaperId())) { info("This paper is not marked as used."); return; } if (confirm("Remove the usage record of this paper? Its questions will no longer count as used.")) { usageSvc.unmark(p.getPaperId()); info("Usage record removed."); } } catch (SQLException ex) { alert(ex.getMessage()); } });
        open.setOnAction(e -> { Paper p = lv.getSelectionModel().getSelectedItem(); if (p != null) { current = deepCopy(p); refreshEditor(); tabs.getSelectionModel().select(3); } });
        prt.setOnAction(e -> { Paper p = lv.getSelectionModel().getSelectedItem(); if (p != null) { printPaper = p; tabs.getSelectionModel().select(5); updatePreview(); } });
        del.setOnAction(e -> { Paper p = lv.getSelectionModel().getSelectedItem(); if (p != null && confirm("Delete this saved paper?")) { papers.remove(p); savePapers(); refreshDash(); } });
        VBox.setVgrow(lv, Priority.ALWAYS);
        return titled("Saved Papers", lv, new HBox(12, open, prt, hist, unmark, del));
    }

    /* ---------- Print preview: designed layouts (see PrintLayout) ---------- */
    private final ChoiceBox<String> optSize = new ChoiceBox<>(FXCollections.observableArrayList("Small", "Normal", "Large"));
    private final CheckBox optBorder = new CheckBox("Page border"), optRoll = new CheckBox("Name / Roll No. line"), optNumbers = new CheckBox("Footer with page numbers");
    private javafx.scene.Node printTab() {
        printKind.setValue("Question Paper"); optSize.setValue("Normal"); optBorder.setSelected(true); optNumbers.setSelected(true);
        printKind.setOnAction(e -> updatePreview()); optSize.setOnAction(e -> updatePreview()); optBorder.setOnAction(e -> updatePreview()); optRoll.setOnAction(e -> updatePreview()); optNumbers.setOnAction(e -> updatePreview());
        pv.getStyleClass().add("paper"); pv.setSpacing(4); pv.setMinWidth(620); pv.setMaxWidth(620);
        StackPane holder = new StackPane(pv); holder.setPadding(new Insets(10)); StackPane.setAlignment(pv, Pos.TOP_CENTER);
        ScrollPane sp = new ScrollPane(holder); sp.setFitToWidth(true); VBox.setVgrow(sp, Priority.ALWAYS);
        Button print = new Button("Print"); print.setOnAction(e -> doPrint());
        return titled("Print Preview", new HBox(10, new Label("Document"), printKind, new Label("Text size"), optSize, print), new HBox(16, optBorder, optRoll, optNumbers), sp);
    }
    private PrintLayout.Options printOptions() { int size = switch (optSize.getValue()) { case "Small" -> 10; case "Large" -> 13; default -> 11; }; return new PrintLayout.Options(size, optRoll.isSelected()); }
    private List<javafx.scene.Node> printNodes(double width) {
        PaperAnalysis a = null;
        if ("Blueprint".equals(printKind.getValue())) try { a = intelSvc.analyze(printPaper); } catch (SQLException e) { /* the tables still print, without the coverage figure */ }
        return new PrintLayout(st, printOptions(), width).build(printPaper, printKind.getValue(), a);
    }
    private void updatePreview() {
        if (printPaper == null) { pv.getChildren().setAll(new Label("Open or generate a paper first.")); return; }
        pv.setBorder(optBorder.isSelected() ? BLACK : null); pv.getChildren().setAll(printNodes(540));
    }
    /** Pages are filled node by node; a heading flagged "keep" never ends a page alone. */
    private void doPrint() {
        if (printPaper == null) { alert("Open or generate a paper first."); return; }
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) { alert("No printer available. Install a PDF printer (for example Microsoft Print to PDF) to save a PDF."); return; }
        if (!job.showPrintDialog(stage)) return;
        double pw = job.getJobSettings().getPageLayout().getPrintableWidth(), ph = job.getJobSettings().getPageLayout().getPrintableHeight();
        double pad = 18, inner = pw - 2 * pad - 4, footerH = optNumbers.isSelected() ? 26 : 0, budget = ph - 2 * pad - footerH - 6;
        List<javafx.scene.Node> nodes = printNodes(inner); List<List<javafx.scene.Node>> pages = new ArrayList<>(); List<javafx.scene.Node> cur = new ArrayList<>(); double used = 0;
        for (int i = 0; i < nodes.size(); i++) {
            javafx.scene.Node n = nodes.get(i); double nh = n.prefHeight(inner) + 4, need = nh;
            if ("keep".equals(n.getUserData()) && i + 1 < nodes.size()) need += nodes.get(i + 1).prefHeight(inner) + 4;
            if (used + need > budget && !cur.isEmpty()) { pages.add(cur); cur = new ArrayList<>(); used = 0; }
            cur.add(n); used += nh;
        }
        pages.add(cur);
        for (int i = 0; i < pages.size(); i++) {
            VBox content = new VBox(4); content.getChildren().addAll(pages.get(i)); Region fill = new Region(); VBox.setVgrow(fill, Priority.ALWAYS); VBox pg = new VBox(content, fill);
            if (optNumbers.isSelected()) { Text ft = new Text(printPaper.getTitle() + "     |     Page " + (i + 1) + " of " + pages.size()); ft.setFont(Font.font("SansSerif", 9)); ft.setWrappingWidth(inner); ft.setTextAlignment(TextAlignment.CENTER); pg.getChildren().add(ft); }
            pg.setPadding(new Insets(pad)); if (optBorder.isSelected()) pg.setBorder(BLACK); pg.setPrefSize(pw - 2, ph - 2); pg.setMinSize(pw - 2, ph - 2); pg.setMaxSize(pw - 2, ph - 2); pg.layout();
            if (!job.printPage(pg)) { alert("Printing failed."); break; }
        }
        job.endJob();
    }

    /* ---------- Paper intelligence ---------- */
    private ChoiceBox<String> anSource; private VBox anBody; private final List<Paper> anPapers = new ArrayList<>(); private boolean anLoading;
    private static boolean badMinutes(String s) { if (s.isBlank()) return false; try { return Double.parseDouble(s.trim()) <= 0; } catch (NumberFormatException e) { return true; } }
    private String paperStatus() {
        try { PaperAnalysis a = intelSvc.analyze(current); return "   |   Est. time: " + Math.round(a.estimatedMinutes()) + " min" + (a.availableMinutes() != null ? " of " + a.availableMinutes() : "") + "   |   Warnings: " + a.warnings().size() + " (see Analysis tab)"; }
        catch (SQLException e) { return ""; }
    }
    private javafx.scene.Node analysisTab() {
        anSource = new ChoiceBox<>(); anSource.setPrefWidth(420); anBody = new VBox(16); anBody.setPadding(new Insets(8));
        anSource.valueProperty().addListener((o, a, b) -> renderAnalysis());
        Button ref = new Button("Refresh"), set = new Button("Targets and thresholds"), syl = new Button("Syllabus topics"), cmp = new Button("Compare with another paper...");
        for (Button b : List.of(set, syl, cmp)) b.getStyleClass().add("ghost");
        ref.setOnAction(e -> refreshAnalysis()); set.setOnAction(e -> analysisSettingsDialog()); syl.setOnAction(e -> syllabusDialog()); cmp.setOnAction(e -> comparePapers());
        ScrollPane sp = new ScrollPane(anBody); sp.setFitToWidth(true); VBox.setVgrow(sp, Priority.ALWAYS);
        return titled("Paper Intelligence", new HBox(8, new Label("Paper:"), anSource, ref, set, syl, cmp), sp);
    }
    private void refreshAnalysis() {
        if (anSource == null) return; String keep = anSource.getValue(); anPapers.clear(); List<String> labels = new ArrayList<>();
        if (current != null) { anPapers.add(current); labels.add("Current paper in the editor"); }
        for (Paper p : papers) { anPapers.add(p); labels.add("Saved #" + p.getPaperId() + "  " + p.getTitle() + " - " + p.getSubject()); }
        anLoading = true; anSource.getItems().setAll(labels); if (keep != null && labels.contains(keep)) anSource.setValue(keep); else if (!labels.isEmpty()) anSource.setValue(labels.get(0)); else anSource.setValue(null); anLoading = false;
        renderAnalysis();
    }
    private Label sh(String t) { Label l = new Label(t); l.getStyleClass().add("summary"); return l; }
    private javafx.scene.Node bar(double pct, String color) {
        Region r = new Region(); r.setPrefSize(Math.max(0, Math.min(100, pct)) * 2, 14); r.setMaxWidth(Region.USE_PREF_SIZE); r.setStyle("-fx-background-color:" + color + ";-fx-background-radius:4;");
        StackPane t = new StackPane(r); t.setAlignment(Pos.CENTER_LEFT); t.setMinWidth(200); t.setPrefWidth(200); t.setMaxWidth(200); t.setStyle("-fx-background-color:#e0e3f3;-fx-background-radius:4;"); return t;
    }
    private void renderAnalysis() {
        if (anLoading || anBody == null) return; anBody.getChildren().clear(); int i = anSource.getSelectionModel().getSelectedIndex();
        if (i < 0 || i >= anPapers.size()) { anBody.getChildren().add(new Label("Generate or open a paper to analyse it.")); return; }
        try {
            PaperAnalysis a = intelSvc.analyze(anPapers.get(i));
            HBox cards = new HBox(20, statCard(new Label("" + a.totalMarks()), "Total marks"), statCard(new Label("" + a.questionCount()), "Questions"),
                statCard(new Label(Math.round(a.coveragePercent()) + "%"), "Syllabus covered (" + a.coveredCount() + " of " + a.syllabusSize() + " topics)"),
                statCard(new Label(Math.round(a.estimatedMinutes()) + " min"), "Estimated time" + (a.availableMinutes() != null ? " of " + a.availableMinutes() : "") + " (estimate)")); cards.setAlignment(Pos.CENTER);
            anBody.getChildren().add(cards);
            VBox warn = new VBox(4, sh("WARNINGS"));
            if (a.warnings().isEmpty()) warn.getChildren().add(new Label("No warnings: every checked measure is within your targets."));
            for (String w : a.warnings()) { Label l = new Label("!  " + w); l.setWrapText(true); l.setStyle("-fx-text-fill:#b26a00;-fx-font-weight:bold;"); warn.getChildren().add(l); }
            anBody.getChildren().add(warn);
            // coverage heatmap
            FlowPane heat = new FlowPane(8, 8); int max = a.topicMarks().values().stream().mapToInt(Integer::intValue).max().orElse(1);
            List<Map.Entry<String, Integer>> es = new ArrayList<>(a.topicMarks().entrySet()); es.sort((x, y) -> y.getValue() - x.getValue());
            for (Map.Entry<String, Integer> e : es) { double ratio = (double) e.getValue() / max; Color c = Color.WHITE.interpolate(Color.web("#3f51b5"), 0.15 + 0.85 * ratio); boolean out = a.outsideSyllabus().contains(e.getKey());
                heat.getChildren().add(heatCell(e.getKey() + (out ? " (outside syllabus)" : ""), e.getValue() + " marks", c, ratio > 0.5, out ? "#ff9800" : "#9fa8da", e.getKey() + ": " + e.getValue() + " marks = " + Math.round(e.getValue() * 100.0 / Math.max(1, a.totalMarks())) + "% of the paper")); }
            for (String t : a.uncovered()) heat.getChildren().add(heatCell(t, "not covered", Color.web("#ffebee"), false, "#e57373", t + ": not represented in this paper"));
            anBody.getChildren().addAll(sh("SYLLABUS COVERAGE HEATMAP (darker = more marks, red = not covered)"), heat);
            // difficulty
            VBox diff = new VBox(6, sh("DIFFICULTY (share of marks is the main measure)"));
            for (Difficulty d : Difficulty.values()) { int k = d.ordinal(); double off = Math.abs(a.diffMarkPercent()[k] - a.settings().target(d)); boolean bad = a.totalMarks() > 0 && off > a.settings().tolerance();
                Label nm = new Label(d.name().charAt(0) + d.name().substring(1).toLowerCase()); nm.setPrefWidth(70);
                Label tx = new Label(a.diffMarks()[k] + " marks (" + Math.round(a.diffMarkPercent()[k]) + "%)  |  " + a.diffCounts()[k] + " questions (" + Math.round(a.diffCountPercent()[k]) + "%)  |  target " + Math.round(a.settings().target(d)) + "%"); if (bad) tx.setStyle("-fx-text-fill:#b26a00;-fx-font-weight:bold;");
                diff.getChildren().add(new HBox(10, nm, bar(a.diffMarkPercent()[k], bad ? "#ff9800" : "#3f51b5"), tx)); }
            anBody.getChildren().add(diff);
            VBox bl = new VBox(6, sh("BLOOM LEVELS (only classified questions are meaningful)"));
            for (Bloom b : Bloom.values()) { int[] v = a.bloom().get(b); if (v[1] == 0 && b != Bloom.UNKNOWN) continue; double pc = a.totalMarks() == 0 ? 0 : v[0] * 100.0 / a.totalMarks(); Label nm = new Label(b.label()); nm.setPrefWidth(90);
                bl.getChildren().add(new HBox(10, nm, bar(pc, b == Bloom.UNKNOWN ? "#9e9e9e" : "#00897b"), new Label(v[0] + " marks (" + Math.round(pc) + "%)  |  " + v[1] + " questions"))); }
            anBody.getChildren().add(bl);
            VBox sc = new VBox(4, sh("SECTIONS")); a.sections().forEach((n, v) -> sc.getChildren().add(new Label(n + ":  " + v[1] + " questions, " + v[0] + " marks"))); anBody.getChildren().add(sc);
            Label tl = new Label("Time: " + Math.round(a.estimatedMinutes()) + " minutes in total. This is an ESTIMATE from a rule of thumb (1.5 min per mark, adjusted for difficulty); " + a.manualMinutesCount() + " of " + a.questionCount() + " questions use a time you entered yourself.");
            tl.setWrapText(true); anBody.getChildren().addAll(sh("ESTIMATED TIME"), tl);
            VBox sim = new VBox(8, sh("DUPLICATE AND SIMILAR QUESTIONS (warnings only - nothing is deleted)"));
            if (a.similar().isEmpty()) sim.getChildren().add(new Label("None found."));
            for (SimilarPair p : a.similar()) { Label l = new Label(levelText(p.level()) + ":  " + p.labelA() + " and " + p.labelB() + " - " + p.reason()); l.setWrapText(true); l.setMaxWidth(560); HBox row = new HBox(8, l);
                if (p.idA() != null && p.idB() != null && !p.idA().equals(p.idB())) { for (String[] dcs : new String[][]{{"Duplicate", "DUPLICATE"}, {"Related but distinct", "RELATED_DISTINCT"}, {"Not related", "NOT_RELATED"}}) { Button b = new Button(dcs[0]); b.getStyleClass().add("ghost");
                    b.setOnAction(e -> { try { intelSvc.decide(p.idA(), p.idB(), dcs[1]); renderAnalysis(); } catch (SQLException ex) { alert(ex.getMessage()); } }); row.getChildren().add(b); } }
                sim.getChildren().add(row); }
            anBody.getChildren().add(sim);
        } catch (SQLException e) { alert("Could not analyse the paper: " + e.getMessage()); }
    }
    private String levelText(String l) { return switch (l) { case "EXACT" -> "Identical"; case "VERY_SIMILAR" -> "Very similar"; case "SAME_CONCEPT" -> "Same concept"; default -> "Confirmed duplicate"; }; }
    private javafx.scene.Node heatCell(String name, String sub, Color bg, boolean light, String border, String tip) {
        Label n = new Label(shorten(name, 40)); n.setWrapText(true); n.setMaxWidth(160); Label v = new Label(sub); String fg = light ? "white" : "#1a237e"; n.setStyle("-fx-text-fill:" + fg + ";-fx-font-weight:bold;"); v.setStyle("-fx-text-fill:" + fg + ";");
        VBox c = new VBox(3, n, v); c.setPrefSize(170, 64); c.setPadding(new Insets(8)); c.setStyle("-fx-background-radius:8;-fx-border-radius:8;-fx-border-color:" + border + ";-fx-background-color:rgb(" + (int) (bg.getRed() * 255) + "," + (int) (bg.getGreen() * 255) + "," + (int) (bg.getBlue() * 255) + ");");
        Tooltip.install(c, new Tooltip(tip)); return c;
    }
    private void analysisSettingsDialog() {
        try {
            AnalysisSettings st = intelSvc.settings(); String[] names = {"Easy target (% of marks)", "Medium target (%)", "Hard target (%)", "Allowed deviation (percentage points)", "One topic may take at most (% of marks)"};
            double[] vals = {st.easy(), st.medium(), st.hard(), st.tolerance(), st.excessPercent()}; List<Spinner<Double>> sp = new ArrayList<>(); GridPane g = new GridPane(); g.setHgap(10); g.setVgap(8); g.setPadding(new Insets(12));
            for (int k = 0; k < 5; k++) { Spinner<Double> s2 = new Spinner<>(0.0, 100.0, vals[k], 1.0); s2.setEditable(true); sp.add(s2); g.add(new Label(names[k]), 0, k); g.add(s2, 1, k); }
            Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Targets and thresholds"); style(d); d.getDialogPane().setContent(new VBox(8, g, new Label("The three difficulty targets must add up to 100."))); d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, ev -> { sp.forEach(x -> x.increment(0)); if (Math.abs(sp.get(0).getValue() + sp.get(1).getValue() + sp.get(2).getValue() - 100) > 0.5) { alert("Easy + Medium + Hard must add up to 100."); ev.consume(); } });
            if (d.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) { intelSvc.setSettings(new AnalysisSettings(sp.get(0).getValue(), sp.get(1).getValue(), sp.get(2).getValue(), sp.get(3).getValue(), sp.get(4).getValue())); renderAnalysis(); refreshEditor(); }
        } catch (SQLException e) { alert("Could not read or save the settings: " + e.getMessage()); }
    }
    private void syllabusDialog() {
        try {
            Set<String> active = intelSvc.syllabus(); Map<String, BooleanProperty> m = new LinkedHashMap<>(); topics.forEach(t -> m.put(t, new SimpleBooleanProperty(active.contains(t))));
            ListView<String> lv = new ListView<>(topics); lv.setCellFactory(CheckBoxListCell.forListView(m::get)); lv.setPrefSize(660, 420);
            Button all = new Button("Select all"), none = new Button("Select none"); all.getStyleClass().add("ghost"); none.getStyleClass().add("ghost"); all.setOnAction(e -> m.values().forEach(p -> p.set(true))); none.setOnAction(e -> m.values().forEach(p -> p.set(false)));
            Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Active syllabus topics"); style(d); d.getDialogPane().setContent(new VBox(8, new Label("Tick the topics in the syllabus for this exam. Coverage is measured against these only."), lv, new HBox(8, all, none)));
            d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            if (d.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) { Set<String> sel = new LinkedHashSet<>(); m.forEach((k, v) -> { if (v.get()) sel.add(k); }); intelSvc.setSyllabus(sel); renderAnalysis(); refreshEditor(); }
        } catch (SQLException e) { alert("Could not read or save the syllabus: " + e.getMessage()); }
    }
    private void comparePapers() {
        int i = anSource.getSelectionModel().getSelectedIndex(); if (i < 0) { alert("Choose a paper first."); return; }
        List<String> others = new ArrayList<>(); for (int k = 0; k < anPapers.size(); k++) if (k != i) others.add(anSource.getItems().get(k));
        if (others.isEmpty()) { alert("You need a second paper to compare. Save another paper first."); return; }
        ChoiceDialog<String> cd = new ChoiceDialog<>(others.get(0), others); style(cd); cd.setHeaderText("Compare the selected paper with:");
        cd.showAndWait().ifPresent(label -> { int j = anSource.getItems().indexOf(label);
            try { String text = intelSvc.compare(anPapers.get(i), anPapers.get(j)).toText(); Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Paper comparison"); style(d); d.setResizable(true);
                TextArea ta = area(text, 24); ta.setEditable(false); ta.setPrefWidth(760); d.getDialogPane().setContent(ta); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait(); }
            catch (SQLException e) { alert("Could not compare: " + e.getMessage()); } });
    }
    private Question bankQuestion(Integer id) { return id == null ? null : bank.stream().filter(q -> q.getQuestionId() == id).findFirst().orElse(null); }
    private void duplicateCheckDialog() {
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Duplicate and similar questions"); style(d); d.setResizable(true); VBox list = new VBox(10); ScrollPane sp = new ScrollPane(list); sp.setFitToWidth(true); sp.setPrefSize(800, 520); Runnable[] load = new Runnable[1];
        java.util.function.Consumer<List<SimilarPair>> render = ps -> {
            list.getChildren().clear(); list.getChildren().add(new Label(ps.isEmpty() ? "No duplicate or very similar questions found." : ps.size() + " pair(s) to check. Nothing is deleted automatically."));
            for (SimilarPair p : ps) {
                Question qa = bankQuestion(p.idA()), qb = bankQuestion(p.idB()); if (qa == null || qb == null) continue;
                Label ta = new Label("#" + qa.getQuestionId() + ": " + shorten(qa.getQuestionContent().replace("\n", " "), 150)), tb = new Label("#" + qb.getQuestionId() + ": " + shorten(qb.getQuestionContent().replace("\n", " "), 150));
                for (Label l : List.of(ta, tb)) { l.setWrapText(true); l.setMaxWidth(730); }
                Label why = new Label(p.reason()); why.getStyleClass().add("sub"); HBox bt = new HBox(8); Button cmp = new Button("Compare"); cmp.getStyleClass().add("ghost");
                cmp.setOnAction(e -> { try { compareDialog(relatedSvc.forQuestion(qa), qb); } catch (SQLException ex) { alert(ex.getMessage()); } }); bt.getChildren().add(cmp);
                for (String[] dcs : new String[][]{{"Duplicate", "DUPLICATE"}, {"Related but distinct", "RELATED_DISTINCT"}, {"Not related", "NOT_RELATED"}}) { Button b = new Button(dcs[0]); b.getStyleClass().add("ghost");
                    b.setOnAction(e -> { try { intelSvc.decide(qa.getQuestionId(), qb.getQuestionId(), dcs[1]); load[0].run(); } catch (SQLException ex) { alert(ex.getMessage()); } }); bt.getChildren().add(b); }
                VBox card = new VBox(6, chip(levelText(p.level()), "chip-marks"), ta, tb, why, bt); card.getStyleClass().add("qcard"); list.getChildren().add(card);
            }
        };
        load[0] = () -> {
            ProgressIndicator pi = new ProgressIndicator(); pi.setPrefSize(26, 26); list.getChildren().setAll(new HBox(10, pi, new Label("Checking the whole bank for duplicates...")));
            PaperIntelligenceService.DupInputs in; try { in = intelSvc.dupInputs(); } catch (SQLException e) { list.getChildren().setAll(new Label("Could not check: " + e.getMessage())); return; }
            List<Question> copy = new ArrayList<>(bank);
            Task<List<SimilarPair>> t = new Task<>() { @Override protected List<SimilarPair> call() { return PaperIntelligenceService.detectBank(copy, in, 100); } };
            t.setOnSucceeded(ev -> render.accept(t.getValue())); t.setOnFailed(ev -> list.getChildren().setAll(new Label("Could not check: " + t.getException())));
            Thread th = new Thread(t, "dup-check"); th.setDaemon(true); th.start();
        };
        load[0].run(); d.getDialogPane().setContent(sp); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait();
    }

    /* ---------- Related questions ---------- */
    private void addToCurrent(Question q) {
        if (current == null) { alert("Open or generate a paper first, then add the question."); return; }
        List<PaperQuestion> l = current.getQuestions(); l.add(new PaperQuestion(q, l.isEmpty() ? "Section A" : l.get(l.size() - 1).getSectionName())); refreshEditor();
    }
    private javafx.scene.Node usagePanel(Question q) {
        Label h = new Label("USAGE HISTORY"); h.getStyleClass().add("summary"); VBox v = new VBox(4, h);
        try {
            List<UsageRecord> us = usageSvc.history(q.getQuestionId());
            if (us.isEmpty()) v.getChildren().add(new Label("Never used in a paper marked as used."));
            else { v.getChildren().add(new Label("Used " + us.size() + (us.size() == 1 ? " time" : " times") + ", last on " + us.get(0).usedOn() + "."));
                for (int i = 0; i < Math.min(5, us.size()); i++) v.getChildren().add(new Label("   " + us.get(i).usedOn() + "  -  " + shorten(us.get(i).paperTitle() == null ? "" : us.get(i).paperTitle(), 40))); }
        } catch (SQLException e) { v.getChildren().add(new Label("Usage history unavailable")); }
        return v;
    }
    private javafx.scene.Node relatedPreview(Question q) {
        Label h = new Label("RELATED QUESTIONS"); h.getStyleClass().add("summary"); VBox v = new VBox(6, h);
        try {
            RelatedProbe p = relatedSvc.forQuestion(q); RelatedResult r = relatedSvc.suggest(p, RelatedMode.SAME_CONCEPT, Set.of(q.getQuestionId()), 3);
            if (r.related().isEmpty()) v.getChildren().add(new Label("No related questions found yet."));
            for (RelatedSuggestion s : r.related()) { Label l = new Label("#" + s.question().getQuestionId() + "  " + shorten(s.question().getQuestionContent().replace("\n", " "), 55)); l.setWrapText(true); l.setMaxWidth(300); v.getChildren().add(new HBox(8, chip("Match " + Math.round(s.score()), "chip-marks"), l)); }
            if (!r.duplicates().isEmpty()) v.getChildren().add(new Label(r.duplicates().size() + " possible duplicate(s) found"));
            Button more = new Button("Show all related..."); more.getStyleClass().add("ghost"); more.setOnAction(e -> showRelated("Related to question #" + q.getQuestionId(), p, Set.of(q.getQuestionId()), this::addToCurrent, null)); v.getChildren().add(more);
        } catch (SQLException e) { v.getChildren().add(new Label("Related questions unavailable")); }
        return v;
    }
    private void relatedForPaperQuestion(int i) {
        PaperQuestion pq = current.getQuestions().get(i); Integer oid = pq.getOriginalQuestionId(); Set<String> manual = new LinkedHashSet<>(), excl = new LinkedHashSet<>();
        try {
            if (oid != null) { for (QuestionTagInfo t : tagSvc.tagsOf(oid)) if (t.source().equals("MANUAL")) manual.add(t.name()); excl.addAll(tagSvc.excludedNames(oid)); }
            RelatedProbe p = relatedSvc.forText(oid == null ? 0 : oid, pq.getQuestionContent(), pq.getAnswerContent(), pq.getTopic(), pq.getMarks(), pq.getDifficulty(), manual, excl, pq.getBloom());
            Set<Integer> inPaper = current.getQuestions().stream().map(PaperQuestion::getOriginalQuestionId).filter(Objects::nonNull).collect(Collectors.toSet());
            showRelated("Related to question " + (i + 1) + " of the paper", p, inPaper, this::addToCurrent, q -> tryReplace(i, q));
        } catch (SQLException e) { alert("Could not find related questions: " + e.getMessage()); }
    }
    private void viewQuestion(Question q) {
        VBox box = new VBox(10); box.getStyleClass().add("detail"); box.setPadding(new Insets(16)); showDetail(box, q);
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Question #" + q.getQuestionId()); style(d); ScrollPane sp = new ScrollPane(box); sp.setFitToWidth(true); sp.setPrefSize(520, 520);
        d.getDialogPane().setContent(sp); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait();
    }
    private void compareDialog(RelatedProbe p, Question o) {
        VBox left = compareColumn("This question", p.text(), p.answer(), p.marks() + " marks", p.difficulty().name(), p.topic(), p.tags());
        VBox right = compareColumn("Suggestion #" + o.getQuestionId(), o.getQuestionContent(), o.getAnswerContent(), o.getMarks() + " marks", o.getDifficulty().name(), o.getTopic(), Set.of());
        HBox h = new HBox(16, left, right); HBox.setHgrow(left, Priority.ALWAYS); HBox.setHgrow(right, Priority.ALWAYS);
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Compare side by side"); style(d); d.setResizable(true); ScrollPane sp = new ScrollPane(h); sp.setFitToWidth(true); sp.setPrefSize(860, 520);
        d.getDialogPane().setContent(sp); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait();
    }
    private VBox compareColumn(String title, String q, String a, String marks, String diff, String topic, Set<String> tags) {
        Label t = new Label(title); t.getStyleClass().add("summary"); Text qt = new Text(q), at = new Text(a);
        for (Text x : List.of(qt, at)) { x.setFont(Font.font("Monospaced", 13)); x.setWrappingWidth(380); }
        HBox chips = new HBox(6, chip(marks, "chip-marks"), chip(diff, null), chip(shorten(topic, 28), null)); FlowPane tg = new FlowPane(6, 6); tags.forEach(x -> tg.getChildren().add(chip(x, "chip-auto")));
        VBox v = new VBox(8, t, chips, tg, new Label("QUESTION"), qt, new Separator(), new Label("ANSWER"), at); v.getStyleClass().add("detail"); v.setPadding(new Insets(14)); return v;
    }
    private void weightsDialog() {
        try {
            RelatedWeights w = relatedSvc.weights(); String[] names = {"Shared tags (max points)", "Same topic", "Shared keywords", "Text similarity", "Same Bloom level", "Marks very different (penalty)", "Marked unrelated (penalty)", "Hide suggestions below"};
            double[] vals = {w.tags(), w.topic(), w.keywords(), w.text(), w.bloom(), w.marksPenalty(), w.unrelatedPenalty(), w.minScore()};
            Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Match score settings"); style(d); GridPane g = new GridPane(); g.setHgap(10); g.setVgap(8); g.setPadding(new Insets(12)); List<Spinner<Double>> sp = new ArrayList<>();
            for (int k = 0; k < names.length; k++) { Spinner<Double> s2 = new Spinner<>(0.0, 100.0, vals[k], 1.0); s2.setEditable(true); sp.add(s2); g.add(new Label(names[k]), 0, k); g.add(s2, 1, k); }
            d.getDialogPane().setContent(new VBox(8, g, new Label("The Match score is a transparent weighted sum of these points (default total 100). It is not an AI probability."))); d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            if (d.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) { sp.forEach(x -> x.increment(0)); relatedSvc.setWeights(new RelatedWeights(sp.get(0).getValue(), sp.get(1).getValue(), sp.get(2).getValue(), sp.get(3).getValue(), sp.get(4).getValue(), sp.get(5).getValue(), sp.get(6).getValue(), sp.get(7).getValue())); }
        } catch (SQLException e) { alert("Could not read or save the settings: " + e.getMessage()); }
    }
    /** The Related Questions panel. onAdd / onReplace may be null when the action does not apply. */
    private void showRelated(String title, RelatedProbe probe, Set<Integer> exclude, java.util.function.Consumer<Question> onAdd, java.util.function.Consumer<Question> onReplace) {
        Set<Integer> ex = new HashSet<>(exclude); Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Related questions"); style(d); d.setResizable(true);
        ChoiceBox<RelatedMode> mode = new ChoiceBox<>(FXCollections.observableArrayList(RelatedMode.values())); mode.setValue(RelatedMode.SAME_CONCEPT);
        Button gear = new Button("Score settings"); gear.getStyleClass().add("ghost");
        Label head = new Label(title); head.getStyleClass().add("summary"); Label note = new Label("Match score = transparent weighted points (tags, topic, keywords, wording). It is not an AI probability.");
        VBox list = new VBox(10); ScrollPane sp = new ScrollPane(list); sp.setFitToWidth(true); sp.setPrefSize(760, 480);
        Runnable[] load = new Runnable[1];
        load[0] = () -> {
            list.getChildren().clear();
            try {
                RelatedResult r = relatedSvc.suggest(probe, mode.getValue(), ex, 12);
                if (r.related().isEmpty()) list.getChildren().add(new Label("No related questions found for this mode."));
                for (RelatedSuggestion s : r.related()) {
                    Question q = s.question(); HBox chips = new HBox(6, chip("Match score " + Math.round(s.score()), "chip-marks"), chip(q.getMarks() + " marks", null), diffChip(q.getDifficulty()), chip(shorten(q.getTopic(), 30), null));
                    FlowPane tg = new FlowPane(6, 6); s.sharedTags().forEach(x -> tg.getChildren().add(chip(x, "chip-auto")));
                    Label pv2 = new Label(shorten(q.getQuestionContent().strip(), 240)); pv2.setWrapText(true); pv2.setMaxWidth(690);
                    Label why = new Label("Why: " + (s.reasons().isEmpty() ? "weak match" : String.join("; ", s.reasons()))); why.setWrapText(true); why.setMaxWidth(690); why.getStyleClass().add("sub");
                    Button view = new Button("View"), cmp = new Button("Compare"), nr = new Button("Not related"), hide = new Button("Hide"); view.getStyleClass().add("ghost"); cmp.getStyleClass().add("ghost"); nr.getStyleClass().add("ghost"); hide.getStyleClass().add("ghost");
                    view.setOnAction(e -> viewQuestion(q)); cmp.setOnAction(e -> compareDialog(probe, q));
                    nr.setDisable(probe.id() == 0); hide.setDisable(probe.id() == 0);
                    nr.setOnAction(e -> { try { relatedSvc.feedback(probe.id(), q.getQuestionId(), "UNRELATED"); load[0].run(); } catch (SQLException x) { alert(x.getMessage()); } });
                    hide.setOnAction(e -> { try { relatedSvc.feedback(probe.id(), q.getQuestionId(), "EXCLUDE"); load[0].run(); } catch (SQLException x) { alert(x.getMessage()); } });
                    HBox bt = new HBox(8, view, cmp);
                    if (onAdd != null) { Button add = new Button("Add to current paper"); add.setOnAction(e -> { onAdd.accept(q); ex.add(q.getQuestionId()); load[0].run(); }); bt.getChildren().add(add); }
                    if (onReplace != null) { Button rp = new Button("Replace selected"); rp.setOnAction(e -> { onReplace.accept(q); d.close(); }); bt.getChildren().add(rp); }
                    bt.getChildren().addAll(nr, hide);
                    VBox card = new VBox(6, chips, tg, pv2, why, bt); card.getStyleClass().add("qcard"); list.getChildren().add(card);
                }
                if (!r.duplicates().isEmpty()) {
                    Label h2 = new Label("Possible duplicates (flagged, not recommended as alternatives)"); h2.getStyleClass().add("summary"); list.getChildren().add(h2);
                    for (RelatedSuggestion s : r.duplicates()) { Button view = new Button("View"); view.getStyleClass().add("ghost"); view.setOnAction(e -> viewQuestion(s.question())); Label l = new Label("#" + s.question().getQuestionId() + "  " + shorten(s.question().getQuestionContent().replace("\n", " "), 70) + "   [" + s.reasons().get(0) + "]"); l.setWrapText(true); l.setMaxWidth(600); list.getChildren().add(new HBox(8, view, l)); }
                }
            } catch (SQLException e) { list.getChildren().add(new Label("Could not load suggestions: " + e.getMessage())); }
        };
        mode.setOnAction(e -> load[0].run()); gear.setOnAction(e -> { weightsDialog(); load[0].run(); }); load[0].run();
        HBox bar = new HBox(10, new Label("Show:"), mode, gear); bar.setAlignment(Pos.CENTER_LEFT);
        d.getDialogPane().setContent(new VBox(8, head, note, bar, sp)); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait();
    }

    /* ---------- Tags ---------- */
    private void retagQuietly(List<Question> qs) { invalidateRelated(); try { tagSvc.retag(qs, null); } catch (SQLException e) { alert("Could not update tags: " + e.getMessage()); } }
    private void retagById(Integer id) { if (id != null) bank.stream().filter(x -> x.getQuestionId() == id).findFirst().ifPresent(x -> retagQuietly(List.of(x))); }
    private void loadUserTags(Question q, Draft d) {
        try { for (QuestionTagInfo t : tagSvc.tagsOf(q.getQuestionId())) if (t.source().equals("MANUAL")) d.manualTags.add(t.name()); d.excludedTags.addAll(tagSvc.excludedNames(q.getQuestionId())); }
        catch (SQLException e) { alert("Could not load tags: " + e.getMessage()); }
    }
    private void applyTags(Question q, Draft d) { invalidateRelated(); try { tagSvc.applyUserTags(q, d.manualTags, d.excludedTags); } catch (SQLException e) { alert("Could not save tags: " + e.getMessage()); } }
    private javafx.scene.Node tagRow(Question q) {
        FlowPane fp = new FlowPane(6, 6); Label h = new Label("TAGS"); h.getStyleClass().add("summary");
        try {
            Map<Integer, TagMatch> why = tagSvc.analyze(q.getQuestionContent(), q.getAnswerContent());
            for (QuestionTagInfo t : tagSvc.tagsOf(q.getQuestionId())) {
                boolean auto = t.source().equals("AUTO"); Label c = chip(t.name() + (auto ? "  (auto)" : "  (manual)"), auto ? "chip-auto" : "chip-manual");
                TagMatch m = why.get(t.tagId()); if (auto && m != null) Tooltip.install(c, new Tooltip("Matched \"" + m.phrase() + "\" in the " + m.where() + " (confidence " + Math.round(m.confidence() * 100) + "%)"));
                fp.getChildren().add(c);
            }
            if (fp.getChildren().isEmpty()) fp.getChildren().add(new Label("No tags yet"));
        } catch (SQLException e) { fp.getChildren().add(new Label("Tags unavailable")); }
        return new VBox(6, h, fp);
    }
    /** Live tag suggestions while typing (debounced; nothing is written until the question is saved). */
    private javafx.scene.Node tagPanel(Draft d, TextArea q, TextArea a) {
        FlowPane auto = new FlowPane(6, 6), manual = new FlowPane(6, 6), excl = new FlowPane(6, 6);
        ComboBox<String> pick = new ComboBox<>(); pick.setEditable(true); pick.setPromptText("Type or choose a tag");
        try { pick.getItems().setAll(tagSvc.allTags().stream().map(Tag::name).collect(Collectors.toList())); } catch (SQLException e) { /* list stays empty */ }
        Button add = new Button("Add tag"); add.getStyleClass().add("ghost");
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            auto.getChildren().clear(); manual.getChildren().clear(); excl.getChildren().clear();
            try {
                Map<Integer, String> names = tagSvc.tagNames();
                for (TagMatch m : tagSvc.analyze(q.getText(), a.getText()).values()) {
                    String n = names.get(m.tagId()); if (n == null || d.manualTags.contains(n) || d.excludedTags.contains(n)) continue;
                    Label c = chip(n, "chip-auto"); Tooltip.install(c, new Tooltip("Matched \"" + m.phrase() + "\" in the " + m.where()));
                    Button x = new Button("x"); x.getStyleClass().add("danger"); x.setOnAction(e -> { d.excludedTags.add(n); refresh[0].run(); });
                    auto.getChildren().add(new HBox(3, c, x));
                }
            } catch (SQLException e) { auto.getChildren().add(new Label("Suggestions unavailable")); }
            if (auto.getChildren().isEmpty()) auto.getChildren().add(new Label("None yet - suggestions appear as you type"));
            for (String n : d.manualTags) { Button x = new Button("x"); x.getStyleClass().add("danger"); x.setOnAction(e -> { d.manualTags.remove(n); refresh[0].run(); }); manual.getChildren().add(new HBox(3, chip(n, "chip-manual"), x)); }
            for (String n : d.excludedTags) { Button r = new Button("restore"); r.getStyleClass().add("ghost"); r.setOnAction(e -> { d.excludedTags.remove(n); refresh[0].run(); }); excl.getChildren().add(new HBox(3, chip(n, null), r)); }
        };
        PauseTransition deb = new PauseTransition(Duration.millis(450)); deb.setOnFinished(e -> refresh[0].run());
        q.textProperty().addListener((o, x, y) -> deb.playFromStart()); a.textProperty().addListener((o, x, y) -> deb.playFromStart());
        add.setOnAction(e -> { String n = pick.getEditor().getText().trim(); if (!n.isEmpty()) { d.manualTags.add(n); d.excludedTags.remove(n); pick.getEditor().clear(); refresh[0].run(); } });
        refresh[0].run(); Label h = new Label("TAGS"); h.getStyleClass().add("summary");
        return new VBox(6, h, new Label("Suggested automatically (hover for the reason, x = not relevant)"), auto, new Label("Manual tags"), manual, new HBox(8, pick, add), new Label("Excluded for this question"), excl);
    }
    private void tagErr(SQLException e) { alert(e.getMessage() != null && e.getMessage().contains("UNIQUE") ? "That name or phrase already exists." : "Tag operation failed: " + e.getMessage()); }
    private Optional<String[]> textDialog(String title, String l1, String v1, String l2, String v2) {
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle(title); style(d); TextField a = new TextField(v1), b = new TextField(v2); a.setPrefWidth(320);
        GridPane g = new GridPane(); g.setHgap(10); g.setVgap(8); g.setPadding(new Insets(12)); g.add(new Label(l1), 0, 0); g.add(a, 1, 0); g.add(new Label(l2), 0, 1); g.add(b, 1, 1);
        d.getDialogPane().setContent(g); d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, ev -> { if (a.getText().isBlank()) { alert("A name is required."); ev.consume(); } });
        return d.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK ? Optional.of(new String[]{a.getText().trim(), b.getText().trim()}) : Optional.empty();
    }
    private Optional<Object[]> ruleDialog(TagRule r) {
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle(r == null ? "New rule" : "Edit rule"); style(d);
        TextField ph = new TextField(r == null ? "" : r.phrase()); ph.setPrefWidth(320);
        ChoiceBox<MatchMode> md = new ChoiceBox<>(FXCollections.observableArrayList(MatchMode.values())); md.setValue(r == null ? MatchMode.PHRASE : r.mode());
        Spinner<Integer> pr = new Spinner<>(-100, 1000, r == null ? 0 : r.priority()); pr.setEditable(true);
        CheckBox en = new CheckBox("Enabled"); en.setSelected(r == null || r.enabled());
        GridPane g = new GridPane(); g.setHgap(10); g.setVgap(8); g.setPadding(new Insets(12));
        g.add(new Label("Keyword or phrase"), 0, 0); g.add(ph, 1, 0); g.add(new Label("Match type"), 0, 1); g.add(md, 1, 1); g.add(new Label("Priority"), 0, 2); g.add(pr, 1, 2); g.add(en, 1, 3);
        Label help = new Label("EXACT_WORD: one whole word.  PHRASE: whole words in order.  PREFIX: last word may continue (polymorph matches polymorphism).\nHigher priority wins; then the longer phrase. Matching ignores case and punctuation and never matches inside other words.");
        help.setWrapText(true); help.setMaxWidth(430);
        d.getDialogPane().setContent(new VBox(8, g, help)); d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, ev -> { if (TextUtil.normalize(ph.getText()).isEmpty()) { alert("Enter at least one word."); ev.consume(); } });
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return Optional.empty();
        pr.increment(0); return Optional.of(new Object[]{ph.getText().trim(), md.getValue(), pr.getValue(), en.isSelected()});
    }
    private void refreshTagScreen() {
        invalidateRelated(); if (tagList == null) return; Tag sel = tagList.getSelectionModel().getSelectedItem();
        try {
            tagCounts = tagSvc.questionCounts(); tagList.getItems().setAll(tagSvc.allTags());
            if (sel != null) tagList.getItems().stream().filter(t -> t.id() == sel.id()).findFirst().ifPresent(t -> tagList.getSelectionModel().select(t));
        } catch (SQLException e) { tagErr(e); }
        refreshRules(); tagList.refresh();
    }
    private void refreshRules() {
        Tag t = tagList.getSelectionModel().getSelectedItem();
        try { ruleTable.getItems().setAll(t == null ? List.<TagRule>of() : tagSvc.rulesFor(t.id())); } catch (SQLException e) { tagErr(e); }
    }
    private javafx.scene.Node tagTab() {
        tagList = new ListView<>(); tagList.getStyleClass().add("q-list"); tagList.setPrefWidth(330);
        tagList.setCellFactory(l -> new ListCell<>() { @Override protected void updateItem(Tag t, boolean e) { super.updateItem(t, e); setText(e || t == null ? null : t.name() + (t.group() == null ? "" : "   [" + t.group() + "]") + "   - " + tagCounts.getOrDefault(t.id(), 0) + " questions"); } });
        ruleTable = new TableView<>(); ruleTable.setPlaceholder(new Label("Select a tag to see its trigger phrases"));
        String[] heads = {"Trigger phrase", "Match type", "Priority", "Enabled"}; int[] widths = {260, 110, 80, 80};
        for (int i = 0; i < 4; i++) { final int k = i; TableColumn<TagRule, String> c = new TableColumn<>(heads[i]); c.setPrefWidth(widths[i]);
            c.setCellValueFactory(cd -> { TagRule r = cd.getValue(); return new javafx.beans.property.SimpleStringProperty(k == 0 ? r.phrase() : k == 1 ? r.mode().name() : k == 2 ? "" + r.priority() : r.enabled() ? "yes" : "no"); }); ruleTable.getColumns().add(c); }
        tagList.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> refreshRules());
        Button nt = new Button("New tag"), et = new Button("Edit tag"), mt = new Button("Merge into..."), dt = new Button("Delete tag"); dt.getStyleClass().add("danger");
        nt.setOnAction(e -> textDialog("New tag", "Tag name", "", "Group / subject (optional)", "").ifPresent(v -> { try { tagSvc.createTag(v[0], v[1]); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } }));
        et.setOnAction(e -> { Tag t = tagList.getSelectionModel().getSelectedItem(); if (t == null) return;
            textDialog("Edit tag", "Tag name", t.name(), "Group / subject", t.group() == null ? "" : t.group()).ifPresent(v -> { try { tagSvc.updateTag(t.id(), v[0], v[1]); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } }); });
        mt.setOnAction(e -> { Tag t = tagList.getSelectionModel().getSelectedItem(); if (t == null) return;
            List<String> others = tagList.getItems().stream().filter(x -> x.id() != t.id()).map(Tag::name).collect(Collectors.toList()); if (others.isEmpty()) return;
            ChoiceDialog<String> cd = new ChoiceDialog<>(others.get(0), others); style(cd); cd.setHeaderText("Merge \"" + t.name() + "\" into which tag?");
            cd.showAndWait().ifPresent(n -> tagList.getItems().stream().filter(x -> x.name().equals(n)).findFirst().ifPresent(target -> { if (confirm("Move all rules and questions of \"" + t.name() + "\" into \"" + n + "\" and delete \"" + t.name() + "\"?")) try { tagSvc.mergeTags(t.id(), target.id()); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } })); });
        dt.setOnAction(e -> { Tag t = tagList.getSelectionModel().getSelectedItem(); if (t != null && confirm("Delete tag \"" + t.name() + "\", its rules and its links to questions?")) try { tagSvc.deleteTag(t.id()); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } });
        Button ar = new Button("Add rule"), er = new Button("Edit rule"), tr = new Button("Enable / disable"), pr = new Button("Preview matches"), dr = new Button("Delete rule"); dr.getStyleClass().add("danger");
        ar.setOnAction(e -> { Tag t = tagList.getSelectionModel().getSelectedItem(); if (t == null) { alert("Select a tag first."); return; }
            ruleDialog(null).ifPresent(v -> { try { tagSvc.addRule(t.id(), (String) v[0], (MatchMode) v[1], (Integer) v[2]); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } }); });
        er.setOnAction(e -> { TagRule r = ruleTable.getSelectionModel().getSelectedItem(); if (r == null) return;
            ruleDialog(r).ifPresent(v -> { try { tagSvc.updateRule(new TagRule(r.id(), (String) v[0], "", r.tagId(), (MatchMode) v[1], (Boolean) v[3], (Integer) v[2])); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } }); });
        tr.setOnAction(e -> { TagRule r = ruleTable.getSelectionModel().getSelectedItem(); if (r != null) try { tagSvc.setRuleEnabled(r, !r.enabled()); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } });
        dr.setOnAction(e -> { TagRule r = ruleTable.getSelectionModel().getSelectedItem(); if (r != null && confirm("Delete the rule \"" + r.phrase() + "\"?")) try { tagSvc.deleteRule(r.id()); refreshTagScreen(); } catch (SQLException ex) { tagErr(ex); } });
        pr.setOnAction(e -> { TagRule r = ruleTable.getSelectionModel().getSelectedItem(); if (r == null) { alert("Select a rule first."); return; }
            List<String> hits = tagSvc.previewRule(r, new ArrayList<>(bank)); Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Rule preview"); style(d);
            TextArea ta = area(hits.size() + " question(s) match \"" + r.phrase() + "\":\n\n" + String.join("\n\n", hits), 18); ta.setEditable(false); ta.setWrapText(true); ta.setPrefWidth(680);
            d.getDialogPane().setContent(ta); d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE); d.showAndWait(); });
        TextField ignore = new TextField(); ignore.setPrefWidth(360); ignore.setPromptText("words to ignore, separated by commas");
        try { ignore.setText(tagSvc.ignoreWords()); } catch (SQLException e) { /* leave blank */ }
        Button saveIgnore = new Button("Save ignore list"); saveIgnore.getStyleClass().add("ghost");
        saveIgnore.setOnAction(e -> { try { tagSvc.setIgnoreWords(ignore.getText()); alert("Saved. Re-tag the question bank to apply it."); } catch (SQLException ex) { tagErr(ex); } });
        Button retag = new Button("Re-tag question bank"); retag.setOnAction(e -> runRetag());
        VBox left = new VBox(8, new Label("TAGS"), tagList, new HBox(6, nt, et), new HBox(6, mt, dt)); VBox.setVgrow(tagList, Priority.ALWAYS);
        VBox right = new VBox(8, new Label("TRIGGER PHRASES FOR THE SELECTED TAG"), ruleTable, new HBox(6, ar, er, tr), new HBox(6, pr, dr)); VBox.setVgrow(ruleTable, Priority.ALWAYS); HBox.setHgrow(right, Priority.ALWAYS);
        for (Label l : List.of((Label) left.getChildren().get(0), (Label) right.getChildren().get(0))) l.getStyleClass().add("summary");
        HBox body = new HBox(14, left, right); VBox.setVgrow(body, Priority.ALWAYS);
        refreshTagScreen();
        return titled("Tag Manager", body, new HBox(10, new Label("Ignore words:"), ignore, saveIgnore, retag));
    }
    /** Re-tags the whole bank on a background thread with a progress window, so the screen stays responsive. */
    private void runRetag() {
        List<Question> snapshot = new ArrayList<>(bank);
        Task<Void> task = new Task<>() { @Override protected Void call() throws Exception { tagSvc.retag(snapshot, p -> updateProgress(p, 1.0)); return null; } };
        ProgressBar pb = new ProgressBar(0); pb.setPrefWidth(360); pb.progressProperty().bind(task.progressProperty());
        Stage ps = new Stage(); ps.initOwner(stage); ps.initModality(Modality.APPLICATION_MODAL); ps.setTitle("Re-tagging"); ps.setOnCloseRequest(ev -> ev.consume());
        VBox pbox = new VBox(12, new Label("Re-tagging " + snapshot.size() + " questions... manual tags are kept."), pb); pbox.setPadding(new Insets(20)); pbox.setAlignment(Pos.CENTER);
        Scene sc = new Scene(pbox); sc.getStylesheets().add(css); ps.setScene(sc);
        task.setOnSucceeded(ev -> { ps.close(); refreshTagScreen(); alert("Re-tagging finished for " + snapshot.size() + " questions."); });
        task.setOnFailed(ev -> { ps.close(); alert("Re-tagging failed and was rolled back: " + task.getException().getMessage()); });
        Thread t = new Thread(task, "retag"); t.setDaemon(true); t.start(); ps.show();
    }

    /* ---------- Database screen, CSV import / export, backup ---------- */
    private javafx.scene.Node healthTab() {
        healthBody = new VBox(14); healthBody.setPadding(new Insets(8)); healthStatus = new Label("Press Calculate to analyse the question bank.");
        Button calc = new Button("Calculate"), set = new Button("Weights and targets"); set.getStyleClass().add("ghost");
        calc.setOnAction(e -> refreshHealth()); set.setOnAction(e -> healthSettingsDialog());
        ScrollPane sp = new ScrollPane(healthBody); sp.setFitToWidth(true); VBox.setVgrow(sp, Priority.ALWAYS);
        return titled("Question Bank Health", new HBox(10, calc, set, healthStatus), sp);
    }
    /** Reads the database here, then does the heavy duplicate check on a worker thread so the screen stays responsive. */
    private void refreshHealth() {
        if (healthBody == null) return; BankHealthService.Prepared prep;
        try { prep = healthSvc.prepare(); } catch (SQLException e) { alert("Could not read the data: " + e.getMessage()); return; }
        List<Question> copy = new ArrayList<>(bank); healthStatus.setText("Calculating...");
        Task<BankHealthCalculator.Report> t = new Task<>() { @Override protected BankHealthCalculator.Report call() { return healthSvc.compute(copy, prep); } };
        t.setOnSucceeded(ev -> { healthStatus.setText("Calculated for " + copy.size() + " questions."); renderHealth(t.getValue()); });
        t.setOnFailed(ev -> healthStatus.setText("Could not calculate: " + t.getException()));
        Thread th = new Thread(t, "health"); th.setDaemon(true); th.start();
    }
    private void renderHealth(BankHealthCalculator.Report r) {
        healthBody.getChildren().clear(); long sc = Math.round(r.score());
        Label big = new Label(sc + " / 100"); big.setStyle("-fx-font-size:48px;-fx-font-weight:bold;-fx-text-fill:" + (sc >= 75 ? "#2e7d32" : sc >= 50 ? "#e68900" : "#c62828") + ";");
        VBox card = new VBox(4, big, new Label("Bank health score  (" + r.questions() + " questions)")); card.getStyleClass().add("card"); card.setMaxWidth(340); card.setAlignment(Pos.CENTER);
        VBox comps = new VBox(10, sh("HOW THE SCORE IS BUILT  (points = weight x fraction)"));
        for (BankHealthCalculator.Component c : r.components()) {
            Label nm = new Label(c.name()); nm.setPrefWidth(160); nm.setStyle("-fx-font-weight:bold;"); Label pts = new Label(String.format("%.1f of %.0f points", c.points(), c.weight())); pts.setPrefWidth(120);
            Label ex = new Label(c.explanation()); ex.setWrapText(true); ex.setMaxWidth(520); HBox row = new HBox(10, nm, bar(c.fraction() * 100, "#3f51b5"), pts, ex); row.setAlignment(Pos.CENTER_LEFT); comps.getChildren().add(row);
        }
        VBox recs = new VBox(6, sh("RECOMMENDATIONS")); for (String x : r.recommendations()) { Label l = new Label("-  " + x); l.setWrapText(true); recs.getChildren().add(l); }
        healthBody.getChildren().addAll(card, comps, recs);
    }
    private void healthSettingsDialog() {
        try {
            BankHealthCalculator.Settings st0 = healthSvc.settings(); List<Spinner<Double>> sp = new ArrayList<>(); GridPane g = new GridPane(); g.setHgap(10); g.setVgap(8); g.setPadding(new Insets(12));
            for (int k = 0; k < 6; k++) { Spinner<Double> s2 = new Spinner<>(0.0, 100.0, st0.weights()[k], 1.0); s2.setEditable(true); sp.add(s2); g.add(new Label(BankHealthCalculator.NAMES[k] + " (weight)"), 0, k); g.add(s2, 1, k); }
            Spinner<Integer> tp = new Spinner<>(1, 100, st0.targetPerTopic()); tp.setEditable(true); g.add(new Label("Target questions per topic"), 0, 6); g.add(tp, 1, 6);
            Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Weights and targets"); style(d); d.getDialogPane().setContent(new VBox(8, g, new Label("The score is the weighted average of the six components, shown out of 100. Difficulty targets come from the Analysis tab.")));
            d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            if (d.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) { sp.forEach(x -> x.increment(0)); tp.increment(0); double[] w = new double[6]; for (int k = 0; k < 6; k++) w[k] = sp.get(k).getValue(); healthSvc.setSettings(new BankHealthCalculator.Settings(w, tp.getValue())); refreshHealth(); }
        } catch (SQLException e) { alert("Could not read or save the settings: " + e.getMessage()); }
    }
    private javafx.scene.Node dbTab() {
        dbInfo = area("", 16); dbInfo.setEditable(false); VBox.setVgrow(dbInfo, Priority.ALWAYS);
        Button imp = new Button("Import questions (CSV)"), exp = new Button("Export questions (CSV)"), expT = new Button("Export topics (TXT)");
        Button bkNow = new Button("Back up now"), bkTo = new Button("Back up to..."), rst = new Button("Restore from backup..."); rst.getStyleClass().add("danger");
        CheckBox auto = new CheckBox("Back up automatically before upgrading the database"); try { auto.setSelected("1".equals(db.setting("auto_backup", "1"))); } catch (SQLException e) { auto.setSelected(true); }
        auto.setOnAction(e -> { try { db.setSetting("auto_backup", auto.isSelected() ? "1" : "0"); } catch (SQLException ex) { alert(ex.getMessage()); } });
        imp.setOnAction(e -> importCsv());
        exp.setOnAction(e -> { File f = saveFile("questions.csv", "CSV files", "*.csv"); if (f != null) try { ImportExportService.exportQuestions(bank, f.toPath()); alert("Exported " + bank.size() + " questions."); } catch (IOException ex) { alert("Export failed: " + ex.getMessage()); } });
        expT.setOnAction(e -> { File f = saveFile("topics.txt", "Text files", "*.txt"); if (f != null) try { ImportExportService.exportTopics(topics, f.toPath()); alert("Exported " + topics.size() + " topics."); } catch (IOException ex) { alert("Export failed: " + ex.getMessage()); } });
        bkNow.setOnAction(e -> { try { backupReport(BackupService.backupNow(db)); } catch (SQLException | IOException ex) { alert("Backup failed: " + ex.getMessage()); } });
        bkTo.setOnAction(e -> { File f = saveFile("PaperWallah-backup-" + BackupService.timestamp() + ".db", "Database backup", "*.db"); if (f == null) return; try { f.delete(); BackupService.backup(db, f.toPath()); backupReport(f.toPath()); } catch (SQLException ex) { alert("Backup failed: " + ex.getMessage()); } });
        rst.setOnAction(e -> restoreBackup());
        refreshDb();
        return titled("Database", new HBox(10, imp, exp, expT), new HBox(10, bkNow, bkTo, rst), auto, dbInfo);
    }
    private void backupReport(Path p) {
        BackupService.Validation v = BackupService.validate(p);
        info("Backup saved to:\n" + p + "\n\nChecked: " + (v.ok() ? "the copy is healthy and holds " + v.questions() + " questions, " + v.topics() + " topics and " + v.papers() + " papers." : "PROBLEM - " + v.message()));
    }
    private void restoreBackup() {
        FileChooser fc = new FileChooser(); fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Database backup", "*.db")); Path dir = BackupService.defaultBackupDir(db); if (Files.isDirectory(dir)) fc.setInitialDirectory(dir.toFile());
        File f = fc.showOpenDialog(stage); if (f == null) return; BackupService.Validation v = BackupService.validate(f.toPath());
        if (!v.ok()) { alert("This file cannot be restored:\n" + v.message()); return; }
        if (!confirm("RESTORE this backup?\n\nIt holds " + v.questions() + " questions, " + v.topics() + " topics and " + v.papers() + " papers.\nThis REPLACES everything now in PaperWallah (" + bank.size() + " questions, " + papers.size() + " saved papers).\nA safety copy of the current data is saved first, so you can undo this.")) return;
        try {
            Path safety = BackupService.restore(db, f.toPath()); afterRestore(); info("Restore complete.\n\nYour previous data was saved to:\n" + safety);
        } catch (Exception ex) { alert("Restore failed. Your previous data was put back where possible.\n\n" + ex.getMessage()); try { afterRestore(); } catch (Exception e2) { alert("Could not reload the data: " + e2.getMessage()); } }
    }
    private void afterRestore() throws Exception { initServices(); reloadAll(); tagSvc.seedStarterIfNeeded(); current = null; printPaper = null; refreshEditor(); refreshDash(); refreshTagScreen(); refreshAnalysis(); refreshDb(); }
    private File saveFile(String name, String desc, String ext) { FileChooser fc = new FileChooser(); fc.setInitialFileName(name); fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(desc, ext)); return fc.showSaveDialog(stage); }
    private void refreshDb() {
        if (dbInfo == null || db == null) return;
        String ver; try { ver = "" + db.schemaVersion(); } catch (SQLException e) { ver = "unknown"; }
        dbInfo.setText("Database file: " + db.file() + "\nStatus: connected (SQLite, WAL mode, foreign keys on)\nSchema version: " + ver + "\nImages folder: " + db.file().getParent().resolve("images")
            + "\n\nRecords\n  Topics: " + topics.size() + "\n  Questions: " + bank.size() + "\n  Saved papers: " + papers.size() + "\n\n--- Last migration report ---\n" + lastReport());
    }
    private String lastReport() { try { return db.setting("migration_report", "(none)"); } catch (SQLException e) { return "(unavailable)"; } }
    private void importCsv() {
        FileChooser fc = new FileChooser(); fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv")); File f = fc.showOpenDialog(stage); if (f == null) return;
        List<ImportExportService.Row> rows;
        try { rows = ImportExportService.parse(f.toPath()); } catch (IOException | RuntimeException e) { alert("Cannot read this CSV: " + e.getMessage()); return; }
        Map<String, Question> byText = new HashMap<>(); for (Question q : bank) byText.putIfAbsent(ImportExportService.norm(q.getQuestionContent()), q);
        List<ImportExportService.Row> valid = rows.stream().filter(r -> r.error() == null).collect(Collectors.toList());
        long dups = valid.stream().filter(r -> byText.containsKey(ImportExportService.norm(r.question()))).count();
        StringBuilder pv2 = new StringBuilder("Rows read: " + rows.size() + "\nValid: " + valid.size() + "\nInvalid: " + (rows.size() - valid.size()) + "\nDuplicates of existing questions: " + dups + "\n");
        rows.stream().filter(r -> r.error() != null).limit(8).forEach(r -> pv2.append("\n  line ").append(r.line()).append(": ").append(r.error()));
        pv2.append("\n\nPreview:"); valid.stream().limit(6).forEach(r -> pv2.append("\n  [").append(r.marks()).append("] ").append(shorten(r.topic(), 30)).append(": ").append(shorten(r.question().replace("\n", " "), 60)));
        Dialog<ButtonType> d = new Dialog<>(); d.setTitle("Import preview"); style(d);
        ChoiceBox<String> policy = new ChoiceBox<>(FXCollections.observableArrayList("Skip duplicates", "Update existing question", "Import duplicates as new")); policy.setValue("Skip duplicates");
        TextArea ta = area(pv2.toString(), 14); ta.setEditable(false); ta.setPrefWidth(620);
        d.getDialogPane().setContent(new VBox(10, ta, new HBox(8, new Label("If a question already exists:"), policy))); d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (valid.isEmpty() || d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) { if (valid.isEmpty()) alert("No valid rows to import."); return; }
        int mode = policy.getItems().indexOf(policy.getValue()), added = 0, updated = 0, skipped = 0; List<Question> touched = new ArrayList<>();
        for (ImportExportService.Row r : valid) {
            Question ex = byText.get(ImportExportService.norm(r.question()));
            if (ex != null && mode == 0) { skipped++; continue; }
            if (!topics.contains(r.topic())) topics.add(r.topic());
            if (ex != null && mode == 1) { ex.setAnswerContent(r.answer()); ex.setMarks(r.marks()); ex.setDifficulty(r.difficulty()); ex.setTopic(r.topic()); ex.getImagePaths().clear(); ex.getImagePaths().addAll(r.images()); ex.setBloom(r.bloom()); ex.setEstimatedMinutes(r.minutes()); touched.add(ex); updated++; }
            else { Question q = new Question(editSvc.nextId(), r.question(), r.answer(), r.marks(), r.difficulty(), r.topic()); q.getImagePaths().addAll(r.images()); q.setBloom(r.bloom()); q.setEstimatedMinutes(r.minutes()); bank.add(q); byText.putIfAbsent(ImportExportService.norm(r.question()), q); touched.add(q); added++; }
        }
        final int fa = added, fu = updated, fs = skipped; List<Question> snapshot = new ArrayList<>(bank);
        runDbTask("Saving " + touched.size() + " imported question(s) and updating their tags...", () -> { questionSvc.sync(snapshot); tagSvc.retag(touched, null); }, () -> { refreshDash(); info("Import finished: " + fa + " added, " + fu + " updated, " + fs + " skipped."); });
    }
    public static void main(String[] a) { launch(a); }
}
