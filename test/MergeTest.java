import com.xiaobai.yuanmazhenghe.MergeEngine;
import java.io.File;

public class MergeTest {
    public static void main(String[] args) throws Exception {
        MergeEngine engine = new MergeEngine();
        MergeEngine.Options opt = new MergeEngine.Options();
        opt.maxFileBytes = 64 * 1024;
        MergeEngine.Result r = engine.merge(new File(args[0]), new File(args[1]), opt,
                (pct, msg) -> System.out.println(pct + "% " + msg));
        System.out.println("OUTPUT=" + r.outputPath);
        System.out.println("TOTAL=" + r.total + " TEXT=" + r.textCount + " SKIPPED=" + r.skippedCount);
        // 再跑一次验证重名不覆盖
        MergeEngine.Result r2 = engine.merge(new File(args[0]), new File(args[1]), opt, null);
        System.out.println("OUTPUT2=" + r2.outputPath);
    }
}
