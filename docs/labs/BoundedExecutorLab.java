import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** 两个工作线程、两个排队位置，用确定性的饱和点比较拒绝策略。 */
class BoundedExecutorLab {

    public static void main(String[] args) throws InterruptedException {
        exercise(false);
        exercise(true);
    }

    private static void exercise(boolean callerRuns) throws InterruptedException {
        var queued = new CountDownLatch(2);
        var running = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var policy = callerRuns ? new ThreadPoolExecutor.CallerRunsPolicy() : new ThreadPoolExecutor.AbortPolicy();
        var pool = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2), policy);
        Runnable occupied = () -> {
            running.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            pool.execute(occupied);
            pool.execute(occupied);
            require(running.await(5, TimeUnit.SECONDS), "工作线程未就绪");
            pool.execute(queued::countDown);
            pool.execute(queued::countDown);
            require(pool.getQueue().size() == 2, "队列应已满");

            if (callerRuns) {
                var caller = Thread.currentThread();
                var executedOn = new AtomicReference<Thread>();
                pool.execute(() -> executedOn.set(Thread.currentThread()));
                require(executedOn.get() == caller, "溢出工作应在提交线程同步运行");
                System.out.println("CallerRunsPolicy · 第五个任务在提交线程执行，向提交方施加背压");
            } else {
                try {
                    pool.execute(() -> {});
                    throw new IllegalStateException("第五个任务应被拒绝");
                } catch (RejectedExecutionException expected) {
                    System.out.println("AbortPolicy · 第五个任务立即拒绝，四个已接收任务保留");
                }
            }
            release.countDown();
            require(queued.await(5, TimeUnit.SECONDS), "队列中的已接收任务应排空");
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
