# 通用运行镜像：把已构建好的 Spring Boot fat jar 装进 JRE。
# 四个可执行模块（bootstrap / order-view / payment-provider / tcc-lab）共用这一个文件，
# 通过构建参数 JAR_FILE 选择要打包的产物。
#
# 前置：宿主机先执行 `mvn -DskipTests package`
#
# 为什么不做多阶段构建（容器内跑 mvn）：
#   本项目依赖 spring-ai / spring-kafka / postgresql / flyway 等，
#   容器内完整解析一次要额外拉取数百 MB，而演示迭代时 jar 本来就在 target/ 下。
#   在生产流水线上才应改成多阶段 + 依赖分层缓存。

# 基础镜像可通过构建参数替换。国内直连 Docker Hub 不通时用镜像源：
#   docker build --build-arg BASE_IMAGE=docker.m.daocloud.io/library/eclipse-temurin:17-jre-jammy ...
ARG BASE_IMAGE=eclipse-temurin:17-jre-jammy

FROM ${BASE_IMAGE}

ARG JAR_FILE=ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar

LABEL org.opencontainers.image.title="ddd-ecommerce" \
      org.opencontainers.image.description="DDD 电商教学案例（Java 17 / Spring Boot 3.5）"

ENV TZ=UTC \
    LANG=C.UTF-8 \
    LC_ALL=C.UTF-8

# JVM 参数说明（故意拆成独立 ENV，注释不写在续行中间）：
#   -XX:+UseContainerSupport   JDK 10+ 默认开启，显式写出便于教学观察
#   -XX:MaxRAMPercentage=75    堆占容器内存的比例。改这个值能直接复现
#                              "容器 512m、堆只有 128m" 的现象，见 docs/labs/docker/README.md 坑 2
#   -XX:+HeapDumpOnOutOfMemoryError
#                              OOME 时把堆转储写到 /dumps，供 MAT 分析
#   -Xlog:gc*                  滚动 GC 日志（5 个文件 × 10MB），供 GCViewer 分析
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/dumps -Xlog:gc*:file=/dumps/gc.log:time,uptime,level,tags:filecount=5,filesize=10M"

# /dumps 与 /data 都必须是 app 用户可写：
# 命名卷首次挂载时会继承镜像里目录的属主，先建目录再改属主，否则非 root 进程写不进去。
# /data 供 order-view 与 payment-provider 的 H2 文件库使用。
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --home /app --shell /usr/sbin/nologin app \
 && mkdir -p /app /dumps /data \
 && chown -R app:app /app /dumps /data

WORKDIR /app

COPY ${JAR_FILE} /app/app.jar

USER app

EXPOSE 8080

# 入口用 exec，让 SIGTERM 直达 JVM（不产生中间 shell），
# 配合 --server.shutdown=graceful 才能优雅停机。
STOPSIGNAL SIGTERM

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar $APP_ARGS"]
