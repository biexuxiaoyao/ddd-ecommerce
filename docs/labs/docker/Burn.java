/**
 * CPU 压力探针：启动 N 个纯计算线程，把 CPU 吃满。
 *
 * 用单文件源码方式运行（JDK 11+ 无需先 javac）：
 *   java -Dthreads=4 Burn.java
 *
 * 配合容器 --cpus=0.5 使用，可以观察三件事：
 *   1) docker stats 里 CPU% 被压在 50% 附近（不会被"跑满八核"）
 *   2) /sys/fs/cgroup/cpu.stat 的 nr_throttled 持续增长
 *   3) 同一容器里的 HTTP 请求出现 P99 尖刺 —— 配额不是"限速"，是"分时切片"
 *
 * 参数：
 *   -Dthreads=4   计算线程数。设成大于 CPU 配额，才能观察到线程互相抢占。
 */
public class Burn {

    public static void main(String[] args) throws Exception {
        int threads = Integer.getInteger("threads", Runtime.getRuntime().availableProcessors());

        System.out.printf("PID            = %d%n", ProcessHandle.current().pid());
        System.out.printf("docker cpus    = %s (从 cgroup 读到)%n", readCpuMax());
        System.out.printf("burn threads   = %d%n", threads);
        System.out.println("---- 开始空转 ----");

        for (int i = 0; i < threads; i++) {
            Thread worker = new Thread(new BusyLoop(), "burn-" + i);
            worker.setDaemon(true);
            worker.start();
        }

        // 主线程只负责保活。中断（Ctrl-C / SIGTERM）时干净退出。
        Thread.sleep(Long.MAX_VALUE);
    }

    /** Linux cgroup v2 的配额；在 macOS 的 Docker Desktop 里同样由容器内 cgroup 提供 */
    private static String readCpuMax() {
        try {
            return java.nio.file.Files.readString(java.nio.file.Path.of("/sys/fs/cgroup/cpu.max")).trim();
        } catch (Exception e) {
            return "不可读";
        }
    }

    /**
     * 纯算术空转。不用 Thread.sleep，也不用 IO，
     * 确保 CPU 时间是真实消耗而不是阻塞等待。
     */
    static final class BusyLoop implements Runnable {

        @Override
        public void run() {
            long x = 1;
            while (!Thread.currentThread().isInterrupted()) {
                // 一段不可被 JIT 完全消除的计算
                x = x * 6364136223846793005L + 1442695040888963407L;
                if ((x & 0xFFFF) == 0) {
                    // 每 65536 次落一次"结果"，避免整个循环被优化掉
                    blackhole(x);
                }
            }
        }

        private static void blackhole(long value) {
            if (value == Long.MIN_VALUE) {
                System.out.print("");
            }
        }
    }
}
