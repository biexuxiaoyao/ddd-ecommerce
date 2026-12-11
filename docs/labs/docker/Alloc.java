import java.util.ArrayList;
import java.util.List;

/**
 * 内存压力探针：可控速率地持有字节数组，直到 JVM 抛出 OutOfMemoryError。
 *
 * 用单文件源码方式运行（JDK 11+ 无需先 javac）：
 *   java -Xmx96m Alloc.java
 *   java -Xmx2g  -DchunkMb=8 Alloc.java
 *
 * 用途是讲清两件完全不同的事：
 *   1) 堆耗尽   → 本类自己抛 OutOfMemoryError，进程还活着，能抓 heap dump
 *   2) 容器超限 → 内核直接发 SIGKILL，退出码 137，没有 Java 异常、没有堆栈
 *
 * 参数：
 *   -DchunkMb=8    每次持有的数组大小（MB）
 *   -DsleepMs=50   每次分配之间的间隔，越小压力越猛
 */
public class Alloc {

    public static void main(String[] args) throws Exception {
        long chunkMb = Long.getLong("chunkMb", 8L);
        long sleepMs = Long.getLong("sleepMs", 50L);

        Runtime runtime = Runtime.getRuntime();
        System.out.printf("PID            = %d%n", ProcessHandle.current().pid());
        System.out.printf("maxHeap(-Xmx)  = %d MB%n", runtime.maxMemory() / 1024 / 1024);
        System.out.printf("chunkMb        = %d MB%n", chunkMb);
        System.out.println("---- 开始分配 ----");

        List<byte[]> keepAlive = new ArrayList<>();
        long allocatedMb = 0;

        // 关键：引用必须一直被持有，否则对象立刻变成垃圾，
        // 回收后根本涨不上去 —— 这是"模拟泄漏"和"只是抖动"的分水岭。
        while (true) {
            keepAlive.add(new byte[(int) (chunkMb * 1024 * 1024)]);
            allocatedMb += chunkMb;
            if (allocatedMb % (chunkMb * 10) == 0) {
                long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024;
                long maxMb = runtime.maxMemory() / 1024 / 1024;
                System.out.printf("持有 %4d MB / 上限 %4d MB (已用 %4d MB)%n",
                        allocatedMb, maxMb, usedMb);
            }
            Thread.sleep(sleepMs);
        }
    }
}
