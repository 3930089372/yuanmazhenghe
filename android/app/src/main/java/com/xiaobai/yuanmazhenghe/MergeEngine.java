package com.xiaobai.yuanmazhenghe;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 源码整合引擎：读取 zip 包或文件夹目录，生成 AI 易读的单个 Markdown。
 * 纯 Java 实现，不依赖 Android API，可在 JVM 上直接测试。
 * zip 与文件夹共用同一套分类/写出逻辑（排除目录、二进制判定、
 * UTF-8/GBK 解码、代码围栏加长、单文件上限）。
 */
public class MergeEngine {

    public interface Progress {
        void onProgress(int percent, String message);
    }

    public static class Options {
        public boolean excludeDirs = true;
        public boolean includeSkipped = true;
        public long maxFileBytes = 1024L * 1024L;
    }

    public static class Result {
        public String outputPath;
        /** 源名称（zip 文件名或文件夹名）；zipName 为旧字段兼容别名。 */
        public String sourceName;
        public String zipName;
        /** "zip" 或 "folder"。 */
        public String sourceType;
        public int total;
        public int textCount;
        public int skippedCount;
    }

    private static class EntryInfo {
        String path;          // 相对路径，/ 分隔
        long size = -1;
        ZipEntry entry;       // zip 源
        File file;            // 文件夹源
        String status;        // 已整合 / 跳过原因
        String presetStatus;  // 扫描阶段已确定的跳过原因（排除目录/符号链接/不可读等）
        boolean dirPlaceholder; // 目录占位条目（未展开的目录），清单里以 / 结尾显示
        boolean included;
        String language;
    }

    private interface ContentReader {
        /** 读取条目内容，超过 cap 返回 null。 */
        byte[] read(EntryInfo info, long cap) throws IOException;
    }

    private static final int MAX_DEPTH = 64;

    private static final Set<String> EXCLUDE_DIRS = new HashSet<>(Arrays.asList(
            ".git", ".svn", ".hg", "node_modules", "build", ".gradle",
            "__pycache__", ".idea", ".vscode", "dist", "target",
            ".next", ".nuxt", ".cache", "Pods", ".dart_tool", "obj", "bin"
    ));

    private static final Set<String> BINARY_EXTS = new HashSet<>(Arrays.asList(
            "png", "jpg", "jpeg", "gif", "bmp", "webp", "ico", "icns", "svgz",
            "mp3", "wav", "ogg", "flac", "aac", "m4a", "mp4", "mov", "avi", "mkv", "webm",
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "jar", "war", "ear",
            "apk", "aab", "ipa", "dex", "class", "so", "dll", "dylib", "exe", "bin", "o", "a", "obj",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "ttf", "otf", "woff", "woff2", "eot",
            "db", "sqlite", "sqlite3", "dat", "pyc", "pyo", "wasm",
            "keystore", "jks", "p12", "pfx", "der", "cer"
    ));

    private static final Map<String, String> LANG = new HashMap<>();
    static {
        String[][] pairs = {
                {"java", "java"}, {"kt", "kotlin"}, {"kts", "kotlin"}, {"scala", "scala"},
                {"js", "javascript"}, {"mjs", "javascript"}, {"cjs", "javascript"},
                {"ts", "typescript"}, {"tsx", "tsx"}, {"jsx", "jsx"}, {"vue", "vue"},
                {"py", "python"}, {"rb", "ruby"}, {"php", "php"}, {"go", "go"},
                {"rs", "rust"}, {"c", "c"}, {"h", "c"}, {"cpp", "cpp"}, {"cc", "cpp"},
                {"cxx", "cpp"}, {"hpp", "cpp"}, {"cs", "csharp"}, {"swift", "swift"},
                {"m", "objectivec"}, {"mm", "objectivec"}, {"dart", "dart"},
                {"html", "html"}, {"htm", "html"}, {"xml", "xml"}, {"css", "css"},
                {"scss", "scss"}, {"sass", "sass"}, {"less", "less"},
                {"json", "json"}, {"json5", "json"}, {"yml", "yaml"}, {"yaml", "yaml"},
                {"toml", "toml"}, {"ini", "ini"}, {"cfg", "ini"}, {"conf", "ini"},
                {"properties", "properties"}, {"gradle", "groovy"}, {"groovy", "groovy"},
                {"sh", "bash"}, {"bash", "bash"}, {"zsh", "bash"}, {"bat", "batch"},
                {"cmd", "batch"}, {"ps1", "powershell"}, {"sql", "sql"},
                {"md", "markdown"}, {"markdown", "markdown"}, {"txt", "text"},
                {"lua", "lua"}, {"pl", "perl"}, {"r", "r"}, {"jl", "julia"},
                {"ex", "elixir"}, {"erl", "erlang"}, {"hs", "haskell"},
                {"dockerfile", "dockerfile"}, {"cmake", "cmake"}, {"mk", "makefile"},
                {"gitignore", "text"}, {"env", "bash"}, {"svg", "xml"}
        };
        for (String[] p : pairs) LANG.put(p[0], p[1]);
    }

    private static String extOf(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return name.toLowerCase(Locale.ROOT); // 如 Dockerfile / Makefile
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean inExcludedDir(String path) {
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            if (EXCLUDE_DIRS.contains(parts[i])) return true;
        }
        return false;
    }

    public static String formatSize(long n) {
        if (n < 0) return "未知";
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", n / 1024.0);
        return String.format(Locale.ROOT, "%.2f MB", n / 1024.0 / 1024.0);
    }

    /** 打开 zip：优先 UTF-8 文件名，出现乱码替换符时回退 GBK（中文 Windows 打包常见）。 */
    private static ZipFile openZip(File file) throws IOException {
        ZipFile zf = new ZipFile(file, StandardCharsets.UTF_8);
        Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
            if (en.nextElement().getName().indexOf('\uFFFD') >= 0) {
                zf.close();
                return new ZipFile(file, Charset.forName("GBK"));
            }
        }
        return zf;
    }

    private static byte[] readStream(InputStream in, long cap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > cap) return null; // 超过上限
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** 文本判定：含 NUL 或控制字符比例过高视为二进制。 */
    private static boolean looksBinary(byte[] data) {
        int check = Math.min(data.length, 8192);
        int control = 0;
        for (int i = 0; i < check; i++) {
            int b = data[i] & 0xFF;
            if (b == 0) return true;
            if (b < 0x09 || (b > 0x0D && b < 0x20)) control++;
        }
        return check > 0 && control * 100 / check > 5;
    }

    /** UTF-8 严格解码，失败回退 GBK，再失败用替换字符兜底。 */
    private static String decodeText(byte[] data) {
        // 去掉 UTF-8 BOM
        int offset = 0;
        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        ByteBuffer buf = ByteBuffer.wrap(data, offset, data.length - offset);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(buf).toString();
        } catch (CharacterCodingException e) {
            try {
                return Charset.forName("GBK").newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(data, offset, data.length - offset)).toString();
            } catch (CharacterCodingException e2) {
                return new String(data, offset, data.length - offset, StandardCharsets.UTF_8);
            }
        }
    }

    /** 代码围栏长度：比源码中最长的反引号串再长 1，至少 3。 */
    private static String fenceFor(String content) {
        int max = 0, cur = 0;
        for (int i = 0; i < content.length(); i++) {
            if (content.charAt(i) == '`') {
                cur++;
                if (cur > max) max = cur;
            } else {
                cur = 0;
            }
        }
        int len = Math.max(3, max + 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) sb.append('`');
        return sb.toString();
    }

    private static class Node {
        Map<String, Node> dirs = new TreeMap<>();
        List<String> files = new ArrayList<>();
    }

    private static void buildTree(Node root, List<EntryInfo> infos) {
        for (EntryInfo info : infos) {
            String[] parts = info.path.split("/");
            Node cur = root;
            int dirParts = info.dirPlaceholder ? parts.length : parts.length - 1;
            for (int i = 0; i < dirParts; i++) {
                cur = cur.dirs.computeIfAbsent(parts[i], k -> new Node());
            }
            if (!info.dirPlaceholder) {
                cur.files.add(parts[parts.length - 1]);
            }
        }
    }

    private static void writeTree(BufferedWriter w, Node node, String prefix) throws IOException {
        List<String> dirNames = new ArrayList<>(node.dirs.keySet());
        List<String> files = new ArrayList<>(node.files);
        files.sort(String.CASE_INSENSITIVE_ORDER);
        int total = dirNames.size() + files.size();
        int idx = 0;
        for (String d : dirNames) {
            idx++;
            boolean last = idx == total;
            w.write(prefix + (last ? "└── " : "├── ") + d + "/\n");
            writeTree(w, node.dirs.get(d), prefix + (last ? "    " : "│   "));
        }
        for (String f : files) {
            idx++;
            boolean last = idx == total;
            w.write(prefix + (last ? "└── " : "├── ") + f + "\n");
        }
    }

    private static String baseNameNoExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String sanitizeBase(String base) {
        String s = base.replaceAll("[/\\\\:*?\"<>|]", "_").trim();
        return s.isEmpty() ? "源码" : s;
    }

    private static File uniqueOutput(File outDir, String base) {
        File f = new File(outDir, base + "_整合.md");
        int i = 2;
        while (f.exists()) {
            f = new File(outDir, base + "_整合(" + i + ").md");
            i++;
        }
        return f;
    }

    private static EntryInfo dirPlaceholder(String rel, String reason) {
        EntryInfo info = new EntryInfo();
        info.path = rel;
        info.size = -1;
        info.dirPlaceholder = true;
        info.presetStatus = reason;
        return info;
    }

    /** 判断 child 本身是否为符号链接（父目录路径含链接时不误判）。 */
    private static boolean isSymlink(File parent, File child) {
        try {
            String expected = new File(parent.getCanonicalPath(), child.getName()).getPath();
            return !expected.equals(child.getCanonicalPath());
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 递归扫描文件夹。排除目录不展开（只记一条占位）、符号链接目录不跟随、
     * 已访问的真实目录不重复进入（防循环）、不可读目录记占位跳过不崩溃、
     * 输出目录本身不扫（源是输出目录的父级时避免把成品扫进来）。
     */
    private void scanFolder(File dir, String rel, int depth, File outDirCanonical,
                            Options opt, Progress progress,
                            List<EntryInfo> infos, Set<String> visitedDirs) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) {
            if (rel.isEmpty()) {
                throw new IOException("文件夹无法读取（无权限或不存在）：" + dir.getAbsolutePath());
            }
            infos.add(dirPlaceholder(rel, "跳过（目录无法读取/无权限）"));
            return;
        }
        Arrays.sort(children, Comparator.comparing(
                (File f) -> f.getName().toLowerCase(Locale.ROOT)));
        for (File child : children) {
            String name = child.getName();
            String childRel = rel.isEmpty() ? name : rel + "/" + name;
            if (child.isDirectory()) {
                if (opt.excludeDirs && EXCLUDE_DIRS.contains(name)) {
                    infos.add(dirPlaceholder(childRel, "跳过（排除目录，未展开）"));
                    continue;
                }
                if (isSymlink(dir, child)) {
                    infos.add(dirPlaceholder(childRel, "跳过（符号链接目录，未跟随）"));
                    continue;
                }
                if (depth >= MAX_DEPTH) {
                    infos.add(dirPlaceholder(childRel, "跳过（目录层级过深）"));
                    continue;
                }
                String canonical;
                try {
                    canonical = child.getCanonicalPath();
                } catch (IOException e) {
                    infos.add(dirPlaceholder(childRel, "跳过（目录无法读取/无权限）"));
                    continue;
                }
                if (outDirCanonical != null && canonical.equals(outDirCanonical.getPath())) {
                    infos.add(dirPlaceholder(childRel, "跳过（输出目录）"));
                    continue;
                }
                if (!visitedDirs.add(canonical)) {
                    infos.add(dirPlaceholder(childRel, "跳过（目录循环，已访问）"));
                    continue;
                }
                scanFolder(child, childRel, depth + 1, outDirCanonical, opt, progress,
                        infos, visitedDirs);
            } else if (child.isFile()) {
                EntryInfo info = new EntryInfo();
                info.path = childRel;
                info.file = child;
                info.size = child.length();
                infos.add(info);
                if (progress != null && infos.size() % 200 == 0) {
                    progress.onProgress(2, "扫描文件夹…已发现 " + infos.size() + " 个条目");
                }
            } else {
                EntryInfo info = new EntryInfo();
                info.path = childRel;
                info.size = -1;
                info.presetStatus = "跳过（非普通文件）";
                infos.add(info);
            }
        }
    }

    /** 兼容旧入口：整合 zip 文件。 */
    public Result merge(File zipFile, File outDir, Options opt, Progress progress) throws IOException {
        return mergePath(zipFile, outDir, opt, progress);
    }

    /** 自动识别源类型：文件夹递归扫描，文件按 zip 处理。 */
    public Result mergePath(File source, File outDir, Options opt, Progress progress) throws IOException {
        if (opt == null) opt = new Options();
        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IOException("无法创建输出目录：" + outDir.getAbsolutePath());
        }
        if (source.isDirectory()) {
            return mergeFolder(source, outDir, opt, progress);
        }
        if (source.isFile()) {
            return mergeZip(source, outDir, opt, progress);
        }
        throw new IOException("路径不存在或无法访问：" + source.getAbsolutePath());
    }

    private Result mergeZip(File zipFile, File outDir, Options opt, Progress progress) throws IOException {
        String zipName = zipFile.getName();
        ZipFile zf;
        try {
            zf = openZip(zipFile);
        } catch (IOException e) {
            throw new IOException("不是有效的 zip 文件：" + zipName + "（" + e.getMessage() + "）");
        }
        try (ZipFile zip = zf) {
            List<EntryInfo> infos = new ArrayList<>();
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                EntryInfo info = new EntryInfo();
                info.path = e.getName().replace('\\', '/');
                info.size = e.getSize();
                info.entry = e;
                infos.add(info);
            }
            if (infos.isEmpty()) throw new IOException("zip 里没有文件");
            String sourceLine = "- 源文件：`" + zipName + "`（" + formatSize(zipFile.length()) + "）\n";
            return process(infos,
                    (info, cap) -> {
                        try (InputStream in = zip.getInputStream(info.entry)) {
                            return readStream(in, cap);
                        }
                    },
                    baseNameNoExt(zipName), sourceLine, zipName, "zip",
                    outDir, opt, progress);
        }
    }

    private Result mergeFolder(File folder, File outDir, Options opt, Progress progress) throws IOException {
        String folderName = folder.getName();
        if (folderName == null || folderName.isEmpty()) folderName = "根目录";
        if (progress != null) progress.onProgress(1, "扫描文件夹：" + folder.getAbsolutePath());
        File outCanonical = null;
        try {
            outCanonical = outDir.getCanonicalFile();
        } catch (IOException ignored) {}
        List<EntryInfo> infos = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        try {
            visited.add(folder.getCanonicalPath());
        } catch (IOException ignored) {}
        scanFolder(folder, "", 0, outCanonical, opt, progress, infos, visited);
        String sourceLine = "- 源文件夹：`" + folderName + "`（路径 `" + folder.getAbsolutePath() + "`）\n";
        return process(infos,
                (info, cap) -> {
                    try (InputStream in = new FileInputStream(info.file)) {
                        return readStream(in, cap);
                    }
                },
                folderName, sourceLine, folderName, "folder",
                outDir, opt, progress);
    }

    /** zip / 文件夹共用：分类 → 写 Markdown。 */
    private Result process(List<EntryInfo> infos, ContentReader reader, String displayBase,
                           String sourceLine, String sourceName, String sourceType,
                           File outDir, Options opt, Progress progress) throws IOException {
        infos.sort(Comparator.comparing((EntryInfo a) -> a.path.toLowerCase(Locale.ROOT)));

        // 第一遍：分类
        Map<String, byte[]> contents = new HashMap<>();
        int textCount = 0, skipped = 0, dirSkipped = 0;
        for (int i = 0; i < infos.size(); i++) {
            EntryInfo info = infos.get(i);
            String ext = extOf(info.path);
            info.language = LANG.getOrDefault(ext, "text");
            if (info.presetStatus != null) {
                info.status = info.presetStatus;
            } else if (opt.excludeDirs && "zip".equals(sourceType) && inExcludedDir(info.path)) {
                info.status = "跳过（排除目录）";
            } else if (BINARY_EXTS.contains(ext)) {
                info.status = "跳过（二进制/非文本文件）";
            } else if (info.size > opt.maxFileBytes) {
                info.status = "跳过（超过单文件上限 " + formatSize(opt.maxFileBytes) + "）";
            } else {
                try {
                    byte[] data = reader.read(info, opt.maxFileBytes);
                    if (data == null) {
                        info.status = "跳过（超过单文件上限 " + formatSize(opt.maxFileBytes) + "）";
                    } else if (looksBinary(data)) {
                        info.status = "跳过（二进制内容）";
                    } else {
                        info.included = true;
                        info.status = "已整合";
                        if (info.size < 0) info.size = data.length;
                        contents.put(info.path, data);
                    }
                } catch (IOException e) {
                    info.status = "跳过（无法读取：" + e.getMessage() + "）";
                }
            }
            if (info.included) textCount++;
            else {
                skipped++;
                if (info.dirPlaceholder) dirSkipped++;
            }
            if (progress != null && (i % 20 == 0 || i == infos.size() - 1)) {
                int pct = infos.isEmpty() ? 50
                        : 5 + (int) (45.0 * (i + 1) / infos.size());
                progress.onProgress(pct, "读取中 " + (i + 1) + "/" + infos.size() + "：" + info.path);
            }
        }

        String base = sanitizeBase(displayBase);
        File outFile = uniqueOutput(outDir, base);
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());

        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(outFile), StandardCharsets.UTF_8))) {
            w.write("# " + displayBase + " 源码整合\n\n");
            w.write("> 本文件由「源码整合工具」自动生成，供 AI / 人工阅读整个源码包。\n");
            w.write("> 结构：目录树 → 文件清单（含跳过原因）→ 每个文本文件的完整源码。\n\n");
            w.write(sourceLine);
            w.write("- 生成时间：" + now + "\n");
            w.write("- 条目总数：" + infos.size() + "，已整合文本文件：" + textCount
                    + "，跳过：" + skipped
                    + (dirSkipped > 0 ? "（含未展开目录 " + dirSkipped + " 个）" : "")
                    + "（二进制/排除目录/超限等，详见文件清单）\n\n");

            w.write("## 目录结构\n\n```text\n");
            w.write(displayBase + "/\n");
            Node root = new Node();
            buildTree(root, infos);
            writeTree(w, root, "");
            if (infos.isEmpty()) w.write("（空文件夹，没有文件）\n");
            w.write("```\n\n");

            w.write("## 文件清单\n\n");
            w.write("| 文件 | 大小 | 状态 |\n| --- | --- | --- |\n");
            for (EntryInfo info : infos) {
                if (!info.included && !opt.includeSkipped) continue;
                String displayPath = info.path + (info.dirPlaceholder ? "/" : "");
                String displaySize = info.dirPlaceholder ? "—" : formatSize(info.size);
                w.write("| `" + displayPath.replace("|", "\\|") + "` | "
                        + displaySize + " | " + info.status + " |\n");
            }
            if (infos.isEmpty()) {
                w.write("\n（空文件夹，没有文件。）\n");
            }
            w.write("\n");

            w.write("## 源码内容\n\n");
            int done = 0;
            for (EntryInfo info : infos) {
                if (!info.included) continue;
                String content = decodeText(contents.get(info.path));
                String fence = fenceFor(content);
                w.write("### `" + info.path + "`\n\n");
                w.write("- 大小：" + formatSize(info.size) + "，语言：" + info.language + "\n\n");
                w.write(fence + info.language + "\n");
                w.write(content);
                if (!content.endsWith("\n")) w.write("\n");
                w.write(fence + "\n\n");
                done++;
                if (progress != null && (done % 20 == 0 || done == textCount)) {
                    int pct = 50 + (int) (48.0 * done / Math.max(1, textCount));
                    progress.onProgress(pct, "写入中 " + done + "/" + textCount + "：" + info.path);
                }
            }
            if (textCount == 0) {
                w.write("（没有可整合的文本文件，全部条目均被跳过，原因见文件清单。）\n");
            }
        }

        if (progress != null) progress.onProgress(100, "整合完成");
        Result r = new Result();
        r.outputPath = outFile.getAbsolutePath();
        r.sourceName = sourceName;
        r.zipName = sourceName;
        r.sourceType = sourceType;
        r.total = infos.size();
        r.textCount = textCount;
        r.skippedCount = skipped;
        return r;
    }
}
