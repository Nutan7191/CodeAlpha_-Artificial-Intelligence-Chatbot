import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * AIChatbot.java
 * A self-contained Java Swing chatbot that uses simple NLP + rule/FAQ matching.
 * No external libraries required.
 *
 * Features:
 * - GUI chat window (user + bot)
 * - Basic NLP: lowercasing, punctuation removal, stopword filtering, tokenization
 * - Hybrid matcher: keyword overlap (Jaccard) + fuzzy (Levenshtein) + simple rules
 * - Built‑in FAQ intents + ability to "train" new Q/A pairs at runtime
 * - Persist/Load custom Q/A to a local file (kb.txt) in the working directory
 */
public class AIChatbot extends JFrame {
    private static final String KB_FILE = "kb.txt"; // tab-separated: question\tanswer

    private final JTextArea chatArea = new JTextArea();
    private final JTextField inputField = new JTextField();
    private final JButton sendBtn = new JButton("Send");
    private final JButton trainBtn = new JButton("Train Q/A");
    private final JButton saveBtn = new JButton("Save KB");
    private final JButton loadBtn = new JButton("Load KB");

    private final KnowledgeBase kb = new KnowledgeBase();
    private final MatcherEngine matcher = new MatcherEngine();

    public AIChatbot() {
        super("AI Chatbot – Java + Simple NLP");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(720, 520);
        setLayout(new BorderLayout(12, 12));

        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(chatArea);
        add(scroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        bottom.add(inputField, BorderLayout.CENTER);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        btns.add(trainBtn);
        btns.add(loadBtn);
        btns.add(saveBtn);
        btns.add(sendBtn);
        bottom.add(btns, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        // Seed builtin FAQ
        kb.seedBuiltin();

        // Wire actions
        ActionListener sendAction = e -> {
            String userText = inputField.getText().trim();
            if (userText.isEmpty()) return;
            appendUser(userText);
            inputField.setText("");
            String response = respond(userText);
            appendBot(response);
        };
        sendBtn.addActionListener(sendAction);
        inputField.addActionListener(sendAction);

        trainBtn.addActionListener(e -> showTrainDialog());
        saveBtn.addActionListener(e -> saveKB());
        loadBtn.addActionListener(e -> loadKB());

        // Greeting
        appendBot("Hi! I’m your Java chatbot. Ask me anything or click ‘Train Q/A’ to teach me new answers.");
    }

    private void appendUser(String text) {
        chatArea.append("\nYou: " + text + "\n");
    }

    private void appendBot(String text) {
        chatArea.append("Bot: " + text + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    private String respond(String userText) {
        // Quick rule examples (showing how to mix with matching)
        String rule = quickRules(userText);
        if (rule != null) return rule;

        // Try KB matching
        KnowledgeBase.Entry best = matcher.findBest(userText, kb.entries);
        if (best != null) return best.answer;

        // Fallback
        return "I’m not sure yet. You can teach me: click ‘Train Q/A’ and add an answer for that question.";
    }

    private String quickRules(String userText) {
        String t = userText.toLowerCase(Locale.ROOT).trim();
        if (t.matches("hi|hello|hey|hii|hiii|hola|namaste|namaskar")) {
            return "Hello! How can I help you today?";
        }
        if (t.contains("time") || t.contains("date")) {
            LocalDateTime now = LocalDateTime.now();
            String stamp = now.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm"));
            return "It’s " + stamp + ".";
        }
        if (t.contains("your name") || t.equals("who are you") || t.contains("who r u")) {
            return "I’m a Java chatbot built with simple NLP and a trainable FAQ.";
        }
        return null;
    }

    private void showTrainDialog() {
        JTextField qField = new JTextField();
        JTextArea aArea = new JTextArea(5, 30);
        aArea.setLineWrap(true);
        aArea.setWrapStyleWord(true);

        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel north = new JPanel(new GridLayout(0,1,6,6));
        north.add(new JLabel("Question (what users may ask):"));
        north.add(qField);
        panel.add(north, BorderLayout.NORTH);
        panel.add(new JScrollPane(aArea), BorderLayout.CENTER);
        panel.setPreferredSize(new Dimension(480, 260));

        int res = JOptionPane.showConfirmDialog(this, panel, "Train New Q/A", JOptionPane.OK_CANCEL_OPTION);
        if (res == JOptionPane.OK_OPTION) {
            String q = qField.getText().trim();
            String a = aArea.getText().trim();
            if (q.isEmpty() || a.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please fill both question and answer.");
                return;
            }
            kb.add(q, a);
            appendBot("Learned a new answer for: ‘" + q + "’. Thanks!");
        }
    }

    private void saveKB() {
        try (PrintWriter pw = new PrintWriter(new FileWriter(KB_FILE, false))) {
            for (KnowledgeBase.Entry e : kb.entries) {
                if (e.builtin) continue; // don’t persist built-ins to keep file clean
                pw.println(e.question.replace("\t", " ") + "\t" + e.answer.replace("\t", " "));
            }
            appendBot("Saved custom knowledge to " + KB_FILE + ".");
        } catch (IOException ex) {
            appendBot("Couldn’t save KB: " + ex.getMessage());
        }
    }

    private void loadKB() {
        if (!Files.exists(Paths.get(KB_FILE))) {
            appendBot("No kb.txt file found yet. Try ‘Save KB’ after training something.");
            return;
        }
        int count = 0;
        try (BufferedReader br = new BufferedReader(new FileReader(KB_FILE))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split("\t", 2);
                if (parts.length == 2) {
                    kb.addCustom(parts[0], parts[1]);
                    count++;
                }
            }
            appendBot("Loaded " + count + " trained Q/A from " + KB_FILE + ".");
        } catch (IOException ex) {
            appendBot("Couldn’t load KB: " + ex.getMessage());
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new AIChatbot().setVisible(true));
    }

    /* ===================== Helper Classes ===================== */

    static class KnowledgeBase {
        static class Entry {
            final String question;
            final String answer;
            final boolean builtin;
            Entry(String q, String a, boolean builtin) { this.question = q; this.answer = a; this.builtin = builtin; }
        }
        final java.util.List<Entry> entries = new ArrayList<>();

        void seedBuiltin() {
            addBuiltin("what is ai", "Artificial Intelligence (AI) is about making machines perform tasks that typically require human intelligence.");
            addBuiltin("what is machine learning", "Machine Learning is a subset of AI that learns patterns from data to make predictions or decisions.");
            addBuiltin("what is nlp", "Natural Language Processing helps computers understand and generate human language.");
            addBuiltin("how to train you", "Click ‘Train Q/A’, add a common question and the answer you want me to give.");
            addBuiltin("who created you", "I was created in Java as a demo project using Swing and simple NLP.");
            addBuiltin("thanks", "You’re welcome! Happy to help.");
            addBuiltin("bye", "Goodbye! Have a great day.");
            // Add a few educational FAQs
            addBuiltin("what is oops", "OOPs (Object-Oriented Programming) organizes code into objects: encapsulation, inheritance, polymorphism, abstraction.");
            addBuiltin("what is dbms", "DBMS is software for creating and managing databases; examples: MySQL, PostgreSQL.");
        }

        void add(String q, String a) { entries.add(new Entry(q, a, false)); }
        void addCustom(String q, String a) { entries.add(new Entry(q, a, false)); }
        private void addBuiltin(String q, String a) { entries.add(new Entry(q, a, true)); }
    }

    static class MatcherEngine {
        private static final Set<String> STOP = new HashSet<>(Arrays.asList(
                "a","an","the","is","am","are","was","were","be","been","to","of","in","on","for","and","or","but","with","what","which","who","whom","how","do","does","did","you","your","me"));

        KnowledgeBase.Entry findBest(String userText, java.util.List<KnowledgeBase.Entry> entries) {
            String cleaned = normalize(userText);
            Set<String> utoks = tokens(cleaned);
            KnowledgeBase.Entry best = null;
            double bestScore = 0.0;

            for (KnowledgeBase.Entry e : entries) {
                String qnorm = normalize(e.question);
                Set<String> qtoks = tokens(qnorm);
                double j = jaccard(utoks, qtoks);
                double f = fuzzy(cleaned, qnorm);
                double score = 0.7 * j + 0.3 * f; // blend lexical + fuzzy
                if (score > bestScore) { bestScore = score; best = e; }
            }

            // Threshold to avoid bad matches
            return (bestScore >= 0.15) ? best : null;
        }

        private static String normalize(String s) {
            String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\s]", " ").replaceAll("\s+", " ").trim();
            return t;
        }
        private static Set<String> tokens(String s) {
            Set<String> out = new HashSet<>();
            if (s.isEmpty()) return out;
            for (String w : s.split(" ")) {
                if (w.isEmpty() || STOP.contains(w)) continue;
                out.add(w);
            }
            return out;
        }
        private static double jaccard(Set<String> a, Set<String> b) {
            if (a.isEmpty() && b.isEmpty()) return 0.0;
            Set<String> inter = new HashSet<>(a); inter.retainAll(b);
            Set<String> union = new HashSet<>(a); union.addAll(b);
            return union.isEmpty() ? 0.0 : (double) inter.size() / union.size();
            }
        private static double fuzzy(String a, String b) { // normalized similarity in [0,1]
            int d = levenshtein(a, b);
            int max = Math.max(a.length(), b.length());
            if (max == 0) return 1.0;
            return 1.0 - ((double) d / max);
        }
        private static int levenshtein(String s1, String s2) {
            int m = s1.length(), n = s2.length();
            int[][] dp = new int[m+1][n+1];
            for (int i=0;i<=m;i++) dp[i][0]=i;
            for (int j=0;j<=n;j++) dp[0][j]=j;
            for (int i=1;i<=m;i++) {
                for (int j=1;j<=n;j++) {
                    int cost = (s1.charAt(i-1)==s2.charAt(j-1)) ? 0 : 1;
                    dp[i][j] = Math.min(Math.min(dp[i-1][j]+1, dp[i][j-1]+1), dp[i-1][j-1]+cost);
                }
            }
            return dp[m][n];
        }
    }
}
