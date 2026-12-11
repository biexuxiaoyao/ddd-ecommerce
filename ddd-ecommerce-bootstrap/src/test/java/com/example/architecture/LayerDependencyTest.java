package com.example.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构约束测试——把"四层架构"从口头约定变成 CI 会红的断言。
 *
 * 为什么需要它：
 * 本项目的 README 声称"依赖方向由 Maven 模块在编译期强制"。这句只对**跨模块**成立；
 * 模块内部的包依赖、以及"领域层是否偷偷 import 了 Spring"这类问题，
 * 编译器完全不管。ArchUnit 补上这一层，让违规在提交时就被拦下。
 *
 * 规则失配时的修法：不要去改规则，而是改代码。规则就是架构本身。
 */
@AnalyzeClasses(
        packages = "com.example.dddecommerce",
        importOptions = ImportOption.DoNotIncludeTests.class)
class LayerDependencyTest {

    /**
     * 领域层必须零框架依赖。
     *
     * 这是整个 DDD 分工的地基：只有领域层不碰框架，聚合才能脱离容器做毫秒级单测，
     * 也才能在换 ORM / 换消息中间件时不动一行业务代码。
     * 一旦 domain 里出现 @Component、@Entity、@JsonProperty，依赖倒置就已经塌了。
     */
    @ArchTest
    static final ArchRule 领域层不依赖任何框架 = noClasses()
            .that().resideInAPackage("..dddecommerce.domain..")
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta.persistence..",
                    "jakarta.validation..",
                    "org.hibernate..",
                    "com.fasterxml..",
                    "io.micrometer..",
                    "org.apache.kafka..")
            .because("领域层是稳定核心，任何框架注解都会让它无法脱离容器测试");

    /**
     * 依赖只能指向领域，绝不能指回上层。
     *
     * domain ← application ← interfaces / infrastructure
     * 反向依赖意味着"业务规则知道了谁在调它"，以后换 Web 框架或换存储都要改聚合。
     */
    @ArchTest
    static final ArchRule 领域层不依赖上层模块 = noClasses()
            .that().resideInAPackage("..dddecommerce.domain..")
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                    "..dddecommerce.application..",
                    "..dddecommerce.infrastructure..",
                    "..dddecommerce.interfaces..",
                    "..dddecommerce.bootstrap..")
            .because("依赖必须单向指向领域，反向依赖等于把业务规则钉死在接入层");

    /**
     * 应用层只做编排，不许碰具体实现。
     *
     * 应用层声明"要锁、要幂等、要发消息"这些技术端口（Port），
     * 由 infrastructure 提供实现。这是依赖倒置最容易被破坏的一处——
     * 一个顺手 new 出来的 Redis 客户端就能把应用层和具体中间件焊死。
     */
    @ArchTest
    static final ArchRule 应用层不依赖基础设施与接口层 = noClasses()
            .that().resideInAPackage("..dddecommerce.application..")
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                    "..dddecommerce.infrastructure..",
                    "..dddecommerce.interfaces..",
                    "..dddecommerce.bootstrap..")
            .because("应用层通过端口依赖抽象，实现由容器注入");

    /**
     * 应用层不直接使用 JPA。
     *
     * application 模块的 pom 里没有 spring-data-jpa。这条规则是防止有人
     * 图省事在应用服务里写 EntityManager ——那是基础设施层的职责，
     * 而且会让应用层无法脱离数据库做单测。
     */
    @ArchTest
    static final ArchRule 应用层不直接使用持久化框架 = noClasses()
            .that().resideInAPackage("..dddecommerce.application..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("jakarta.persistence..", "org.hibernate..", "org.springframework.data.jpa..")
            .because("持久化细节属于基础设施层，应用层只认仓储接口");

    /**
     * 接口层不依赖基础设施层。
     *
     * Controller 只负责协议适配：绑参数、调应用服务、把领域异常翻译成 HTTP 语义。
     * 它一旦 import 了仓储实现或适配器，就绕过了应用层的事务边界与权限校验。
     */
    @ArchTest
    static final ArchRule 接口层不依赖基础设施层 = noClasses()
            .that().resideInAPackage("..dddecommerce.interfaces..")
            .should().dependOnClassesThat()
            .resideInAPackage("..dddecommerce.infrastructure..")
            .because("接口层只看得到应用层，绕过应用服务会丢掉事务与鉴权");

    /**
     * 基础设施层不反向依赖接口层。
     *
     * 基础设施是"最外层"的提供者，它给领域和应用提供能力，
     * 不应该知道 HTTP 层长什么样（否则 MVC 的 DTO 会渗进持久化实现）。
     */
    @ArchTest
    static final ArchRule 基础设施层不依赖接口层 = noClasses()
            .that().resideInAPackage("..dddecommerce.infrastructure..")
            .should().dependOnClassesThat()
            .resideInAPackage("..dddecommerce.interfaces..")
            .because("基础设施提供能力，不应知道调用方的协议形态");
}
