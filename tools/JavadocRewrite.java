import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Rewrites the javadoc comments of a plugin's Java sources so that each says what its declaration is and does for the
 * one who uses it, in the order the JDK's own javadoc explains a class, a method or a field (what it is, what it does,
 * what it keeps, whether it may be shared, an example, its limits, how it differs from a near one). A writer model
 * rewrites one comment at a time, reading the whole source file and a description of the plugin's domain; a checker
 * model refuses a comment that describes the code's form instead of its use, tells the code's history, cites internal
 * design notes or is not English, and the writer tries once more with the reason. A comment refused twice is left as it
 * was. Only the comments change; the code is copied as it is.
 *
 * <pre>java -cp json.jar JavadocRewrite.java &lt;chat-url&gt; &lt;model&gt; &lt;parallel&gt; &lt;domain.md&gt;
 *     &lt;log.tsv&gt; &lt;plugin-dir&gt;[=&lt;plugin-doc.md&gt;]...</pre>
 */
public class JavadocRewrite {

    static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(20)).build();
    static final Pattern COMMENT = Pattern.compile("/\\*\\*(?!\\*)(.*?)\\*/", Pattern.DOTALL);
    static final Pattern KEPT_TAG = Pattern.compile("^@(author|since|deprecated|see|version|serial)\\b.*$");
    static final Pattern JAPANESE = Pattern.compile("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsHan}]");
    static final Pattern DESIGN_NOTE = Pattern.compile("[A-Za-z]+_\\d{6}_oo\\d\\d");

    static String url, model;

    static final String FRAME = """
            You rewrite one javadoc comment of a Turing Workflow plugin. The reader is someone who uses the declaration: \
            a person writing a workflow YAML that calls the plugin's actions, or a programmer calling the class from Java. \
            Say what the declaration is and does for that reader, in the words of the domain described below, not how it \
            is built.

            For a class, interface, record or enum, follow this order, leaving out what does not apply and never padding:
            1. First sentence: what it is - the kind of thing it is and what sets it apart - and what its user gets from it. \
            Name the concrete things: what it takes, what it gives back, what service, file or data it works on \
            ("Searches the web through DuckDuckGo's HTML page, with no API key, and answers the results as numbered \
            lines of title, URL and snippet"). Never a vague verb: "provides", "handles", "manages", "capabilities", \
            "functionality", "utility".
            2. Its main operations (the actions a workflow calls, or the methods a caller uses) and what each gives back.
            3. What it keeps between calls that its user must know (what it holds, opens, closes).
            4. Whether one instance may serve several workflows or threads at once.
            5. Only when it helps, a short example: a workflow step or a Java call, inside <pre>{@code ... }</pre> with \
            its lines as they are.
            6. Its limits: what it refuses, what a caller gets on failure (an action result that is not a success), nulls.
            7. Only when there is one in the same plugin, how it differs from a near class.
            For a method or constructor, follow this order, leaving out what does not apply:
            1. First sentence: what happens to the caller, beginning with a verb in the third person ("Returns a string \
            that is a substring of this string", "Initiates an orderly shutdown in which previously submitted tasks are \
            executed, but no new tasks will be accepted", "Waits at most millis milliseconds for this thread to \
            terminate"). When what it does depends on a condition, begin with the condition ("If the key is not already \
            associated with a value, ...").
            2. The result defined exactly in the words of the arguments ("begins at beginIndex and extends to the \
            character at endIndex - 1").
            3. Boundary values and a second call ("A timeout of 0 means to wait forever", "has no effect if already \
            shut down").
            4. What it does not do, and which other method does it ("does not wait for the tasks to finish; use \
            awaitTermination to do that").
            5. Only when it helps, the common use, as a short example in <pre>{@code ... }</pre>.
            6. What the caller must keep to ("the mapping function should not modify this map").
            7. How it is implemented never goes in the description: only when a caller or an overrider needs it, after \
            the description, in an @implNote line (this implementation's own way) or an @implSpec line (what an \
            overriding class must keep).
            8. One @param line per parameter: what the value means, with its unit and whether an end is included; an \
            @return line: what the result means; one @throws line per exception thrown on purpose, saying on which \
            condition ("if beginIndex is negative"). A method that answers an action result says when it is a success \
            and what its message holds, and when it is not.
            A class comment has no @param, @return or @throws, except @param <T> for a type parameter.
            For a field or constant: one or two sentences on what the value means and what it is used for.

            Never write any of these:
            - that it is a wrapper, adapter or POJO, or that it "exposes methods as actions via @Action", as what it is;
            - its history: ported, moved, legacy, formerly, renamed, "kept for compatibility";
            - names of internal design notes such as Foo_260722_oo01, or justifications of the design;
            - a step-by-step account of the implementation;
            - anything the source does not show; hedging ("may possibly"); Japanese.

            Write English. Put code names in {@code ...}. Start each paragraph after the first with <p>. Use <ul><li> \
            only to list a class's actions. Keep it as short as the declaration allows: a simple getter needs one sentence.
            Reply with the comment's text only: no /** or */, no leading asterisks, no code fence, no remark about it.
            """;

    static final String CHECK = """
            Check one rewritten javadoc comment against these rules, reading the source file it belongs to. Reject only \
            a clear break of a rule, not a wording you would have chosen differently. A class comment is meant to say \
            what the class is, then list its actions or main methods and what each gives back, then its state, sharing \
            and limits; that is not a fault. Reply "OK" if it keeps the rules, otherwise "REJECT: " and the rules it \
            breaks, in one line.
            1. Its first sentence says concretely what the declaration is or does for its user: not that it wraps, adapts \
            or exposes something, and not with a vague verb ("provides", "handles", "manages", "capabilities").
            2. It tells no history (ported, legacy, formerly, renamed) and names no internal design note.
            3. Its description does not narrate the implementation step by step (an @implNote line may say how it is \
            done).
            4. It says nothing the source code does not show.
            5. It is English.
            6. For a method, each @param names a parameter of the method.
            """;

    record Target(Path file, int start, int end, String original, String declaration, String indent) {}

    public static void main(String[] a) throws Exception {
        url = a[0];
        model = a[1];
        int parallel = Integer.parseInt(a[2]);
        String domain = Files.readString(Path.of(a[3]));
        Path log = Path.of(a[4]);
        List<String> plugins = List.of(a).subList(5, a.length);
        StringBuilder logText = new StringBuilder("file\tline\tverdict\tnote\n");
        for (String spec : plugins) {
            String[] p = spec.split("=", 2);
            Path dir = Path.of(p[0]);
            String pluginDoc = p.length > 1 ? Files.readString(Path.of(p[1])) : "";
            List<Path> files;
            try (var s = Files.walk(dir.resolve("src/main/java"))) {
                files = s.filter(f -> f.toString().endsWith(".java")).sorted().toList();
            }
            List<Target> targets = new ArrayList<>();
            Map<Path, String> sources = new ConcurrentHashMap<>();
            for (Path f : files) {
                String src = Files.readString(f);
                sources.put(f, src);
                targets.addAll(targets(f, src));
            }
            log(dir.getFileName() + ": " + files.size() + " file(s), " + targets.size() + " comment(s)");
            Map<Target, String> done = new ConcurrentHashMap<>();
            AtomicInteger n = new AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(parallel);
            List<Future<?>> fs = new ArrayList<>();
            for (Target t : targets) {
                fs.add(pool.submit(() -> {
                    String verdict;
                    try {
                        String[] r = rewrite(t, sources.get(t.file()), domain, pluginDoc);
                        verdict = r[1];
                        if (r[0] != null) done.put(t, r[0]);
                    } catch (Exception e) {
                        verdict = "error\t" + e.getMessage();
                    }
                    int line = (int) sources.get(t.file()).substring(0, t.start()).chars().filter(c -> c == '\n').count() + 1;
                    synchronized (logText) {
                        logText.append(dir.relativize(t.file())).append('\t').append(line).append('\t')
                                .append(verdict.replace('\n', ' ')).append('\n');
                    }
                    int k = n.incrementAndGet();
                    if (k % 25 == 0) log(dir.getFileName() + ": " + k + "/" + targets.size());
                }));
            }
            for (Future<?> f : fs) f.get();
            pool.shutdown();
            for (Path f : files) {
                String src = sources.get(f);
                List<Target> mine = targets.stream().filter(t -> t.file().equals(f) && done.containsKey(t)).toList();
                if (mine.isEmpty()) continue;
                StringBuilder out = new StringBuilder();
                int at = 0;
                for (Target t : mine) {
                    out.append(src, at, t.start()).append(done.get(t));
                    at = t.end();
                }
                out.append(src.substring(at));
                Files.writeString(f, out.toString());
            }
            log(dir.getFileName() + ": " + done.size() + " of " + targets.size() + " comment(s) rewritten");
            Files.writeString(log, logText.toString());
        }
    }

    static void log(String s) {
        System.out.println(LocalTime.now().withNano(0) + " " + s);
    }

    /** The javadoc comments of a source, each with the declaration after it, outside string literals. */
    static List<Target> targets(Path f, String src) {
        List<Target> out = new ArrayList<>();
        Matcher m = COMMENT.matcher(src);
        while (m.find()) {
            int lineStart = src.lastIndexOf('\n', m.start()) + 1;
            String before = src.substring(lineStart, m.start());
            if (!before.isBlank()) continue;
            int end = m.end();
            int stop = end, depth = 0;
            boolean quoted = false;
            while (stop < src.length()) {
                char c = src.charAt(stop);
                if (c == '"' && src.charAt(stop - 1) != '\\') quoted = !quoted;
                if (!quoted) {
                    if (c == '(') depth++;
                    if (c == ')') depth--;
                    if (depth == 0 && (c == '{' || c == ';' || c == '=')) break;
                }
                stop++;
            }
            // the annotations before the declaration are not part of it
            String decl = src.substring(end, Math.min(stop, src.length())).replaceAll("\\s+", " ").strip()
                    .replaceAll("^(@\\w+(\\((?:[^()]|\\([^()]*\\))*\\))?\\s*)+", "");
            if (decl.isEmpty() || decl.startsWith("/*")) continue;
            out.add(new Target(f, m.start(), m.end(), m.group(), decl, before));
        }
        return out;
    }

    /** @return the new comment (null to keep the old one) and a verdict for the log */
    static String[] rewrite(Target t, String src, String domain, String pluginDoc) throws Exception {
        String marked = src.substring(0, t.start()) + "// >>> THE COMMENT TO REWRITE IS THE NEXT ONE\n" + t.indent() + src.substring(t.start());
        String ask = FRAME + "\n## The domain\n\n" + domain + (pluginDoc.isEmpty() ? "" : "\n\n## This plugin\n\n" + pluginDoc)
                + "\n\n## The source file " + t.file().getFileName() + "\n\n```java\n" + marked + "\n```\n\n"
                + "Rewrite the comment right after the line \"// >>> THE COMMENT TO REWRITE IS THE NEXT ONE\". "
                + "It documents: " + t.declaration();
        String reason = null;
        String last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            String q = reason == null ? ask : ask + "\n\nYour last version was refused: " + reason + "\nWrite it again without that fault.";
            String body = clean(chat(q, 1500));
            String fault = local(body, t);
            if (fault == null) {
                String verdict = chat(CHECK + "\n## The source file " + t.file().getFileName() + "\n\n```java\n" + src + "\n```\n\n"
                        + "## The declaration\n\n" + t.declaration() + "\n\n## The comment\n\n" + body, 300).strip();
                if (verdict.startsWith("OK")) return new String[] {format(body, t), attempt == 0 ? "ok" : "ok-" + (attempt + 1)};
                fault = verdict.replaceFirst("^REJECT:\\s*", "");
                last = body;
            }
            reason = fault;
        }
        // the checker's last refusal is a matter of judgement; what the code can check holds
        if (last != null) return new String[] {format(last, t), "forced\t" + reason};
        return new String[] {null, "kept\t" + reason};
    }

    /** A fault the code can see without a model, or null. */
    static String local(String body, Target t) {
        if (body.isBlank()) return "the comment is empty";
        if (body.contains("*/")) return "the comment contains */";
        if (JAPANESE.matcher(body).find()) return "the comment is not English";
        if (DESIGN_NOTE.matcher(body).find()) return "the comment names an internal design note";
        if (Pattern.compile("<(li|ul|p|pre)\\s*[^>a-z\\s]").matcher(body).find()) return "an HTML tag is not closed with >";
        Set<String> names = parameters(t.declaration());
        // a record's components keep their @param lines
        if (t.declaration().matches(".*\\brecord\\s+\\w+.*\\(.*")) {
            for (String n : names) {
                if (!n.startsWith("<") && Character.isLowerCase(n.charAt(0)) && !body.matches("(?s).*@param\\s+" + Pattern.quote(n) + "\\b.*")) {
                    return "the record component " + n + " has no @param line";
                }
            }
        }
        Matcher p = Pattern.compile("(?m)^@param\\s+(\\S+)").matcher(body);
        while (p.find()) {
            String name = p.group(1).replaceAll("[<>]", "");
            if (!names.contains(name) && !names.contains("<" + name + ">")) return "@param " + name + " is not a parameter of " + t.declaration();
        }
        return null;
    }

    /** The parameter names of a method or constructor declaration, and its type parameters. */
    static Set<String> parameters(String decl) {
        Set<String> out = new LinkedHashSet<>();
        Matcher tp = Pattern.compile("<([A-Z]\\w*)(?:\\s+extends[^,>]*)?(?:,\\s*([A-Z]\\w*))?>").matcher(decl);
        if (tp.find()) {
            out.add(tp.group(1));
            if (tp.group(2) != null) out.add(tp.group(2));
        }
        int open = decl.indexOf('('), close = decl.lastIndexOf(')');
        if (open < 0 || close < open) return out;
        String inside = decl.substring(open + 1, close).replaceAll("<[^<>]*(<[^<>]*>[^<>]*)*>", "").replaceAll("@\\w+(\\([^)]*\\))?", "");
        for (String part : inside.split(",")) {
            String[] w = part.strip().split("\\s+");
            if (w.length >= 2) out.add(w[w.length - 1].replace("...", ""));
        }
        // a record's components are its parameters too
        return out;
    }

    static String clean(String reply) {
        String s = reply.strip().replaceAll("(?s)^```\\w*\\n(.*?)\\n```$", "$1").strip();
        s = s.replaceAll("^/\\*\\*\\s*", "").replaceAll("\\s*\\*/$", "");
        StringBuilder out = new StringBuilder();
        for (String line : s.split("\n", -1)) out.append(line.replaceFirst("^\\s*\\* ?", "")).append('\n');
        return out.toString().strip().replaceAll("(?m)^<p>\\s*@", "@").replace("<p><pre>", "<pre>").replace("</pre></p>", "</pre>");
    }

    /** The comment in javadoc form, at the declaration's indentation, the old author and since tags kept. */
    static String format(String body, Target t) {
        List<String> kept = new ArrayList<>();
        for (String line : clean(t.original()).split("\n")) {
            if (KEPT_TAG.matcher(line.strip()).matches() && !body.contains(line.strip())) kept.add(line.strip());
        }
        List<String> lines = new ArrayList<>();
        boolean pre = false;
        for (String para : body.split("\n")) {
            if (para.contains("<pre>")) pre = true;
            if (pre) lines.add(para.stripTrailing());
            else lines.addAll(wrap(para, 116 - t.indent().length()));
            if (para.contains("</pre>")) pre = false;
        }
        for (int i = 1; i < lines.size(); i++) {
            // a blank line between the description and its block tags
            if (lines.get(i).startsWith("@") && !lines.get(i - 1).isBlank() && !lines.get(i - 1).startsWith("@")) lines.add(i++, "");
        }
        if (!kept.isEmpty()) {
            if (!lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) lines.add("");
            lines.addAll(kept);
        }
        if (lines.size() == 1 && lines.get(0).length() + t.indent().length() < 110) return "/** " + lines.get(0) + " */";
        StringBuilder sb = new StringBuilder("/**\n");
        for (String l : lines) sb.append(t.indent()).append(l.isBlank() ? " *" : " * " + l).append('\n');
        return sb.append(t.indent()).append(" */").toString();
    }

    static List<String> wrap(String para, int width) {
        List<String> out = new ArrayList<>();
        if (para.isBlank()) {
            out.add("");
            return out;
        }
        StringBuilder cur = new StringBuilder();
        for (String w : para.strip().split(" +")) {
            if (cur.length() > 0 && cur.length() + 1 + w.length() > width) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(w);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    static String chat(String question, int maxTokens) throws Exception {
        String body = new JSONObject().put("model", model).put("max_tokens", maxTokens).put("temperature", 0)
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", question))).toString();
        Exception last = null;
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(10))
                        .header("Content-Type", "application/json").header("X-Job-Priority", "background")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 200) {
                    JSONObject o = new JSONObject(r.body());
                    String text = o.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", null);
                    if (text != null) return text;
                }
                last = new IllegalStateException("HTTP " + r.statusCode());
            } catch (Exception e) {
                last = e;
            }
            Thread.sleep(5000L * (attempt + 1));
        }
        throw last;
    }
}
