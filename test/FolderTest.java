import com.xiaobai.yuanmazhenghe.MergeEngine;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class FolderTest {
    static int failures = 0;

    static void check(String name, boolean cond) {
        System.out.println((cond ? "PASS " : "FAIL ") + name);
        if (!cond) failures++;
    }

    public static void main(String[] args) throws Exception {
        MergeEngine engine = new MergeEngine();
        MergeEngine.Options opt = new MergeEngine.Options();
        opt.maxFileBytes = 64 * 1024;

        // 1) 文件夹整合
        MergeEngine.Result r = engine.mergePath(new File(args[0]), new File(args[1]), opt,
                (pct, msg) -> {});
        System.out.println("FOLDER_OUTPUT=" + r.outputPath + " type=" + r.sourceType
                + " total=" + r.total + " text=" + r.textCount + " skipped=" + r.skippedCount);
        String md = new String(Files.readAllBytes(new File(r.outputPath).toPath()), StandardCharsets.UTF_8);
        check("folder type", "folder".equals(r.sourceType));
        check("tree has src/", md.contains("src/"));
        check("tree placeholder node_modules/", md.contains("node_modules/"));
        check("list excluded dir reason", md.contains("node_modules/` | — | 跳过（排除目录，未展开）"));
        check("list symlink dir skipped", md.contains("跳过（符号链接目录，未跟随）"));
        check("java source included", md.contains("### `src/Main.java`") && md.contains("class Main"));
        check("fence lengthened for ``` content", md.contains("````python"));
        check("gbk decoded", md.contains("中文内容测试"));
        check("binary png skipped", md.contains("img.png") && md.contains("跳过（二进制/非文本文件）"));
        check("fake txt binary skipped", md.contains("fake.txt") && md.contains("跳过（二进制内容）"));
        check("oversize skipped", md.contains("big.txt") && md.contains("跳过（超过单文件上限"));
        check("node_modules content not included", !md.contains("should-not-appear"));
        check("git content not included", !md.contains("git-secret-content"));
        check("unreadable dir noted or readable-as-root", md.contains("locked") );

        // 2) 重名不覆盖
        MergeEngine.Result r2 = engine.mergePath(new File(args[0]), new File(args[1]), opt, null);
        check("no overwrite suffix", r2.outputPath.contains("(2)"));

        // 3) 空文件夹
        MergeEngine.Result r3 = engine.mergePath(new File(args[2]), new File(args[1]), opt, null);
        String md3 = new String(Files.readAllBytes(new File(r3.outputPath).toPath()), StandardCharsets.UTF_8);
        check("empty folder md", r3.total == 0 && md3.contains("空文件夹"));

        // 4) zip 回归
        MergeEngine.Result r4 = engine.mergePath(new File(args[3]), new File(args[1]), opt, null);
        String md4 = new String(Files.readAllBytes(new File(r4.outputPath).toPath()), StandardCharsets.UTF_8);
        check("zip regression type", "zip".equals(r4.sourceType) && r4.textCount > 0);
        check("zip tree+list", md4.contains("## 目录结构") && md4.contains("## 文件清单"));

        // 5) 不存在路径报错不崩
        boolean threw = false;
        try {
            engine.mergePath(new File(args[1], "no-such-path-xyz"), new File(args[1]), opt, null);
        } catch (Exception e) {
            threw = e.getMessage().contains("路径不存在");
        }
        check("missing path error", threw);

        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURES");
        if (failures > 0) System.exit(1);
    }
}
