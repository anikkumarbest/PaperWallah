# PaperWallah – Smart Question Paper Generator

A desktop application (Java + JavaFX) that helps teachers keep a question bank, generate balanced question papers automatically, fine-tune them, and print the question paper, answer key and blueprint.

It works **fully offline**. There is no database server, no internet connection and no API. All data is stored in plain files on your computer.

---

## Features

| Area | What you can do |
|---|---|
| **Question Bank** | Add, edit, delete and search questions. Filter by marks, difficulty and topic. Questions show as cards, with a formatted detail panel (question, images, answer). |
| **Marks** | Each question is worth 1 to 6 marks. |
| **Topics** | Starts with 60 syllabus topics. Teachers can add or remove topics (a topic that still has questions cannot be removed). |
| **Images** | Attach images to questions with a live thumbnail preview. Every image is copied into the app's `images` folder under a unique name, so two files with the same name never clash. |
| **Generate – by total marks** | Enter a total (for example 50) and tick the allowed question marks. The app picks the most even split of question counts and chooses random, non-repeating questions. |
| **Generate – by blueprint** | Define sections as rows: name, number of questions, marks each, topics and difficulty. A live message shows whether the sections add up to your target total. |
| **Multiple topics** | Both generation modes allow one, several or all topics. |
| **Paper Editor** | Drag and drop questions to reorder them or move them between sections, edit, replace from the bank, remove, add manual questions, edit the paper header, and rename or merge sections. |
| **Smart edit saving** | When you change a bank question inside a paper you choose: *correct the existing question*, *create a new question*, or *keep the change in this paper only*. |
| **Saved Papers** | Papers are saved as separate copies, so later changes to the bank never alter an old paper. |
| **Print Preview** | Question Paper, Answer Key and Blueprint, with a page border, centred header, images and page numbers. Print to any printer or to PDF. |

---

## Requirements

- **JDK 17 or newer** (JDK 21 recommended) – for example Temurin from adoptium.net
- **Maven** (included inside IntelliJ IDEA, or install it separately for the command line)
- Internet is needed **only once**, so Maven can download JavaFX and JUnit. After that the app runs offline.

---

## How to run

### Option A – IntelliJ IDEA (easiest)

1. Install JDK 21 and IntelliJ IDEA Community Edition.
2. Unzip the project. In IntelliJ choose **Open** and select the `pom.xml` file, then **Open as Project**.
3. Wait for the Maven download to finish (progress bar at the bottom).
4. If IntelliJ reports "No SDK", go to *File → Project Structure → Project* and pick your JDK.
5. Open the **Maven** panel (right side) and run:
   - **Lifecycle → test** to run the unit tests
   - **Plugins → javafx → javafx:run** to start the app

> Do not start `Main.java` with the green play button at first. It often fails with "JavaFX runtime components are missing". The Maven `javafx:run` route avoids this.

### Option B – Command line

```bash
mvn test            # run the unit tests
mvn javafx:run      # start the application
```

Run the commands from the folder that contains `pom.xml`.

---

## Automatic tags (Phase 2)

Every question gets **tags** automatically, using rules you can edit. Nothing needs the internet.

- **How matching works:** the question text and the answer text are both checked. Matching ignores upper/lower case and punctuation, works on whole words only (so `class` does not match `classification`, and `int` does not match `print`), supports multi-word phrases, and has three match types: whole word, phrase, and prefix (`polymorph` matches `polymorphism`).
- **Conflicts:** higher priority wins, then the longer phrase. Words used by one match are not reused, so "priority queue" does not also trigger a `queue` rule.
- **Auto vs manual:** automatic tags (dashed, teal) are rebuilt whenever a question is saved, imported, or the bank is re-tagged. Manual tags (purple) are never removed by re-tagging. If an automatic tag is wrong for one question, click **x** to exclude it for that question.
- **While you type** in the Add/Edit question window, suggested tags appear after a short pause, with a tooltip showing which phrase triggered each one. Nothing is saved until you save the question.
- **Tags tab:** create, rename, merge and delete tags (with an optional group such as "Data Structures"), add trigger phrases with a match type and priority, switch rules on or off, preview which questions a rule would match, keep an ignore list for ambiguous words, and **Re-tag question bank** (runs with a progress window).
- **Starter rules** for about 28 common computing tags are added on first run. They are only a starting point; edit or delete them, and add your own for any subject.

## Related questions (Phase 3)

When you view or edit a question, or work in the Paper Editor, PaperWallah suggests related questions. It is fully offline and uses a **transparent score, not AI**:

| Signal | Default points | How it is measured |
|---|---|---|
| Shared tags | up to 50 | overlap of the two questions' tags |
| Same topic | 20 | exact topic match |
| Shared keywords | up to 15 | the question's most important words that also appear in the other question |
| Similar wording | up to 10 | TF-IDF cosine similarity of question + answer text |
| Same Bloom level | up to 5 | both questions have the same Bloom level (unclassified questions earn nothing) |

Penalties apply when marks are very different or when you marked the suggestion "Not related". The result is shown as **Match score** with a "Why" line for every suggestion. The weights can be changed with **Score settings** in the Related Questions window.

- **Where:** a short panel in the Question Bank details, a **Show related questions** button in the Add/Edit window (works on unsaved text), and a **Related** button on every question card in the Paper Editor.
- **Modes:** same concept, alternative wording, easier version, harder version, and same topic with different tags.
- **Actions:** View, Compare side by side, Add to current paper, Replace selected (from the Paper Editor), Not related (lowers the score) and Hide (never suggest it for this question again).
- **Duplicates** (identical wording or 97%+ similar) are listed separately and never recommended as alternatives. The question itself and questions already in the paper are left out.

## Paper intelligence (Phase 4)

The **Analysis** tab checks any paper (the one in the editor or a saved one). Everything is calculated offline and every figure is explained on screen.

- **Syllabus coverage:** you choose which topics are in the active syllabus (**Syllabus topics** button). Coverage % = syllabus topics represented / syllabus topics. A colour heatmap shows marks per topic (darker = more marks, red = not covered). Topics that take too many marks, or are outside the syllabus, are flagged.
- **Difficulty:** marks and question counts for Easy / Medium / Hard, compared with your targets (default 30 / 50 / 20, +/- 10 points). Marks are the main measure; counts are shown separately. Change them with **Targets and thresholds**.
- **Bloom's taxonomy:** each question can have a Bloom level (Remember to Create), or stay *Unclassified*. A **Suggest level** button gives a rule-based hint from the first action word (for example "Explain" suggests Understand). It is only a hint and can be wrong; you decide. The Question Bank can be filtered by Bloom level.
- **Estimated time:** every question can carry your own minutes; if left blank, a rule of thumb is used (1.5 minutes per mark, x0.8 easy, x1.3 hard). The paper total is compared with the duration typed in the paper header ("3 Hours", "90 min", "2h 30m"). It is always labelled an **estimate**.
- **Duplicates and similar questions:** exact wording, very similar wording, and same-concept questions (same topic and shared tags) are listed as warnings; nothing is deleted. Mark a pair as *Duplicate*, *Related but distinct* or *Not related* (the last two silence the warning). The Question Bank has a **Find duplicates** button for the whole bank.
- **Compare two papers:** total marks, question count, section structure, topic-wise marks, difficulty, Bloom, estimated time and shared questions are compared with a tolerance. Matching totals alone never make two papers "equivalent", and the report says so.
- **Replacing a question:** the Replace button now has rules: same marks (on by default), same topic, same difficulty, same Bloom level, in **strict** mode (every ticked rule must hold) or **flexible** mode (other questions are shown, with the broken rule flagged). Questions already in the paper are never offered, the section is kept, and the analysis updates straight away. Replacements made from the Related panel follow the same rules.

## Sections, versions and usage (Phase 5)

- **Manage sections** (Paper Editor): a friendly window to **add** a section, **rename** it (edit the name and press Enter; naming it like another section merges them), **reorder** sections with the arrows, and **delete** one. Deleting a section that has questions asks whether to move them to another section or delete them. **Cancel** undoes everything done in the window. Empty sections are kept and saved, and you can drag questions onto their heading.
- **Equivalent versions:** on the Generate tab set *Versions* to 2-6 to build Paper A, B, C... from one blueprint. Every version has the same total marks and section structure; versions 2 onwards are the best of many random attempts at matching Paper A's topic-wise marks, difficulty mix, Bloom mix and estimated time. Questions are not shared between versions unless the bank is too small (you are told). A comparison report and warnings are shown, and you can save all versions as separate papers. Answer options are plain text in the question, so they are not shuffled.
- **Never Repeat:** tick *Never repeat* on the Generate tab and choose a number of days. Questions used in a paper marked as used within that time are left out. If that leaves too few questions you are told how many were excluded.
- **Mark as used:** usage is recorded only when you press **Mark as used** in the Paper Editor (the paper must be saved). Previewing, printing or saving a draft records nothing. **Unmark as used** (Saved Papers) removes the record. Each question's details show its usage history (count, last used, papers).
- **Version history:** every **Save paper** that changes the paper creates a numbered version with an automatic summary (for example "+1 question; 2 moved to another section; total marks 50 -> 52"). Open **Version history** from the editor or Saved Papers to compare two versions (or one against the latest) or **restore** one. Restoring creates a new version, and old versions are never changed. Deleting a paper deletes its versions.
- **Bank Health:** a score out of 100 made of six components with adjustable weights: topic coverage, questions per topic, difficulty balance, duplicate rate, Bloom distribution, and answers/tags completeness. Every component shows its points and how it was calculated, followed by recommendations such as "Add questions for topics with no coverage". The duplicate check runs in the background.
- **Backup and restore (Database tab):** **Back up now** saves a timestamped copy in the `backups` folder, **Back up to...** lets you choose where, and every backup is checked afterwards. **Restore from backup...** checks the file first (integrity, PaperWallah tables, not made by a newer version), shows what it contains, asks for confirmation, saves a safety copy of your current data, and only then replaces it. If a restore fails the safety copy is put back. When the database needs upgrading, an automatic copy is made first (you can switch this off). Backups use SQLite's own safe copy, so the live WAL files are never copied by hand.

## Print designs

The Print Preview tab shows exactly what will be printed. Choose the **Document**:

- **Question Paper:** centred college, title and subject; a ruled bar with *Time* and *Maximum Marks*; an optional Name / Roll No. line; a boxed instructions block; a shaded bar for each section with its marks (for example "5 x 3 = 15 marks"); numbered questions with the marks in a right-hand column; multiple-choice options laid out in two columns when they are short; code shown in a shaded monospace box; images below the question; and an end-of-paper line.
- **Answer Key:** a ruled table per section (Q.No., answer or marking points, marks) and the total.
- **Blueprint:** a summary table (total marks, questions, sections, syllabus coverage, estimated time) followed by tables for the section-wise structure (topics, difficulty, Bloom level, questions, marks each, totals), topic-wise distribution, difficulty distribution, Bloom levels (each with a share bar) and estimated time per section.

Options: text size (Small, Normal, Large), page border, a Name / Roll No. line, and a footer with the title and "Page x of y". Section headings are kept on the same page as their first question. To save a PDF, print to a PDF printer such as "Microsoft Print to PDF".

## Quick start guide

1. **Question Bank** – browse the starting questions, or press **Add question** to create your own.
2. **Manage topics** – add or remove topics if your syllabus differs.
3. **Generate** – choose a mode:
   - *By total marks*: set the total, tick the allowed marks, optionally pick topics, then **Generate paper**.
   - *By blueprint*: add one row per section, set the target total, then **Generate paper**.
4. **Paper Editor** – adjust the paper:
   - **Edit header** (college, exam title, subject, duration, instructions)
   - **Edit sections** (rename or merge)
   - **Drag** a question by its ≡ handle to reorder it (drop it on another section to move it there), plus **Edit**, **Replace**, **Related** and **Remove** on each question
   - **Add manual question**
   - **Save paper**
5. **Print Preview** – switch between Question Paper, Answer Key and Blueprint, then **Print**.

---

## Where your data is stored

PaperWallah uses a local **SQLite** database. There is no database server and no internet connection is needed.

| What | Where |
|---|---|
| Database | `PaperWallah.db` inside your user data folder (Windows `%APPDATA%\PaperWallah`, macOS `~/Library/Application Support/PaperWallah`, Linux `~/.local/share/PaperWallah`) |
| Images | `images/` next to the database |
| Migration report | `migration_report.txt` and the **Database** tab |
| Backups of old files | `legacy_backup_<time>/` next to the database |

**Upgrading from the CSV version:** on first start, PaperWallah looks for the old `PaperWallah/data` folder (`questions.csv`, `topics.txt`, `papers.dat`) in the folder you start it from, copies those files to a backup, imports everything into the database in one transaction and shows a report. The old files are never changed or deleted. Start the app from the same project folder you used before. Images you attached earlier keep their old paths, so leave the old `PaperWallah/images` folder where it was.

**CSV is now for exchange.** The **Database** tab can import questions from CSV (with a preview, validation and a choice to skip, update or import duplicates as new), export questions and topics, and make a safe backup copy of the database. Import files need the header columns `marks,difficulty,topic,question,answer`; `id` and `images` are optional.

## Project structure

```
PaperWallah/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/paperwallah/
    │   │   ├── Main.java                       JavaFX user interface
    │   │   ├── model/
    │   │   │   ├── Question.java               bank question
    │   │   │   ├── PaperQuestion.java          copy of a question inside a paper
    │   │   │   ├── Paper.java                  a generated or saved paper
    │   │   │   ├── Difficulty.java             EASY / MEDIUM / HARD
    │   │   │   └── Topics.java                 the 60 default topics
    │   │   ├── strategy/
    │   │   │   ├── PaperGenerationStrategy.java
    │   │   │   ├── MarksBasedStrategy.java     generate by total marks
    │   │   │   ├── BlueprintBasedStrategy.java generate by sections
    │   │   │   └── GenerationException.java
    │   │   └── service/
    │   │       ├── StorageService.java         CSV, topics, papers and image files
    │   │       └── QuestionEditService.java    correct / create new / paper-only edits
    │   └── resources/
    │       ├── style.css                       look and feel
    │       └── initial_questions.csv           starting question set
    └── test/java/com/paperwallah/
        └── PaperGeneratorTest.java             JUnit 5 tests
```

---

## Design notes

- **Strategy pattern** – `MarksBasedStrategy` and `BlueprintBasedStrategy` implement one `PaperGenerationStrategy` interface, so the UI can run either mode the same way.
- **Even distribution** – for a total such as 50 with marks 1, 3 and 5, the marks-based mode enumerates every exact combination of question counts, ranks them by how even the counts are (smallest max-minus-min, then fewest questions) and uses the best one the bank can supply. If none can be supplied, it reports exactly which counts are missing.
- **Snapshots** – a paper stores its own copy of every question (`PaperQuestion`). Editing or deleting a bank question later does not change papers that were already saved.
- **Separation of concerns** – all file reading and writing is in `StorageService`; the strategies and models have no UI or file code, which is what makes them testable.
- **Images** – only relative file paths are stored in the data, never the image bytes. A missing image shows a clear warning instead of crashing.

## Unit tests

`mvn test` runs `PaperGeneratorTest`, which covers:

- combinations always add up to the requested total
- generated papers have the correct total and no repeated questions
- no valid combination (for example 7 marks using only 4- and 6-mark questions)
- not enough questions in the bank
- blueprint total mismatch
- Phase 5: usage history and Never Repeat, version history and restore, section management, equivalent versions, bank health score, backup validation and restore
- paper intelligence: coverage, difficulty percentages, time estimate and duration parsing, duplicate detection and decisions, equivalence comparison, replacement constraints, Bloom hints, persistence of the new fields
- related questions: weighted scoring and explanations, configurable weights, duplicates, difficulty modes, feedback, TF-IDF cosine
- tagging: whole-word matching, phrases, prefix, priority and longest-phrase conflicts, question and answer both analysed, manual tags and exclusions surviving re-tagging, disabled rules, merge, starter rules
- "correct existing" keeps the question ID, while "create new" leaves the original unchanged
- a paper's copy stays unchanged when the bank question is edited later

---

## Troubleshooting

| Problem | Fix |
|---|---|
| "JavaFX runtime components are missing" | Start with `mvn javafx:run`, not the play button on `Main.java`. |
| Maven cannot download dependencies | Connect to the internet once so JavaFX and JUnit can download, then rerun. |
| Wrong Java version / "No SDK" | Install JDK 17 or newer and select it in *Project Structure*. |
| "Could not save questions.csv" | Close the file in Excel or any other program, then try again. |
| "Not enough questions" when generating | Add more questions of the marks you need, widen the topic selection, or change the allowed marks or blueprint. |
| Image shows "[image missing]" | The file was moved or deleted. Keep the `PaperWallah/images` folder with the data. |
| No printer available | Install a PDF printer (for example *Microsoft Print to PDF* on Windows) and print to it. |

## Known limitations

- Answers are text only; answer images are not supported.
- The Answer Key prints answer text only, without images.
- Papers are stored in Java's binary format, so they can only be read by this application.
- One user at a time: the CSV file is not locked against two copies of the app running together.
